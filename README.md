# MyWorld 万物星球 — Your Personal Universe

> 让散落的生活信息，长成属于自己的世界。

> **开源仓库说明（GitHub 版）**
> - 本仓库**不含模型权重**（MiniCPM-V 4.7：641 MB + 1.03 GB，共约 1.7 GB）。克隆后按下方「模型文件」一节下载并放到 `app/src/main/assets/models/`，再执行 `./gradlew assembleDebug`。
> - 演示视频在 `video/`（深色版 / 浅色版，各约 17 MB）；讲稿在 `docs/VIDEO_SCRIPT_v1.7.3.md`。
> - 火种计划 S2 投稿材料（问卷逐项答案）在 `docs/SUBMISSION_火种计划S2.md`。
> - README 里出现的 `/Users/pwngwc/...` 是本机归档路径，仓库中对应内容以本目录为准。

一个本地优先的 Android 应用：导入图片或输入文字，整理为记忆、消费、物品和待办，并在本地 3D 地球上展示有可靠坐标的记录。v1.1.0 新增「人脉」；v1.2.0 扩展到 20 位示例联系人并新增端侧「对话」；v1.3.0 完成浅色纸感主题、逐层返回栈与跨页状态保留，并打通三条连续路径；v1.4.0 新增示例图片识别案例、图片画面/文字记录，以及对话内本地图片模糊检索，并把星球地球卡上移到标题下方；v1.5.0 面向手机使用做整体优化：端侧模型流式输出与随时停止、强制中文输出、精简各页头部、重做「时空记忆」页（吸顶头部/四视图/筛选面板/按日分组），并修正地球光晕越过球体轮廓的问题；v1.5.1 聚焦流畅性与稳定性：图片缩略图内存缓存与按显示尺寸解码、地球 WebView 跨标签保留（切回不再重载）、模型卸载移到后台线程，并完成长时切换/前后台/加载模型后的稳定性回归；v1.6.0 把主模型与视觉投影直接打进 APK（约 1.8 GB），首次启动自动安装到应用私有目录，开箱即可加载使用；v1.7.0 修复首页星球不显示：3D 地球不可用或加载超时时自动降级为平面地图，对话页支持发图并由视觉模型用中文描述，整理结果支持截断补全与强制中文；v1.7.1 把示例图片改为随包内置的真实照片并挂到每条示例事件、地点和物品上（旧版本启动时自动迁移）；v1.7.2 让「对话」真正能记事：识别“记一下 / 提醒我”这类记录请求，在气泡里生成记录卡片（端侧模型优先，失败或未加载时退回本地规则并如实标注），把“明天7点”这类相对时间换算成本机时间，确认保存后写入事件与待办；v1.7.3 针对上一版遗留的工程问题做优化：补上 8 个关联列索引（3000 条记录下时间线查询从 425 ms 降到 3 ms）、修掉并发刷新时旧结果覆盖新结果的竞态、去掉重复的全表查询、消费列表改为懒加载、头像与关系图谱按显示尺寸解码（避免整张 1600px 原图常驻内存），并停止把模型的结构化 JSON 直接铺在对话气泡里。AI 能力均在本机完成，无会员限制。

![万物星球 MyWorld · 项目封面](docs/images/cover-16x9.png)

### 界面一览

<table>
  <tr>
    <td align="center" width="33%"><img src="screenshots/light-home.png" width="230"><br/><sub>星球首页 · 记录落回地球</sub></td>
    <td align="center" width="33%"><img src="screenshots/light-chat.png" width="230"><br/><sub>对话 · 说一句就记事</sub></td>
    <td align="center" width="33%"><img src="screenshots/light-record-draft.png" width="230"><br/><sub>记录页 · AI 整理出的草稿</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="screenshots/light-people.png" width="230"><br/><sub>人脉 · 今天该联系谁</sub></td>
    <td align="center"><img src="screenshots/people-graph.png" width="230"><br/><sub>关系图谱</sub></td>
    <td align="center"><img src="screenshots/model-loaded.png" width="230"><br/><sub>端侧模型已加载</sub></td>
  </tr>
</table>

---

## 一、交付物

```mermaid
flowchart LR
  S["源码 app/"] --> A["APK 1.80 GB<br/>含模型"]
  S --> V["演示视频<br/>深色 / 浅色"]
  S --> D["文档与讲稿<br/>docs/"]
  A --> U["装到手机<br/>开箱可用"]
  classDef input fill:#F7E6C4,stroke:#C9A45C,color:#4A3722
  classDef ai fill:#EFD3CE,stroke:#C08B82,color:#5E322B
  classDef ok fill:#DCEAE6,stroke:#8FBDB2,color:#1B4640
  class S input
  class A,U ai
  class V,D ok
```

| 项目 | 内容 |
| --- | --- |
| 源码目录 | `/Users/pwngwc/Apkcode/MyWorld` |
| Debug APK | `/Users/pwngwc/Apkcode/MyWorld/app/build/outputs/apk/debug/app-debug.apk` |
| APK 归档副本 | `/Users/pwngwc/Apkcode/apk_outputs/MyWorld-万物星球-v1.7.3-debug-20261212.apk` |
| APK 大小 | 1,801,931,121 字节（约 1.80 GB / 1.68 GiB，含 1.78 GB 模型与 1.1 MB 示例照片） |
| APK SHA-256 | `f85808b125342f8b234d776bd8e5cc7c09f9800710ff1e7a2f214f54aad3ad49` |
| 包名 | `com.myworld.planet` |
| 版本 | `1.7.3` (versionCode 12) |
| 实现与交互说明 | `docs/CODEX_UI_IMPLEMENTATION_v1.2.0.md`（v1.2 基线，可对照本 README 的 v1.3–v1.6 变更） |
| 产品演示视频 | `video/MyWorld-万物星球-产品演示-v1.7.3-深色版-1080p.mp4` 与 `...-浅色版-1080p.mp4`（1920×1080 / 25fps / 5 分 19 秒 / 13 个镜头；片头为「万物星球」首页封面卡，讲名字、设计理念、所用模型与火种计划参赛定位；左侧实机录屏带光标，右侧 Mermaid 流程图（mac-Buddy 配色降饱和）+ 文字标注 + 指示点；底部居中大字幕；小米 MiMo TTS 配音，讲稿 `docs/VIDEO_SCRIPT_v1.7.3.md`） |
| minSdk / targetSdk | 26 / 36 |
| ABI | arm64-v8a（内置 llama.cpp / mtmd 原生库） |

安装（建议手机剩余存储 ≥ 4.5 GB）：

