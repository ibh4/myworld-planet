#include <jni.h>
#include <android/log.h>
#include <algorithm>
#include <atomic>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"
#include "mtmd.h"
#include "mtmd-helper.h"

#define LOG_TAG "MyWorldLlama"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr const char * ERROR_PREFIX = "__ERROR__:";

struct Session {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    const llama_vocab * vocab = nullptr;
    mtmd_context * vision = nullptr;
    int n_ctx = 2048;
    // 用户点击“停止”后置位；生成循环和图片分块处理会在每个步骤检查它。
    std::atomic<bool> cancelRequested{false};
    std::mutex mutex;
};

std::once_flag g_backend_once;

std::string jstringToString(JNIEnv * env, jstring value) {
    if (!value) return {};
    const char * raw = env->GetStringUTFChars(value, nullptr);
    std::string out = raw ? raw : "";
    if (raw) env->ReleaseStringUTFChars(value, raw);
    return out;
}

std::string errorMessage(const std::string & message) {
    return std::string(ERROR_PREFIX) + message;
}

void freeSession(Session * session) {
    if (!session) return;
    if (session->vision) {
        mtmd_free(session->vision);
        session->vision = nullptr;
    }
    if (session->ctx) {
        llama_free(session->ctx);
        session->ctx = nullptr;
    }
    if (session->model) {
        llama_model_free(session->model);
        session->model = nullptr;
    }
    delete session;
}

/** 为 MiniCPM-V / Qwen 系列的 ChatML 模板补上 assistant 起始标记。 */
std::string buildChatPrompt(const std::string & prompt) {
    return "<|im_start|>system\n你是 MyWorld 的端侧助手，只输出简洁、真实、可核对的中文内容。"
           "<|im_end|>\n<|im_start|>user\n" + prompt +
           "<|im_end|>\n<|im_start|>assistant\n";
}

bool decodeTextChunk(Session * session, const std::vector<llama_token> & tokens, llama_pos & n_past, bool logits_last) {
    if (tokens.empty()) return true;
    llama_batch batch = llama_batch_init(static_cast<int32_t>(tokens.size()), 0, 1);
    if (!batch.token) return false;
    batch.n_tokens = static_cast<int32_t>(tokens.size());
    for (size_t i = 0; i < tokens.size(); ++i) {
        batch.token[i] = tokens[i];
        batch.pos[i] = n_past + static_cast<llama_pos>(i);
        batch.n_seq_id[i] = 1;
        batch.seq_id[i][0] = 0;
        batch.logits[i] = (logits_last && i + 1 == tokens.size()) ? 1 : 0;
    }
    const int32_t rc = llama_decode(session->ctx, batch);
    llama_batch_free(batch);
    if (rc != 0) {
        LOGE("llama_decode failed: %d", rc);
        return false;
    }
    n_past += static_cast<llama_pos>(tokens.size());
    return true;
}

/** 逐段输出接口：Kotlin 侧传入实现了 onToken([B)V 的对象；传入空则不输出中间结果。 */
struct TokenSink {
    JNIEnv * env = nullptr;
    jobject object = nullptr;
    jmethodID method = nullptr;

    bool valid() const { return object != nullptr && method != nullptr; }
};

TokenSink makeTokenSink(JNIEnv * env, jobject sink) {
    TokenSink out;
    if (!env || !sink) return out;
    jclass cls = env->GetObjectClass(sink);
    if (!cls) return out;
    out.env = env;
    out.object = sink;
    out.method = env->GetMethodID(cls, "onToken", "([B)V");
    env->DeleteLocalRef(cls);
    return out;
}

void emitPiece(const TokenSink & sink, const char * piece, int32_t length) {
    if (!sink.valid() || length <= 0) return;
    jbyteArray array = sink.env->NewByteArray(length);
    if (!array) return;
    sink.env->SetByteArrayRegion(array, 0, length, reinterpret_cast<const jbyte *>(piece));
    sink.env->CallVoidMethod(sink.object, sink.method, array);
    sink.env->DeleteLocalRef(array);
}