```bash
adb install -r /Users/pwngwc/Apkcode/apk_outputs/MyWorld-万物星球-v1.7.3-debug-20261212.apk
```

---

## 二、构建与本地验证环境

```mermaid
flowchart LR
  GD["Gradle 9.5 / AGP 9.3"] --> K["Kotlin + Compose"]
  ND["NDK 29 / CMake 4.1"] --> L["llama.cpp + mtmd<br/>arm64-v8a"]
  K --> APK["app-debug.apk"]
  L --> APK
  APK --> EMU["Android 15 模拟器<br/>arm64 · 无 GPU"]
  classDef input fill:#F7E6C4,stroke:#C9A45C,color:#4A3722
  classDef ai fill:#EFD3CE,stroke:#C08B82,color:#5E322B
  classDef ok fill:#DCEAE6,stroke:#8FBDB2,color:#1B4640
  class GD,ND input
  class K,L ai
  class APK,EMU ok
```

| 项目 | 实际值 |
| --- | --- |
| 操作系统 | macOS 26.5.2 (arm64) |
| JDK | OpenJDK 17.0.19 (Homebrew) |
| Android SDK | compileSdk 36，build-tools 36.0.0 |
| Gradle / AGP / Kotlin | Gradle 9.5.0 / AGP 9.3.0 / Kotlin 2.3.21 |
| Compose | BOM 2026.04.01 |
| 原生工具链 | NDK 29.0.14206865 / CMake 4.1.2 / llama.cpp Android arm64（commit `7d58ebd`） |
| 模拟器 | Android 15（API 35），arm64-v8a，1080x2400，4 GB RAM（启动参数覆盖），`-gpu swiftshader_indirect` |
| 真机 | **未连接**（`adb devices` 为空），未执行真机测试 |

构建与测试命令：

```bash
cd /Users/pwngwc/Apkcode/MyWorld
export JAVA_HOME=/opt/homebrew/Cellar/openjdk@17/17.0.19/libexec/openjdk.jdk/Contents/Home
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

### 已执行测试

| 测试 | 方式 | 结果 |
| --- | --- | --- |
| 编译 | `assembleDebug`（含 CMake/JNI） | 成功 |
| 单元测试 | `testDebugUnitTest` | 17 项全部通过（DraftParser 8 / LocalRules 5 / Money 4） |
| 浅色主题 | 模拟器 UI | 星球/人脉/图谱/记录/详情/对话均为奶油底、纸白卡、品牌绿；系统栏深色图标 |
| 导航返回栈 | 模拟器 UI | 图谱选中李蔓 → 共同记忆 → 记录详情，连退两次回到图谱，李蔓仍选中、滚动位置保留 |
| 星球地点卡 | 模拟器 UI + 日志 | 地点聚合点选北京，半展开地点卡显示“北京 · 1 条记忆 · 购买咖啡机”；从详情返回后地点卡恢复 |
| 地球聚焦 | JS 桥接日志 | 选择地点触发 `focusMarker`，260ms 镜头移动 + 一次性扩散环；无头模拟器截图不显示 WebView 层 |
| 图谱选中 | 模拟器 UI | 点李蔓后绿色描边、相关连线加深、其他节点淡化；人物卡显示上次联系与共同记忆 1 条 |
| 记录 AI 整理 | 模拟器 + MiniCPM | 输入咖啡机 1299 元，本机生成草稿（消费 1299.00、物品 Coffee machine、存放 Kitchen）；取消待办后“确认保存 3 项” |
| 记录入库核对 | 拉取 `myworld.db` | 最新 source=`ai`；消费 129900 分、物品 1 条、待办 0 条，与取消勾选一致 |
| 对话未加载保护 | 模拟器 UI | 模型未加载时发送保留输入、不写入用户消息；加载后正常回复 |
| 跨页状态保留 | 模拟器 UI | 记录文字、对话草稿 `hi`、图谱选中与滚动位置在切页后保留 |
| 地球卡位置 | 模拟器 UI | 星球页顺序改为标题 → 地球卡 → 数据概览 → 筛选 → 最近记忆 |
| 示例图片案例 | 模拟器 UI | 记录页显示咖啡机订单、上海夜景、比赛海报三张示例；点按载入预览，可直接交给 AI 识别 |
| 图片检索 | 模拟器 UI | 对话页模型未加载时输入 `1299`，出现“找到 1 张相关图片”，缩略图为“购买咖啡机”；输入保留、未写用户消息 |
| 图片详情 | 模拟器 UI | 点击检索结果打开记录详情，显示“图片识别 · 画面内容”，示例记录文字区提示可用 AI 重新整理 |
| 图片视觉推理 | 模拟器 + JNI | 视觉投影加载成功 `vision=yes`；示例图片推理在无 GPU 模拟器运行约 10 分钟仍未完成，未取得最终 OCR 结果 |
| 最终 APK 启动 | 模拟器 | v1.5.0 安装启动正常，无 FATAL EXCEPTION |
| 对话流式输出 | 模拟器 + MiniCPM | 发送后 4 秒内出现「正在本机生成 · N 秒」与「停止生成」；模型输出（含中文）实时写入气泡 |
| 对话停止生成 | 模拟器 + MiniCPM | 生成中点「停止生成」后显示「已停止生成」，不再继续计时；预填阶段按 256 token 分块检查取消 |
| 中文输出 | 模拟器 + MiniCPM | 英文提问 `hello` 得到中文回复；系统提示词要求除品牌/型号/网址外全部简体中文 |
| 头部精简 | 模拟器 UI | 7 个主页面只保留一行标题（19sp）；对话页头部单行显示模型连接状态与清空；气泡不再显示署名与时间 |
| 时空记忆改版 | 模拟器 UI | 两行吸顶头部（标题 + 搜索 + 带数量筛选 / 四视图等宽 + 绿色下划线）；搜索原位展开；筛选面板显示「查看 N 条结果」后生效，下滑取消；地点按城市分组；时间线按日折叠 + 「时间待确认」；物品/消费视图新卡片 |
| 记忆滚动与回顶 | 模拟器 UI + 截图像素比对 | 滚动后切换视图再返回，滚动位置逐像素一致；再点底部「记忆」回到列表顶部（吸顶头部在滚动截图中保持逐像素一致） |
| 星球最近记忆 | 模拟器 UI | 「最近记忆」改用与记忆页一致的紧凑卡片：标题两行、金额右上、摘要两行、地点/类型/待办胶囊 |
| 我的页模型状态 | 模拟器 UI | 显示主模型已导入 / 视觉投影已导入 / 已加载或未加载；加载失败标红 |
| 推理线程选择 | JNI 日志 | 按最高频率挑选性能核；模拟器日志 `model loaded ctx=2048 threads=4 vision=yes` |
| 地球标记侧缘 | 代码 + WebView 加载 | 光晕按法线与视线夹角在球体侧缘淡出，避免光斑越过轮廓；无头模拟器截屏仍不含 WebView 图层 |
| v1.5.1 冷启动 | 模拟器 `am start -W` | 稳定后 3 次为 1.33 / 1.54 / 1.33 秒（安装后首次 6.6 秒含 dex 优化与 WebView 首次初始化） |
| v1.5.1 记忆页滑动 | 模拟器 `dumpsys gfxinfo` | 图片缓存前：janky 95.8%、50th 93ms、99th 250ms；缓存后：janky 93.0%、50th 89ms、99th 117ms。同环境下纯文字「意图」页 50th 77ms，说明剩余卡顿主要来自模拟器软件渲染 |
| 地球切回 | WebView 日志 + UI 树 | WebView 跨标签保留：切走再切回不再出现新的 `page ready` 日志，地球节点立即存在，无「地球加载中」 |
| 快速切页压力 | 模拟器 + logcat | 星球/记忆快速交替 12 次：无崩溃、无 `already has a parent`、进程 PID 不变 |
| 前后台切换 | 模拟器 | 进入后台再回前台，地球仍在且无重载；生命周期暂停/恢复生效 |
| 加载模型后稳定性 | 模拟器 + MiniCPM | 模型加载后 PSS ≈ 2.05 GB（含 1.7 GB 模型），对话正常；再进入地球页无 OOM/ANR |
| 模型卸载线程 | 代码 + 构建 | 删除 1.7 GB 文件与释放原生内存改到 `Dispatchers.IO`，避免主线程卡死；未做真实卸载回归（会删除模拟器内模型） |
| 内置模型打包 | APK 内容检查 | `assets/models/` 含两个 GGUF，均为 `Stored`（不压缩）：641 MB 主模型 + 1.03 GB 视觉投影；APK 合计 1.80 GB |
| 全新安装自动安装 | 模拟器（卸载后重装） | 首启后 `files/models` 两个文件大小与内置资产完全一致；模型页显示「内置模型」「主模型已导入」「视觉投影已导入」，无需手动导入 |
| 内置模型可用性 | 模拟器 + MiniCPM | 加载日志 `model loaded ctx=2048 threads=4 vision=yes`；对话返回中文回复；进程 PSS ≈ 2.0 GB（含模型） |
| 安装空间占用 | 模拟器 `/data` | 安装后已用 2.0 GB；首次复制 1.78 GB 后已用约 3.6 GB、剩余约 1.9 GB；建议安装前 ≥ 4.5 GB 可用 |
| v1.7.0 星球降级 | 模拟器（停用 WebView 后启动） | 首页显示“3D 地球不可用，已切换为平面地图”，地球贴图与 5 个地点标记正常绘制，无崩溃；恢复 WebView 后 3D 地球正常 |
| v1.7.0 地球就绪判定 | 代码 + 模拟器 | 只有页面贴图加载完成（JS `onReady`）才算就绪；8 秒未就绪自动降级，可点“重试 3D” |
| v1.7.0 对话发图 | 模拟器 + MiniCPM | 输入栏“添加图片”→ 选图 → 预览 → 发送；模型用中文描述图片内容与可见文字（模拟器约 11 分钟出结果） |
| v1.7.0 整理生成事项 | 模拟器 + MiniCPM | 文本输入 → 中文草稿：标题、摘要、事件类型、金额 1299、物品“咖啡机”、存放“厨房”、保修“两年”；待办按提醒线索保留（英文输入也能识别） |
| v1.7.0 截断补全 | 单元测试 + 代码 | 输出被截断时自动补全 JSON，仍失败则按字段提取；整理输出上限提高到 900 token |
| v1.7.0 中文强制 | 代码 + 模拟器 | 对话与整理结果均为简体中文；没有中文字符时用同一个端侧模型改写 |
| v1.7.1 示例照片 | 模拟器 + 数据库核对 | 全新安装后 5 条示例事件全部带真实照片：购买咖啡机→coffee、上海旅行→bund、收藏杭州餐厅→restaurant、收藏比赛→exhibition、成都火锅→hotpot；物品“咖啡机”也带照片；记忆页卡片缩略图正常显示 |
| v1.7.1 旧数据迁移 | 代码 + 数据库核对 | 启动时把示例记录的旧占位图路径替换为内置照片，只影响示例数据，不动真实记录 |
| v1.7.2 对话记录卡片（本地规则） | 模拟器 UI + 数据库核对 | 模型未加载时发送「帮我记一下明天7点起来」，气泡出现记录卡片：标题“明天7点起来”、时间 2026-12-13 07:00（明天7点）、待办“明天7点起来”，标签为“本地规则（非 AI）”；点「确认保存」后事件与待办入库（`source=manual`），卡片变为“已保存 · 查看记录” |
| v1.7.2 对话记录卡片（端侧模型） | 模拟器 + MiniCPM | 加载模型后发送同一条消息，卡片标签为“端侧模型整理”，时间同样换算为 2026-12-13 07:00；保存后 `source=ai` |
| v1.7.2 不保存 | 模拟器 UI + 数据库核对 | 点「不保存」后卡片消失，`draft_json` 清空，事件表不新增记录 |
| v1.7.2 相对时间换算 | 单元测试 | 明天7点、后天下午3点半、今晚8点、下周三、12月25日均换算正确；“下个月”“改天”不换算；“一点”不会被当成钟点；只说钟点且已过去时顺延到明天 |
| v1.7.2 记录意图识别 | 单元测试 | “帮我记一下…”“提醒我…”“花了35元”判为记录；“今天该联系谁”“总结一下我的人脉”“写一条问候消息”仍走普通聊天 |
| v1.7.2 对话库升级 | 模拟器 + sqlite3 | 把 `chat_messages` 回退为 v3 结构（无 `draft_json` / `saved_event_id`、`user_version=3`）后启动，应用自动升级到 v4 并补齐两列，历史消息与已有记录不受影响 |
| v1.7.3 关联列索引 | sqlite3 实测（3000 条事件） | 加索引前时间线查询 425.5 ms（`EXPLAIN QUERY PLAN` 显示 expenses/items/intents 各一次 `SCAN x`），加索引后 3.1 ms（全部变为 `SEARCH ... USING INDEX`），约 136 倍 |
| v1.7.3 索引迁移 | 模拟器 + sqlite3 | 把库回退到 `user_version=4` 并删掉 8 个新索引后启动，应用自动升到 5 并重建全部 19 个索引，示例数据与记录不受影响 |
| v1.7.3 刷新竞态 | 代码 + 模拟器 | 连续触发刷新时取消上一轮并用序号兜底，旧结果不会再晚到覆盖新结果 |
| v1.7.3 消费页懒加载 | 模拟器 UI | 消费页改为 `LazyColumn` + 稳定 key，改写后“本月支出/分类/地点/最近消费”数值与改动前一致（¥1,387.00、家居 ¥1,299、餐饮 ¥88） |
| v1.7.3 头像解码 | 代码 + 模拟器 | 头像与关系图谱改用共享的按尺寸解码（192px / 96px）与 LRU 缓存；图谱页正常渲染、无崩溃，PSS ≈ 157 MB（示例联系人无头像，故内存收益需真机带图验证） |
| 数据库升级 | v1.0.0 覆盖安装到 v1.1.0 | 旧记忆 7、地点 5、意图 4 保留；新表自动创建 |
| 示例人脉 | 模拟器 UI | 自动补种 20 位示例人脉，关系覆盖大学室友、工作同事、铁哥们、家人、客户等 |
| 旧数据升级 | 模拟器 UI | 旧 6 位示例补齐具体关系并追加 14 位；名录 21 位（20 示例 + 1 真实） |
| 种子版本 | SharedPreferences | `people_seed_version=3`，删除示例联系人后重启不再自动补回 |
| 今天联系谁 | 模拟器 UI | 11 位建议；生日、计划联系、联系节奏原因正确；农历生日正常显示 |
| 名录与拼音 | 模拟器 UI | 搜索 `zhouning` 命中“周宁”；具体关系标签（大学室友等）优先显示 |
| 关系图谱 | 模拟器 UI | 中心“我”、20 个头像节点、关系色连线与介绍人紫色虚线正常 |
| 端侧对话页 | 模拟器 UI | 第 7 个底部导航「对话」；模型未加载/已加载状态、快捷问题、清空对话正常 |
| 端侧对话回复 | 模拟器 + MiniCPM | 问“今天该联系谁”，返回周宁今天生日、小满 2 天后生日等真实本地数据；输出已去掉 `<think>` 标签 |
| 对话持久化 | 重启应用 | 用户与助手消息保存在 `chat_messages`，重启后仍可查看 |
| 人物详情 | 模拟器 UI | 生日/农历、节奏、上次/下次联系、电话、备注、介绍人正常 |
| 共同记忆 | 模拟器 UI | 从地图记忆选择器关联“生活记录”，详情显示照片、日期与地点 |
| 联系记录 | 模拟器 UI（“发了，记一下”） | 新增消息记录；上次联系更新为今天，下次联系自动顺延 60 天 |
| 联系TA | 模拟器 UI | 6 个场景模板可切换；复制后出现“发了，记一下”确认卡 |
| MiniCPM 加载 | 模拟器 + JNI 日志 | 641 MB 主模型 + 1.03 GB 视觉投影（合计约 1.78 GB）加载成功：`model loaded ctx=2048 threads=4 vision=yes` |
| AI 写消息 | 模拟器 + 端侧模型 | 生成“周宁，最近在成都玩篮球旅行怎么样？”，带“AI 生成”标记，可继续编辑 |
| AI 下一步 | 模拟器 + 端侧模型 | 返回一条可执行建议，标注“AI 生成”；生成耗时约 20-35 秒 |
| 底部安全区 | 模拟器 UI | 编辑页保存按钮不再被系统导航栏遮挡 |
| 崩溃检查 | `adb logcat` | 无 FATAL EXCEPTION |
| 权限检查 | `aapt2 dump permissions` | 仅 `POST_NOTIFICATIONS` 与系统动态接收器权限；无 INTERNET |
| 3D 地球 | WebView 日志 + WebGL 像素采样 | 本地模块与贴图加载成功；无头模拟器截图中 WebView 图层为空 |

> 说明：无头模拟器中 WebView 使用独立渲染层，`adb screencap` 不会捕获该图层，因此地球在截图中显示为空白；已用 WebGL `readPixels` 采样确认实际有绘制。真机上该图层会正常显示（仍需真机复核）。

---

## 三、功能清单

```mermaid
flowchart LR
  IN["一句话 / 一张照片"] --> M["MiniCPM-V 4.7<br/>本机推理"]
  M --> C["记录卡片 / 草稿"]
  C --> Q{"你确认吗"}
  Q -->|保存| DB[("Room 数据库")]
  Q -->|不保存| X["丢弃草稿"]
  DB --> T["时间线 · 地球 · 提醒"]
  classDef input fill:#F7E6C4,stroke:#C9A45C,color:#4A3722
  classDef ai fill:#EFD3CE,stroke:#C08B82,color:#5E322B
  classDef db fill:#E3E1EE,stroke:#A99FC2,color:#3F3560
  classDef ok fill:#DCEAE6,stroke:#8FBDB2,color:#1B4640
  class IN input
  class M,C,Q ai
  class DB db
  class T,X ok