std::string generateTokens(
    Session * session,
    llama_pos n_past,
    int maxTokens,
    float temperature,
    const TokenSink & sink) {
    llama_sampler_chain_params sparams = llama_sampler_chain_default_params();
    sparams.no_perf = true;
    llama_sampler * sampler = llama_sampler_chain_init(sparams);
    if (!sampler) return errorMessage("无法创建采样器");
    llama_sampler_chain_add(sampler, llama_sampler_init_top_k(30));
    llama_sampler_chain_add(sampler, llama_sampler_init_top_p(0.85f, 1));
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(temperature > 0.05f ? temperature : 0.65f));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    std::string output;
    output.reserve(static_cast<size_t>(maxTokens) * 3);
    llama_batch batch = llama_batch_init(1, 0, 1);
    if (!batch.token) {
        llama_sampler_free(sampler);
        return errorMessage("无法创建推理批次");
    }

    // 模型若直接输出 JSON，则在第一个完整对象闭合时停止，避免把 token 浪费在尾部解释。
    bool jsonDecided = false;
    bool jsonMode = false;
    bool jsonInString = false;
    bool jsonEscaped = false;
    int jsonDepth = 0;
    bool jsonComplete = false;

    for (int generated = 0; generated < maxTokens; ++generated) {
        if (session->cancelRequested.load()) break;
        const llama_token token = llama_sampler_sample(sampler, session->ctx, -1);
        if (llama_vocab_is_eog(session->vocab, token)) break;
        llama_sampler_accept(sampler, token);
        char piece[256];
        const int32_t length = llama_token_to_piece(
            session->vocab, token, piece, static_cast<int32_t>(sizeof(piece)), 0, true);
        if (length > 0) {
            output.append(piece, static_cast<size_t>(length));
            emitPiece(sink, piece, length);
        }
        if (output.size() > 8192) break;

        for (int32_t i = 0; i < length; ++i) {
            const char c = piece[i];
            if (!jsonDecided) {
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') continue;
                jsonDecided = true;
                if (c == '{') {
                    jsonMode = true;
                    jsonDepth = 1;
                    continue;
                }
                break;
            }
            if (!jsonMode) break;
            if (jsonInString) {
                if (jsonEscaped) {
                    jsonEscaped = false;
                } else if (c == '\\') {
                    jsonEscaped = true;
                } else if (c == '"') {
                    jsonInString = false;
                }
                continue;
            }
            if (c == '"') {
                jsonInString = true;
            } else if (c == '{') {
                jsonDepth++;
            } else if (c == '}') {
                jsonDepth--;
                if (jsonDepth == 0) {
                    jsonComplete = true;
                    break;
                }
            }
        }
        if (jsonComplete) break;

        batch.n_tokens = 1;
        batch.token[0] = token;
        batch.pos[0] = n_past++;
        batch.n_seq_id[0] = 1;
        batch.seq_id[0][0] = 0;
        batch.logits[0] = 1;
        if (llama_decode(session->ctx, batch) != 0) break;
    }
    llama_batch_free(batch);
    llama_sampler_free(sampler);
    // 去掉模板残留标记
    const std::string stop = "<|im_end|>";
    const size_t pos = output.find(stop);
    if (pos != std::string::npos) output.erase(pos);
    return output;
}

} // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_myworld_planet_ai_NativeLlama_nativeLoad(
        JNIEnv * env, jobject,
        jstring mainPath, jstring mmprojPath, jint threads, jint contextSize) {
    const std::string main = jstringToString(env, mainPath);
    const std::string mmproj = jstringToString(env, mmprojPath);
    if (main.empty()) return 0;
    std::call_once(g_backend_once, []() { llama_backend_init(); });

    auto * session = new Session();
    session->n_ctx = std::max(512, static_cast<int>(contextSize));
    const int nThreads = std::max(1, std::min(static_cast<int>(threads), 8));

    llama_model_params mparams = llama_model_default_params();
    mparams.n_gpu_layers = 0;
    session->model = llama_model_load_from_file(main.c_str(), mparams);
    if (!session->model) {
        LOGE("load model failed: %s", main.c_str());
        freeSession(session);
        return 0;
    }
    session->vocab = llama_model_get_vocab(session->model);

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(session->n_ctx);
    cparams.n_batch = static_cast<uint32_t>(std::min(session->n_ctx, 2048));
    cparams.n_ubatch = static_cast<uint32_t>(std::min(session->n_ctx, 512));
    cparams.n_threads = nThreads;
    cparams.n_threads_batch = nThreads;
    cparams.no_perf = true;
    session->ctx = llama_init_from_model(session->model, cparams);
    if (!session->ctx) {
        LOGE("create context failed");
        freeSession(session);
        return 0;
    }

    if (!mmproj.empty()) {
        mtmd_context_params vparams = mtmd_context_params_default();
        vparams.use_gpu = false;
        vparams.print_timings = false;
        vparams.n_threads = nThreads;
        vparams.warmup = false;
        vparams.image_max_tokens = std::min(384, session->n_ctx / 4);
        session->vision = mtmd_init_from_file(mmproj.c_str(), session->model, vparams);
        if (!session->vision) {
            LOGE("load mmproj failed: %s", mmproj.c_str());
        }
    }
    LOGI("model loaded ctx=%d threads=%d vision=%s",
         session->n_ctx, nThreads, session->vision ? "yes" : "no");
    return reinterpret_cast<jlong>(session);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_myworld_planet_ai_NativeLlama_nativeGenerate(
        JNIEnv * env, jobject,
        jlong handle, jstring promptText, jstring imagePath, jint maxTokens, jfloat temperature, jobject sink) {
    auto * session = reinterpret_cast<Session *>(handle);
    if (!session || !session->ctx || !session->vocab) {
        return env->NewStringUTF(errorMessage("模型未加载").c_str());
    }
    // 在进入生成前复位取消标记；此后到达的“停止”都会生效。
    session->cancelRequested.store(false);
    std::unique_lock<std::mutex> lock(session->mutex, std::try_to_lock);
    if (!lock.owns_lock()) {
        return env->NewStringUTF(errorMessage("模型正在生成中，请稍候").c_str());
    }
    const std::string userPrompt = jstringToString(env, promptText);
    const std::string image = jstringToString(env, imagePath);
    if (userPrompt.empty()) {
        return env->NewStringUTF(errorMessage("提示词为空").c_str());
    }
    const TokenSink tokenSink = makeTokenSink(env, sink);
    try {
        llama_memory_clear(llama_get_memory(session->ctx), true);
        int limit = std::max(16, std::min(static_cast<int>(maxTokens), 1024));
        llama_pos n_past = 0;

        if (!image.empty()) {
            if (!session->vision) {
                return env->NewStringUTF(errorMessage("未加载视觉投影文件，无法理解图片").c_str());
            }
            const std::string prompt = buildChatPrompt(userPrompt);
            mtmd_helper_init_opt opt = mtmd_helper_init_opt_default();
            mtmd_helper_bitmap_wrapper wrapper = mtmd_helper_bitmap_init_from_file(
                session->vision, image.c_str(), false, opt);
            if (!wrapper.bitmap) {
                return env->NewStringUTF(errorMessage("无法读取图片").c_str());
            }
            mtmd_input_chunks * chunks = mtmd_input_chunks_init();
            mtmd_input_text text{};
            std::string promptWithMarker = prompt;
            // 把媒体标记放在用户消息开头
            const std::string marker = mtmd_default_marker();
            const size_t userPos = promptWithMarker.find("<|im_start|>user\n");
            if (userPos != std::string::npos) {
                promptWithMarker.insert(userPos + std::string("<|im_start|>user\n").size(), marker + "\n");
            } else {
                promptWithMarker = marker + "\n" + promptWithMarker;
            }
            text.text = promptWithMarker.c_str();
            text.text_len = promptWithMarker.size();
            text.add_special = true;
            text.parse_special = true;
            const mtmd_bitmap * bitmaps[1] = { wrapper.bitmap };
            const int32_t tokenizeRc = mtmd_tokenize(session->vision, chunks, &text, bitmaps, 1);
            if (tokenizeRc != 0) {
                mtmd_input_chunks_free(chunks);
                mtmd_bitmap_free(wrapper.bitmap);
                return env->NewStringUTF(errorMessage("图片 token 化失败").c_str());
            }
            // 逐块处理图片，块与块之间检查是否已请求停止，避免用户点了“停止”还要等完整张图。
            const size_t chunkCount = mtmd_input_chunks_size(chunks);
            const int32_t nBatch = std::min(session->n_ctx, 2048);
            int32_t evalRc = 0;
            for (size_t index = 0; index < chunkCount; ++index) {
                if (session->cancelRequested.load()) break;
                evalRc = mtmd_helper_eval_chunk_single(
                    session->vision, session->ctx, mtmd_input_chunks_get(chunks, index),
                    n_past, 0, nBatch, index + 1 == chunkCount, &n_past);
                if (evalRc != 0) break;
            }
            mtmd_input_chunks_free(chunks);
            mtmd_bitmap_free(wrapper.bitmap);
            if (evalRc != 0) {
                return env->NewStringUTF(errorMessage("图片推理失败").c_str());
            }
        } else {
            const std::string prompt = buildChatPrompt(userPrompt);
            int count = llama_tokenize(
                session->vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
                nullptr, 0, true, true);
            if (count < 0) count = -count;
            if (count <= 0 || count + 32 >= session->n_ctx) {
                return env->NewStringUTF(errorMessage("提示词过长，请缩短内容").c_str());
            }
            std::vector<llama_token> tokens(static_cast<size_t>(count));
            const int written = llama_tokenize(
                session->vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
                tokens.data(), count, true, true);
            if (written <= 0) {
                return env->NewStringUTF(errorMessage("提示词 token 化失败").c_str());
            }
            tokens.resize(static_cast<size_t>(written));
            // 根据提示词实际占用动态收缩生成预算，避免挤爆 2048 上下文。
            const int available = session->n_ctx - written - 16;
            if (available < 16) {
                return env->NewStringUTF(errorMessage("提示词过长，请缩短内容").c_str());
            }
            limit = std::min(limit, available);
            // 分段预填：每 256 个 token 检查一次“停止”，避免长提示词要等整段解码完才响应。
            bool prefillOk = true;
            constexpr size_t kPrefillChunk = 256;
            for (size_t offset = 0; offset < tokens.size(); offset += kPrefillChunk) {
                if (session->cancelRequested.load()) break;
                const size_t end = std::min(tokens.size(), offset + kPrefillChunk);
                std::vector<llama_token> part(
                    tokens.begin() + static_cast<std::ptrdiff_t>(offset),
                    tokens.begin() + static_cast<std::ptrdiff_t>(end));
                if (!decodeTextChunk(session, part, n_past, end == tokens.size())) {
                    prefillOk = false;
                    break;
                }
            }
            if (!prefillOk) {
                return env->NewStringUTF(errorMessage("文本推理失败").c_str());
            }
            if (session->cancelRequested.load()) {
                return env->NewStringUTF("");
            }
        }

        const std::string result = generateTokens(session, n_past, limit, temperature, tokenSink);
        return env->NewStringUTF(result.c_str());
    } catch (const std::exception & error) {
        LOGE("generate exception: %s", error.what());
        return env->NewStringUTF(errorMessage(std::string("推理异常：") + error.what()).c_str());
    } catch (...) {
        return env->NewStringUTF(errorMessage("推理未知异常").c_str());
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_myworld_planet_ai_NativeLlama_nativeCancel(JNIEnv *, jobject, jlong handle) {
    auto * session = reinterpret_cast<Session *>(handle);
    if (session) session->cancelRequested.store(true);
}

extern "C" JNIEXPORT void JNICALL
Java_com_myworld_planet_ai_NativeLlama_nativeReset(JNIEnv *, jobject, jlong handle) {
    auto * session = reinterpret_cast<Session *>(handle);
    if (!session || !session->ctx) return;
    std::lock_guard<std::mutex> lock(session->mutex);
    llama_memory_clear(llama_get_memory(session->ctx), true);
}

extern "C" JNIEXPORT void JNICALL
Java_com_myworld_planet_ai_NativeLlama_nativeRelease(JNIEnv *, jobject, jlong handle) {
    auto * session = reinterpret_cast<Session *>(handle);
    if (!session) return;
    freeSession(session);
}