```

| 功能 | 完成状态 | 测试方式 | 实际结果 | 限制 |
| --- | --- | --- | --- | --- |
| 中文界面与 7 个底部导航 | 已完成 | 模拟器 UI | 星球/人脉/对话/记忆/记录/意图/我的 | — |
| 浅色纸感主题 | 已完成 | 模拟器 UI | 奶油背景、纸白卡、品牌绿强调、深墨文字；系统栏深色图标 | 真机配色需复核 |
| 星球页顺序 | 已完成 | 模拟器 UI | 标题 → 地球卡 → 数据概览 → 时间/分类筛选 → 最近记忆 | — |
| 逐层返回栈 | 已完成 | 模拟器 UI | 人物 → 共同记忆 → 记录详情逐层返回；底部栏在二级页隐藏 | 未接预测性返回手势跟随 |
| 跨页状态保留 | 已完成 | 模拟器 UI | tab 筛选、滚动、记录文字、对话草稿在切页后保留 | 进程被杀后依赖 rememberSaveable |
| 本地 3D 地球（Three.js/WebGL） | 已完成 | WebView 日志/像素采样 | 贴图与场景加载成功；设备不支持或 8 秒未就绪时自动降级为平面地图 | 无头模拟器截屏不显示 WebView 图层 |
| 地球拖动旋转、双指缩放、自动旋转、交互后恢复 | 已完成 | 代码与 WebView 加载验证 | 逻辑已实现 | 未做真机手势回归 |
| 地点标记、分类颜色、同坐标聚合 | 已完成 | 数据与渲染日志 | 坐标合法才渲染 | — |
| 点击标记打开地点卡 | 已完成 | 代码 + JS 桥接日志 | 标记点击 → 地点卡；一次性扩散环 + 260ms 镜头移动；JS 桥 ID 白名单 | 无头模拟器未做精准点选 |
| 星球地点卡 | 已完成 | 模拟器 UI | 半展开显示地点、记录数、最近一条缩略图/标题；可上拉查看全部；详情返回后恢复 | 面板高度依赖内容 |
| 地点与列表同筛选 | 已完成 | 代码实现 | 时间/分类使用同一份 `filteredEntries` 计算标记、地点卡和列表 | 未定位列表仍为全量 |
| 全部/旅行/消费/记忆/意图筛选 | 已完成 | 模拟器 UI | 正常 | — |
| 本月/本年/全部时间筛选 | 已完成 | 模拟器 UI | 正常 | — |
| 未定位记录入口 | 已完成 | 模拟器 UI | 正常 | — |
| 数据概览（记忆/地点/意图/本月消费） | 已完成 | 模拟器 UI | 数字正确 | 本月消费仅统计 CNY |
| 文字记录、图片记录、图文混合 | 已完成 | 模拟器 UI + 系统图片选择器 | 选择、复制、预览、保存、详情展示均成功 | 未用超大图/长图做压力测试 |
| 图片复制到私有目录、缩略图、方向修正 | 已完成 | 模拟器 UI + 代码实现 | 实测图片可导入并显示 | 未做大量图片压力测试 |
| EXIF 拍摄时间/坐标读取与用户确认 | 已完成 | 代码实现 | 不可用时明确显示，不自动采用 | 测试截图为 PNG，无 EXIF；未用真实相机照片回归 |
| 记忆页日期/分类/地点筛选 | 已完成 | 模拟器 UI | 底部筛选面板中编辑类型/时间/地点，预览「查看 N 条结果」后生效；地点按城市分组 | 地点筛选基于记录地点名称 |
| 物品档案手动新增/编辑/删除 | 已完成 | 模拟器 UI | 新增入口与编辑对话框可用 | — |
| 地点聚合列表 | 已完成 | 模拟器 UI | 按地点名称分组并显示数量 | 聚合以地点名称为键 |
| 结构化草稿编辑与确认保存 | 已完成 | 模拟器 UI | 逐项可改，确认后入库；勾选消费/物品/待办实时更新“确认保存 N 项” | — |
| 记录 AI 整理（真实端侧） | 已完成 | 模拟器 + MiniCPM | 文字/图片输入 → 本机模型 → JSON 校验 → 展开可编辑草稿；失败可重试或手动填写 | 无 GPU 模拟器约 5 分钟/次；真机未测 |
| 示例图片案例 | 已完成 | 模拟器 UI | 咖啡机订单/上海夜景/比赛海报三张示例；点按载入，AI 整理时走真实视觉推理 | 示例结果不会预填，避免伪造 AI |
| 图片画面与文字记录 | 已完成 | 详情页 | AI 整理的 summary 作为“画面内容”，visible_text 作为“图片中的文字”随记录保存；详情页“图片识别”区展示 | 示例数据未跑视觉模型时文字区显示“未识别到文字” |
| 对话图片模糊检索 | 已完成 | 模拟器 UI | 对话发送时在本地图片记录中按标题/摘要/识别文字做 2-gram 模糊匹配，顶部显示缩略图结果，点击打开详情 | 仅检索带图片的记录；不是向量语义搜索 |
| 对话记录卡片（生成事件/待办） | 已完成 | 模拟器 + 数据库 | 「帮我记一下明天7点起来」在对话里生成记录卡片（标题/时间/待办/消费/物品/地点），端侧模型优先、失败或未加载时退回本地规则并标注“本地规则（非 AI）”；相对时间换算成本机时间；「确认保存」写入事件与待办，「不保存」丢弃草稿 | 城市级坐标不会自动确认，记录进“未定位记忆”；卡片不能直接编辑，需保存后在详情页修改 |
| AI 结果保存闭环 | 已完成 | 模拟器 + 数据库 | 保存后留在原页显示“已保存 N 项”，可查看记忆/再记一条/有坐标时在星球查看 | 分享/撤销未实现 |
| 手工消费/物品/待办录入 | 已完成 | 模拟器 UI | 三条关联数据均正确 | — |
| 金额定点存储（分） | 已完成 | 单元测试 | 无浮点误差 | — |
| 时间线/事件/物品档案 | 已完成 | 模拟器 UI | 两行吸顶头部、四个等宽视图、时间线按日折叠与「时间待确认」组、紧凑卡片；滚动位置按视图保留 | — |
| 本地关键词搜索 | 已完成 | 模拟器 UI | 标题/原文/地点/物品/待办；记忆页搜索图标原位展开输入框 | 非语义搜索，界面未标注 AI 搜索 |
| 记录详情、编辑、删除 | 已完成 | 模拟器 UI | 正常 | — |
| 意图银行（状态、分类、来源、排序、无日期分区） | 已完成 | 模拟器 UI | 无日期待办单独分区 | — |
| 本地通知提醒 | 已完成 | 代码实现 | 仅用户主动开启；非精确闹钟 | 未在真机验证通知弹出 |
| 消费统计（总额/分类/地点） | 已完成 | 模拟器 UI | CNY 分开统计；页面改为懒加载列表，聚合只在数据变化时重算 | 不支持汇率换算 |
| 示例世界与一键清除 | 已完成 | 模拟器 UI | 示例标记清晰，清除逻辑隔离 | 默认展示“含示例”，可关闭开关只看真实数据 |
| 模型管理（主模型/视觉投影导入、进度、SHA-256、校验、卸载） | 已完成 | 代码与界面 | 真实 1.78 GB 模型文件导入、校验、加载均成功 | 大文件复制耗时未做压力测试 |
| 人脉首页 | 已完成 | 模拟器 UI | 「今天联系谁」显示 5 位建议与原因；示例数据自动补种 |
| 人脉名录 | 已完成 | 模拟器 UI | 关系筛选、标签、上次联系；`zhouning` 拼音搜索命中周宁 |
| 关系图谱 | 已完成 | 模拟器 UI | 双指缩放、单指平移、复位；第一次点节点只聚焦并在下方显示人物卡，再选“查看人物/共同记忆/联系 TA” | 无头模拟器未做双指手势回归 |
| 共同记忆页 | 已完成 | 模拟器 UI | 图谱 → 人物卡 → 共同记忆 → 记录详情；连续返回恢复选中人物与滚动位置 | — |
| 人物详情与编辑 | 已完成 | 模拟器 UI | 姓名、关系、标签、电话、备注、头像、介绍人、AI 停用开关 |
| 共同记忆 | 已完成 | 模拟器 UI | 关联地图照片/事件，显示照片、日期、地点；可跳转记忆、可取消关联 |
| 联系TA | 已完成 | 模拟器 UI | 问候/生日/跟进/约见/感谢/自定义模板；复制并打开微信或短信 |
| 联系记录 | 已完成 | 模拟器 UI | 见面/电话/消息；可新增、编辑、删除；「发了，记一下」自动更新联系时间 |
| 持续关注 | 已完成 | 模拟器 UI + 代码 | 7/14/30/60/90/180 天节奏；计算下次联系并调度本地提醒 |
| 纪念日 | 已完成 | 模拟器 UI | 生日支持公历/农历；认识纪念日与自定义纪念日；近期提醒列表 |
| 人情往来 | 已完成 | 模拟器 UI | 我送出/我收到礼金、场合、日期、备注与统计 |
| 示例人脉 | 已完成 | 模拟器 UI | 20 位示例人物，含大学室友、工作同事、铁哥们、家人等具体关系，带介绍人、互动、纪念日与地图记忆关联 |
| 端侧对话 | 已完成 | 模拟器 + MiniCPM | 独立「对话」页；多轮上下文（最近 8 条）+ 本地人脉/今日建议注入；历史持久化；输出过滤思维链；流式输出与「停止生成」；支持发图并由视觉模型用中文描述图片；记录类消息会生成记录卡片（见上一行）；普通聊天未加载时保留输入不写消息；失败可重试；耗时计时 | 预填很长的提示词时，停止需等当前 256-token 分块完成（真机预计 <1 秒） |
| 端侧 MiniCPM-V 推理 | 已完成 | 模拟器 + JNI | llama.cpp + mtmd 加载主模型与视觉投影；文本/图片推理在本机执行 |
| AI 写消息 | 已完成 | 模拟器 UI | 按场景与联系记录生成可直接发送的消息，标注「AI 生成」 |
| AI 整理聊天 | 已完成 | 代码实现 | 粘贴聊天记录提取近况/跟进事项/约定，可存为联系记录 |
| AI 下一步 | 已完成 | 模拟器 UI | 结合节奏、生日、最近互动给出一条今天可执行的建议 |
| 个人 AI 停用 | 已完成 | 代码实现 | 每个人可关闭 AI；关闭后三个 AI 入口都拒绝使用该人资料 |
| 独立 OCR 引擎 | 未实现 | — | 界面未宣称 | — |
| 语音识别、视频理解 | 未实现 | — | 界面未宣称 | — |
| AI 语义搜索 | 未实现 | — | 界面未宣称 | — |
| 备份导出/导入（ZIP + 可选图片） | 已完成 | 代码实现 | 包含事件、人脉、互动、纪念日、礼金、记忆关联与头像；导入只新增、按 ID 去重、失败回滚 | 备份未加密 |
| 隐私：无网络权限、不读相册 | 已完成 | `aapt2 dump permissions` | 仅 POST_NOTIFICATIONS（用户开启提醒时申请）；模型与 AI 均在本机 | — |

---

## 四、模型：MiniCPM-V 4.7 1B（端侧推理已集成）

```mermaid
flowchart LR
  A["assets/models<br/>641 MB + 1.03 GB"] --> B["首启复制到<br/>应用私有目录"]
  B --> C["llama.cpp 加载<br/>上下文 2048"]
  C --> D["线程按核心频率<br/>只挑性能核"]
  D --> E["本机推理输出"]
  classDef input fill:#F7E6C4,stroke:#C9A45C,color:#4A3722
  classDef ai fill:#EFD3CE,stroke:#C08B82,color:#5E322B
  classDef ok fill:#DCEAE6,stroke:#8FBDB2,color:#1B4640
  class A input
  class B,C ai
  class D,E ok
```

### 4.1 仓库核验结果

已通过 ModelScope API 核验仓库 `OpenBMB/MiniCPM-V-4.7-1B-gguf` 的当前文件列表（2026-11-30）：

| 文件 | 大小 | SHA-256 | 用途 |
| --- | --- | --- | --- |
| `MiniCPM-V-4_7-1B-Q4_K_M.gguf` | 672,003,680 B（约 641 MB） | `f18f594747e5317ab490cff9c06339c9cfb89acbe2f02ebc48a4e167bc23576d` | 主模型 |
| `mmproj-model-f16.gguf` | 1,110,117,984 B（约 1.03 GB） | `fb9cc047a3cdad5317fd8433a4aeda2d22f00f02ca4bd93b34ad84165b25a900` | 视觉投影（图片理解必需） |

- 两个文件均为 GGUF 格式，**建议成对导入**；只导入主模型也可使用文本能力，图片理解需要视觉投影。
- 仓库还提供 F16/Q8_0/Q6_K/Q5_K_M/IQ4_XS 等量化版本，本应用首版按需求使用 Q4_K_M。
- 官方 `MiniCPM-V-Apps` README 明确支持 **MiniCPM-V 4.7 1B**，Android 示例通过 `llama.cpp` 在本机推理；本应用使用同一条 llama.cpp + mtmd 技术路线。
- 模型文件**已内置在 APK**（`assets/models/`，合计约 1.78 GB，APK 约 1.80 GB）；首次启动自动复制到应用私有目录，完成后即可加载。仍支持通过「重新导入」替换其他 GGUF 量化版本。
- 模型权重版权归 OpenBMB / MiniCPM-V 团队所有；对外分发内置模型的 APK 前，请确认并遵守其模型许可与署名要求。
- 已在 Android 15 arm64 模拟器上完成“全新安装 → 自动安装内置模型 → 加载”的完整验证，日志：`model loaded ctx=2048 threads=4 vision=yes`。

### 4.2 下载地址

```text
https://modelscope.cn/models/OpenBMB/MiniCPM-V-4.7-1B-gguf/resolve/master/MiniCPM-V-4_7-1B-Q4_K_M.gguf
https://modelscope.cn/models/OpenBMB/MiniCPM-V-4.7-1B-gguf/resolve/master/mmproj-model-f16.gguf
```

两个链接均已实测返回 HTTP 200。手机可用浏览器下载，或从电脑传入手机后通过系统文件选择器导入。

### 4.3 模型安装与加载步骤

1. 安装前建议手机剩余存储 ≥ 4.5 GB（APK 约 1.80 GB，首次启动还会复制约 1.78 GB 到应用私有目录）。
2. 安装并首次打开应用，内置模型会在后台自动安装；「我的 → 模型管理」会显示安装进度，完成后主模型与视觉投影均为「已导入」。
3. 点击「加载模型」。状态变为「已加载」，并显示 `llama.cpp CPU · MiniCPM-V（文本 + 视觉）`。
4. 可用“测试文字理解/测试图片理解”验证真实推理；「对话」页与人脉页的 AI 写消息、整理聊天、下一步建议共用同一端侧模型。
5. 打开底部「对话」即可多轮聊天；模型会读取本机人脉与今日建议，不联网。直接说「帮我记一下明天7点起来」这类记录请求，会在气泡里生成记录卡片，确认保存后写入事件与待办（模型未加载时用本地规则整理，卡片会标注“非 AI”）。
6. 如需更换量化版本，可在模型卡片点「重新导入」选择其他 GGUF；卸载模型只删除应用私有目录中的副本，下次启动会从内置资产重新安装。

### 4.4 原生集成说明与性能

- 原生库来自 llama.cpp commit `7d58ebd`，使用 NDK 29 为 `arm64-v8a / android-26` 构建，关闭 OpenMP 与 curl；打包 `libllama.so`、`libmtmd.so`、`libggml*.so` 与 JNI 桥接 `libmyworld_llama.so`。
- JNI 使用 ChatML 模板构造提示词；文本走 `llama_decode` + 采样链，图片走 `mtmd_tokenize` + `mtmd_helper_eval_chunks`，支持 MiniCPM-V 视觉投影。
- 实测加载 641 MB 主模型 + 1.03 GB 视觉投影约 5 秒（mmap），上下文 2048、4 线程；一次人脉 AI 生成约 20-35 秒（无 GPU 的模拟器）。
- 低内存设备建议只导入主模型使用文本功能；模型加载失败会给出明确原因，不伪造输出。
- AI 生成内容统一标注「AI 生成，请核对后使用」；每个人可开启「不把 TA 用于 AI」。
- 「对话」页把最近 8 条消息与本地人脉/今日联系建议拼成提示词；模型输出的 `<think>` 思维链在入库与展示前会被移除；对话仅保存在本机 `chat_messages` 表（v4 起增加 `draft_json`、`saved_event_id` 两列用于记录卡片）。

---

## 五、隐私与数据

```mermaid
flowchart LR
  P["照片 / 文字 / 联系人"] --> L["本机模型推理"]
  L --> DB[("本地数据库")]
  DB --> EX["你手动导出 ZIP"]
  N["清单里没有<br/>INTERNET 权限"] -.-> DB
  classDef input fill:#F7E6C4,stroke:#C9A45C,color:#4A3722
  classDef ai fill:#EFD3CE,stroke:#C08B82,color:#5E322B
  classDef db fill:#E3E1EE,stroke:#A99FC2,color:#3F3560
  classDef ok fill:#DCEAE6,stroke:#8FBDB2,color:#1B4640
  class P input
  class L ai
  class DB db
  class EX,N ok
```

- 应用**不申请 INTERNET 权限**，不上传图片、记录或人脉；APK 权限实测仅 `POST_NOTIFICATIONS` 与 AndroidX 自动生成的动态接收器权限。
- 不读取短信、通讯录、其他应用内容；不扫描相册，只处理用户主动选择的图片。人脉需手动添加或以示例形式提供。
- 端侧 MiniCPM-V 通过 llama.cpp + mtmd 在本机加载，模型文件存放在应用私有目录，不经过任何服务器。
- 「联系TA」只把文案复制到剪贴板并打开微信/短信，不读取聊天内容；是否发送由用户决定。
- 图片复制到应用私有目录，卸载应用会删除；界面已提示先导出备份。
- 本地日志不输出图片路径或个人文本。
- 示例图片为随安装包内置的公开照片（`assets/sample_photos/`，与网页版示例同源），不含真实用户数据；示例记录与人脉在界面上都带“示例”标记。
- 备份 ZIP **未加密**，界面与文档均未声称加密。

---

## 六、第三方资源与许可

```mermaid
flowchart LR
  T["Three.js + 地球纹理"] --> V["3D 星球"]
  C["Compose / Material 3"] --> UI["界面"]
  L["llama.cpp / mtmd"] --> AI["端侧推理"]
  classDef input fill:#F7E6C4,stroke:#C9A45C,color:#4A3722
  classDef ai fill:#EFD3CE,stroke:#C08B82,color:#5E322B
  classDef ok fill:#DCEAE6,stroke:#8FBDB2,color:#1B4640
  class T,C input
  class L ai
  class V,UI,AI ok
```

| 资源 | 许可/来源 |
| --- | --- |
| Three.js r160（本地打包于 `assets/globe/vendor/`） | MIT License |
| 地球贴图 `earth-blue-marble.jpg`、`earth-topology.png` | 来自 three-globe 示例资源（NASA Blue Marble 等公开素材）；随应用本地分发 |
| AndroidX / Jetpack Compose / Material 3 | Apache License 2.0 |
| Kotlin / kotlinx.serialization / kotlinx.coroutines | Apache License 2.0 |
| AndroidX WebKit（WebViewAssetLoader） | Apache License 2.0 |
| AndroidX ExifInterface | Apache License 2.0 |
| llama.cpp / ggml / mtmd（arm64 原生库） | MIT License；commit `7d58ebd`，NDK 29 构建 |
| MiniCPM-V 4.7 1B GGUF 模型 | OpenBMB 模型许可；v1.6.0 起随 APK 内置分发，对外分发前请确认许可与署名要求 |
| 示例记录图片 | 随包内置的真实照片（`assets/sample_photos/`：coffee、bund、restaurant、exhibition、hotpot 及缩略图），与网页版示例同源；记录在界面标注“示例” |

---

## 七、项目结构

```mermaid
flowchart LR
  R["MyWorld/"] --> APP["app/src/main"]
  APP --> K["Kotlin 源码"]
  APP --> AS["assets<br/>示例照片 · 地球纹理"]
  R --> DOC["docs/ 文档与讲稿"]
  R --> VID["video/ 两版成片"]
  classDef input fill:#F7E6C4,stroke:#C9A45C,color:#4A3722
  classDef ok fill:#DCEAE6,stroke:#8FBDB2,color:#1B4640
  class R input
  class APP,K,AS,DOC,VID ok
```

```text
MyWorld/
├── app/src/main/
│   ├── assets/globe/            # 本地 Three.js、地球纹理、离线 HTML/JS
│   ├── cpp/                     # JNI 桥接（llama.cpp + mtmd）与头文件
│   ├── jniLibs/arm64-v8a/       # libllama/libmtmd/libggml*.so/libmyworld_llama.so
│   ├── java/com/myworld/planet/
│   │   ├── data/                # SQLite 数据模型、人脉仓库、日期/农历、备份
│   │   ├── ai/                  # 草稿解析、提示词、模型管理、LlamaCppEngine
│   │   ├── globe/               # WebView 地球容器与安全 JS 桥
│   │   ├── ui/                  # 主页面、详情、人脉详情/编辑/联系TA、模型管理
│   │   ├── ui/people/           # 人脉首页、关系图谱、头像与对话框
│   │   ├── ui/components/       # 通用 UI 组件
│   │   ├── ui/theme/            # 浅色纸感配色与排版
│   │   ├── reminder/            # 本地提醒（仅用户开启后）
│   │   ├── AppViewModel.kt
│   │   ├── MyWorldRoot.kt       # 导航壳（Compose，7 个主入口）
│   │   └── MainActivity.kt
│   └── res/
├── docs/                        # Codex 优化交接文档（实现、界面、操控逻辑）
├── screenshots/                 # 人脉、图谱、AI、模型加载等实机截图
└── app/src/test/                # 金额、草稿解析、本地规则单元测试
```

### 界面截图

| 浅色首页 | 人脉首页（20 位示例） |
| --- | --- |
| ![浅色首页](screenshots/light-home.png) | ![浅色人脉](screenshots/light-people.png) |
| **图谱选中人物** | **共同记忆页** |
| ![图谱选中](screenshots/light-graph-selected.png) | ![共同记忆](screenshots/light-person-memories.png) |
| **星球地点卡** | **AI 可编辑草稿** |
| ![地点卡](screenshots/light-place-sheet.png) | ![AI 草稿](screenshots/light-record-draft.png) |
| **浅色对话** | **图谱总览** |
| ![浅色对话](screenshots/light-chat.png) | ![图谱总览](screenshots/light-graph.png) |
| **地球卡在标题下** | **示例图片案例** |
| ![星球顶部](screenshots/light-planet-top.png) | ![示例图片](screenshots/light-record-samples.png) |
| **对话图片检索** | **图片识别详情** |
| ![图片检索](screenshots/light-chat-image-search.png) | ![图片识别详情](screenshots/light-image-detail.png) |

更多截图见 [`screenshots/`](./screenshots)：v1.2 人脉/图谱/模型加载等历史截图，以及 v1.3/v1.4 浅色与图片检索验收截图。

---

## 八、已知问题

```mermaid
flowchart LR
  I1["模拟器无 GPU"] --> S1["一次整理 70–240 秒"]
  I2["1B 模型容量"] --> S2["复杂票据会漏项"]
  I3["录屏抓不到 WebView"] --> S3["片中地球为离线渲染"]
  classDef input fill:#F7E6C4,stroke:#C9A45C,color:#4A3722
  classDef warn fill:#F3E3D2,stroke:#C9A177,color:#5A3D1E
  class I1,I2,I3 input
  class S1,S2,S3 warn
```

1. **无真机测试**：当前仅 Android 15 arm64 模拟器验证；真机手势、WebView 地球、触觉与模型性能需在 K70 Pro 复核。模拟器为软件渲染（`swiftshader_indirect`），`gfxinfo` 的绝对帧时间偏高，流畅度结论仅用于前后对比。
2. **无头模拟器截屏不含 WebView 覆盖层**：地球在截图中为空白；地点卡、聚焦日志与 JS 桥已通过日志验证，真机需复核实际观感。
3. **共享元素与预测性返回未实现**：当前二级页使用 220ms 横向滑入/淡出 + 可恢复返回栈；照片从缩略图展开、侧滑手势跟随尚未接入。系统返回键逐层返回已实测。
4. **意图完成动画/撤销未实现**：完成仍即时更新状态，没有删除线停留与“撤销”。
5. **记录 AI 在模拟器上较慢**：1B 模型无 GPU，文本整理约 5 分钟；图片视觉推理在模拟器运行约 10 分钟仍未完成，未取得最终 OCR 结果。真机预计明显更快，但未实测。模型输出已做 JSON 提前停止与校验。
6. **图片检索是本地关键词模糊匹配**：按标题/摘要/识别文字做中文 2-gram 与英文数字片段匹配，不是向量语义搜索；仅检索带图片的记录。
7. **流式停止的响应边界**：文本预填按 256 token 分块检查取消，图片按块检查；无 GPU 模拟器上单块解码较慢，点击停止后可能等待数秒。真机预计明显更快，但未实测。
8. **模型内存占用较高**：主模型 + 视觉投影约 1.7 GB；低内存设备建议只导入主模型使用文本能力。
9. **提醒为非精确闹钟**：系统可能有数分钟调度偏差；未申请精确闹钟权限。
10. **备份未加密**：导入按 ID 去重；备份暂不包含聊天历史与人物 `relation_detail`。
11. **未实现**：多图联合分析、独立 OCR 引擎、语音、视频理解、向量语义搜索、自动事件聚类、生活周报。界面均未标记为可用。
12. **APK 体积较大**：内置模型后安装包约 1.80 GB；首次启动会复制约 1.78 GB 到应用私有目录，建议安装前 ≥ 4.5 GB 可用存储。低存储设备请先清理空间，或改用“仅导入模型”的旧包。
13. **3D 地球依赖设备 WebView/WebGL**：WebView 不可用或 8 秒内贴图未加载完成时，首页自动切换为平面地图（可点“重试 3D”）；无头模拟器录屏不包含 WebView 图层。

---

## 九、后续优化建议

```mermaid
flowchart LR
  A["更小的视觉投影"] --> B["首启更快 · APK 更小"]
  C["JSON 用 grammar 约束"] --> D["少重试 · 更稳"]
  E["真机评测矩阵"] --> F["给出分档耗时"]
  classDef input fill:#F7E6C4,stroke:#C9A45C,color:#4A3722
  classDef ok fill:#DCEAE6,stroke:#8FBDB2,color:#1B4640
  class A,C,E input
  class B,D,F ok
```

1. 在 arm64 真机（K70 Pro）复测：冷启动、列表滑动帧时间、地球返回速度、模型加载/推理耗时、峰值内存、发热、触觉与通知弹出。
2. 接入照片共享元素转场与 Predictive Back 手势跟随；为意图完成增加删除线停留与撤销。
3. 在真机复测流式输出与停止的响应延迟，并继续精简记录整理提示词。
3. 关系图谱增加拖动/缩放与按关系聚类；人物较多时支持搜索定位节点。
4. 可选接入系统通讯录导入（需新增 READ permission 并更新隐私说明）。
5. 增加 PIN/生物识别应用锁与加密备份，再在界面标注相应安全能力。
6. 多币种分别汇总与汇率（若未来需要联网汇率，需新增网络权限并更新隐私说明）。
