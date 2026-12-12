package com.myworld.planet

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myworld.planet.ai.ChatDraft
import com.myworld.planet.ai.ChatDraftBuilder
import com.myworld.planet.ai.ChatRecordCue
import com.myworld.planet.ai.DraftParseResult
import com.myworld.planet.ai.DraftParser
import com.myworld.planet.ai.ExtractedDraft
import com.myworld.planet.ai.ModelManager
import com.myworld.planet.ai.ModelLoadStatus
import com.myworld.planet.ai.PromptBuilder
import com.myworld.planet.data.BackupCodec
import com.myworld.planet.data.Anniversary
import com.myworld.planet.data.CelebrationItem
import com.myworld.planet.data.ChatMessage
import com.myworld.planet.data.ContactScenario
import com.myworld.planet.data.ContactSuggestion
import com.myworld.planet.data.DetailBundle
import com.myworld.planet.data.EventType
import com.myworld.planet.data.Expense
import com.myworld.planet.data.ExpenseRow
import com.myworld.planet.data.GiftDirection
import com.myworld.planet.data.GiftRecord
import com.myworld.planet.data.GiftSummary
import com.myworld.planet.data.GiftWithPerson
import com.myworld.planet.data.GlobeMarker
import com.myworld.planet.data.ImageSearchHit
import com.myworld.planet.data.ImageStore
import com.myworld.planet.data.Intent
import com.myworld.planet.data.IntentStatus
import com.myworld.planet.data.Interaction
import com.myworld.planet.data.InteractionKind
import com.myworld.planet.data.Item
import com.myworld.planet.data.MyWorldDb
import com.myworld.planet.data.PeoplePrompts
import com.myworld.planet.data.PeopleRepository
import com.myworld.planet.data.Person
import com.myworld.planet.data.PersonDetail
import com.myworld.planet.data.PersonMemory
import com.myworld.planet.data.Place
import com.myworld.planet.data.SampleImages
import com.myworld.planet.data.SaveRequest
import com.myworld.planet.data.TimeBounds
import com.myworld.planet.data.TimeRange
import com.myworld.planet.data.TimelineEntry
import com.myworld.planet.data.WorldRepository
import com.myworld.planet.data.WorldStats
import com.myworld.planet.reminder.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WorldRepository(MyWorldDb.get(application))
    private val peopleRepository = PeopleRepository(MyWorldDb.get(application))
    private val imageStore = ImageStore(application)
    val modelManager = ModelManager(application, repository)

    private val prefs = application.getSharedPreferences("myworld", 0)

    var timeline by mutableStateOf<List<TimelineEntry>>(emptyList())
        private set
    var items by mutableStateOf<List<Item>>(emptyList())
        private set
    var intents by mutableStateOf<List<Intent>>(emptyList())
        private set
    var expenses by mutableStateOf<List<ExpenseRow>>(emptyList())
        private set
    var places by mutableStateOf<List<Place>>(emptyList())
        private set
    var stats by mutableStateOf(WorldStats(0, 0, 0, 0))
        private set
    var unlocated by mutableStateOf<List<TimelineEntry>>(emptyList())
        private set

    var people by mutableStateOf<List<Person>>(emptyList())
        private set
    var contactSuggestions by mutableStateOf<List<ContactSuggestion>>(emptyList())
        private set
    var celebrations by mutableStateOf<List<CelebrationItem>>(emptyList())
        private set
    var giftSummary by mutableStateOf(GiftSummary(0, 0))
        private set
    var recentGifts by mutableStateOf<List<GiftWithPerson>>(emptyList())
        private set

    var chatMessages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set
    var chatBusy by mutableStateOf(false)
        private set
    var chatError by mutableStateOf<String?>(null)
        private set
    var chatImageResults by mutableStateOf<List<ImageSearchHit>>(emptyList())
        private set

    /** 对话回复正在生成的内容，会实时增长；为空表示当前没有流式输出。 */
    var chatStreaming by mutableStateOf("")
        private set

    /** 对话当前阶段文案（例如“正在用端侧模型整理记录…”）。 */
    var chatPhase by mutableStateOf("")
        private set

    /** 记录页 AI 整理的实时输出，以及当前阶段（看图 / 整理 / 输出）。 */
    var organizeStreaming by mutableStateOf("")
        private set
    var organizePhase by mutableStateOf("")
        private set

    /** 人脉 AI（写消息、整理聊天、下一步建议）正在生成的内容。 */
    var aiStreaming by mutableStateOf("")
        private set

    private var lastChatPrompt: String? = null
    private var lastChatImagePath: String? = null
    private var lastChatThumbPath: String? = null
    private var lastChatRecordMode = false

    /** 从记录保存结果跳到星球时，携带要定位的地点。 */
    var pendingGlobeFocus by mutableStateOf<GlobeFocus?>(null)
        private set

    var showSample by mutableStateOf(true)
        private set
    var searchQuery by mutableStateOf("")
        private set
    var onboardingDone by mutableStateOf(prefs.getBoolean("onboarding_done", false))
        private set
    var refreshing by mutableStateOf(false)
        private set

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    /** 供界面提示使用（会显示在应用底部的 Snackbar）。 */
    fun postMessage(text: String) {
        _messages.trySend(text)
    }

    init {
        modelManager.refresh()
        refreshAll()
        refreshChat()
        viewModelScope.launch {
            // 内置模型：首次启动在后台复制到应用私有目录，不阻塞首屏。
            val installed = runCatching { modelManager.installBundledModelsIfNeeded() }.getOrDefault(false)
            if (installed) {
                _messages.trySend("内置模型已安装完成，可在「我的 → 端侧模型」中加载。")
            }
        }
        viewModelScope.launch {
            // 旧版本示例用的是程序绘制占位图；启动时换成随包内置的真实照片。
            val migrated = withContext(Dispatchers.IO) {
                runCatching { repository.migrateSamplePhotos(getApplication()) }.getOrDefault(false)
            }
            if (migrated) refreshAll()
        }
        viewModelScope.launch {
            val created = withContext(Dispatchers.IO) { peopleRepository.seedSamplePeople() }
            var upgraded = false
            if (prefs.getInt("people_seed_version", 0) < PEOPLE_SEED_VERSION) {
                upgraded = withContext(Dispatchers.IO) { peopleRepository.upgradeSamplePeople() }
                prefs.edit().putInt("people_seed_version", PEOPLE_SEED_VERSION).apply()
            }
            if (created || upgraded) refreshAll()
        }
    }

    private var refreshJob: kotlinx.coroutines.Job? = null
    private var refreshSeq = 0

    fun refreshAll() {
        val includeSample = showSample
        val query = searchQuery
        // 连续触发（搜索、切筛选、保存后刷新）时只保留最后一次结果：
        // 先取消上一轮，并用手写序号兜底，避免旧结果晚到覆盖新结果。
        refreshJob?.cancel()
        val seq = ++refreshSeq
        refreshing = true
        refreshJob = viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val timelineData = repository.timeline(query = query, includeSample = includeSample)
                    val itemsData = repository.items(includeSample)
                    val intentsData = repository.intents(includeSample)
                    val expensesData = repository.expenses(includeSample)
                    val placesData = repository.places(includeSample)
                    val statsData = repository.stats(includeSample)
                    // 未定位记录直接从时间线结果里筛，不再重复跑一次全表查询。
                    val unlocatedData = repository.unlocatedOf(timelineData)
                    val peopleData = peopleRepository.people(includeSample)
                    val suggestionsData = peopleRepository.suggestions(includeSample)
                    val celebrationsData = peopleRepository.celebrations(includeSample)
                    val giftSummaryData = peopleRepository.giftSummary(includeSample)
                    val giftsData = peopleRepository.recentGifts(includeSample)
                    Snapshot(
                        timelineData, itemsData, intentsData, expensesData, placesData,
                        statsData, unlocatedData, peopleData, suggestionsData,
                        celebrationsData, giftSummaryData, giftsData,
                    )
                }
            }.onSuccess { snapshot ->
                if (seq != refreshSeq) return@onSuccess
                timeline = snapshot.timeline
                items = snapshot.items
                intents = snapshot.intents
                expenses = snapshot.expenses
                places = snapshot.places
                stats = snapshot.stats
                unlocated = snapshot.unlocated
                people = snapshot.people
                contactSuggestions = snapshot.suggestions
                celebrations = snapshot.celebrations
                giftSummary = snapshot.giftSummary
                recentGifts = snapshot.gifts
            }.onFailure { error ->
                if (error is kotlinx.coroutines.CancellationException) return@onFailure
                if (seq != refreshSeq) return@onFailure
                _messages.trySend("读取数据失败：${error.message ?: "未知错误"}")
            }
            if (seq == refreshSeq) refreshing = false
        }
    }

    private data class Snapshot(
        val timeline: List<TimelineEntry>,
        val items: List<Item>,
        val intents: List<Intent>,
        val expenses: List<ExpenseRow>,
        val places: List<Place>,
        val stats: WorldStats,
        val unlocated: List<TimelineEntry>,
        val people: List<Person>,
        val suggestions: List<ContactSuggestion>,
        val celebrations: List<CelebrationItem>,
        val giftSummary: GiftSummary,
        val gifts: List<GiftWithPerson>,
    )

    fun updateSearchQuery(query: String) {
        if (searchQuery == query) return
        searchQuery = query
        refreshAll()
    }

    fun updateShowSample(value: Boolean) {
        showSample = value
        refreshAll()
    }

    fun completeOnboarding(withSample: Boolean) {
        onboardingDone = true
        prefs.edit().putBoolean("onboarding_done", true).apply()
        if (withSample) {
            viewModelScope.launch {
                withContext(Dispatchers.IO) {
                    repository.seedSampleWorld(getApplication())
                    peopleRepository.seedSamplePeople()
                    peopleRepository.upgradeSamplePeople()
                }
                refreshAll()
                _messages.trySend("示例世界已创建，所有示例记录都带有“示例”标记。")
            }
        }
    }

    fun seedSampleWorld() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.seedSampleWorld(getApplication())
                peopleRepository.seedSamplePeople()
                peopleRepository.upgradeSamplePeople()
            }
            refreshAll()
            _messages.trySend("示例世界已创建。")
        }
    }

    fun clearSampleWorld() {
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) {
                repository.clearSampleData() + peopleRepository.clearSamplePeople()
            }
            withContext(Dispatchers.IO) {
                files.forEach { path -> imageStore.delete(path) }
            }
            refreshAll()
            _messages.trySend("示例数据已清除，真实记录不受影响。")
        }
    }

    /** 保存前先复制图片到私有目录；失败时返回 null 并提示用户。 */
    suspend fun importImage(uri: Uri): ImageStore.Saved? = withContext(Dispatchers.IO) {
        runCatching { imageStore.saveFromUri(uri) }
            .onFailure { error ->
                android.util.Log.w("MyWorldImage", "image import failed: ${error.javaClass.simpleName}")
            }
            .getOrNull()
    }

    suspend fun readExif(uri: Uri): ImageStore.ExifInfo = withContext(Dispatchers.IO) {
        imageStore.readExif(uri)
    }

    suspend fun saveRecord(request: SaveRequest): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val (eventId, _) = repository.save(request)
            withContext(Dispatchers.Main) { refreshAll() }
            eventId
        }
    }

    /**
     * 记录页 AI 整理：真实走端侧模型，输出经 DraftParser 校验后返回可编辑草稿。
     * 失败时保留原始输入，由页面提供重试或手动填写。
     */
    suspend fun organizeRecord(rawText: String, imagePath: String?): Result<ExtractedDraft> =
        withContext(Dispatchers.IO) {
            if (rawText.isBlank() && imagePath == null) {
                return@withContext Result.failure(IllegalStateException("先写一句或选一张图片"))
            }
            if (modelManager.state.value.loadStatus != ModelLoadStatus.LOADED) {
                return@withContext Result.failure(IllegalStateException("端侧模型尚未加载"))
            }
            val userPrompt = PromptBuilder.buildUserPrompt(
                rawText.ifBlank { "请阅读图片，提取可见文字和可以保存的信息。" },
                java.time.OffsetDateTime.now().toString(),
                java.util.TimeZone.getDefault().id,
            )
            organizePhase = if (imagePath != null) "正在看图…" else "正在整理…"
            organizeStreaming = ""
            val result = modelManager.analyze(
                prompt = PromptBuilder.systemPrompt + "\n\n" + userPrompt,
                imagePath = imagePath,
                maxTokens = 900,
                onToken = { text ->
                    organizePhase = "正在输出…"
                    organizeStreaming = text
                },
            )
            when (result) {
                is com.myworld.planet.ai.EngineResult.Success ->
                    when (val parsed = DraftParser.parse(result.text, rawText)) {
                        is DraftParseResult.Success -> Result.success(ensureChineseDraft(parsed.draft))
                        is DraftParseResult.Failure -> {
                            android.util.Log.w("MyWorldAI", "record parse failed: ${parsed.reason}")
                            Result.failure(IllegalStateException("模型结果解析失败：${parsed.reason}"))
                        }
                    }
                is com.myworld.planet.ai.EngineResult.Cancelled ->
                    Result.failure(IllegalStateException("已停止生成"))
                is com.myworld.planet.ai.EngineResult.Failure ->
                    Result.failure(IllegalStateException(result.reason))
            }
        }

    /** 请求停止记录页正在进行的 AI 整理。 */
    fun cancelOrganize() {
        modelManager.cancelGeneration()
    }

    /** 请求停止人脉 AI 的生成；已经生成的内容会保留。 */
    fun cancelAi() {
        modelManager.cancelGeneration()
    }

    suspend fun updateEvent(
        eventId: String,
        title: String,
        summary: String,
        eventType: EventType,
        eventTime: Long?,
        timeText: String,
        placeName: String,
        latitude: Double?,
        longitude: Double?,
        coordinateSource: String,
        accuracy: String,
        placeConfirmed: Boolean,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val error = repository.updateEvent(
            eventId, title, summary, eventType, eventTime, timeText,
            placeName, latitude, longitude, coordinateSource, accuracy, placeConfirmed,
        )
        withContext(Dispatchers.Main) { refreshAll() }
        if (error == null) Result.success(Unit) else Result.failure(IllegalStateException(error))
    }

    suspend fun deleteEvent(eventId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val files = repository.deleteEvent(eventId)
            files.forEach { path -> imageStore.delete(path) }
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    suspend fun detail(eventId: String): DetailBundle? = withContext(Dispatchers.IO) {
        repository.detail(eventId)
    }

    fun addIntent(intent: Intent) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.addIntent(intent) }
            refreshAll()
            _messages.trySend("待办已创建。")
        }
    }

    fun updateIntent(intent: Intent) {
        viewModelScope.launch {
            val error = withContext(Dispatchers.IO) { repository.updateIntent(intent) }
            refreshAll()
            _messages.trySend(error ?: "待办已更新。")
        }
    }

    fun updateIntentStatus(intent: Intent, status: IntentStatus) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.updateIntentStatus(intent.id, status) }
            refreshAll()
        }
    }

    fun deleteIntent(intent: Intent) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.deleteIntent(intent.id) }
            refreshAll()
            _messages.trySend("待办已删除。")
        }
    }

    fun toggleReminder(intent: Intent, enabled: Boolean) {
        val reminderAt = if (enabled) intent.dueAt ?: (System.currentTimeMillis() + 24 * 60 * 60 * 1000) else null
        updateIntent(intent.copy(reminderAt = reminderAt))
        if (enabled) {
            ReminderScheduler.schedule(getApplication(), intent.id, reminderAt ?: 0L, intent.title)
            _messages.trySend("已设置本地提醒（仅在用户主动开启后生效）。")
        } else {
            ReminderScheduler.cancel(getApplication(), intent.id)
            _messages.trySend("已关闭提醒。")
        }
    }

    fun addItem(item: Item) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.addItem(item) }
            refreshAll()
            _messages.trySend("物品档案已创建。")
        }
    }

    fun updateItem(item: Item) {
        viewModelScope.launch {
            val error = withContext(Dispatchers.IO) { repository.updateItem(item) }
            refreshAll()
            _messages.trySend(error ?: "物品档案已更新。")
        }
    }

    fun deleteItem(item: Item) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.deleteItem(item.id) }
            refreshAll()
            _messages.trySend("物品档案已删除。")
        }
    }

    fun deleteExpense(expense: Expense) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.deleteExpense(expense.id) }
            refreshAll()
            _messages.trySend("消费记录已删除。")
        }
    }

    fun updateExpense(expense: Expense) {
        viewModelScope.launch {
            val error = withContext(Dispatchers.IO) { repository.updateExpense(expense) }
            refreshAll()
            _messages.trySend(error ?: "消费记录已更新。")
        }
    }

    fun requestGlobeFocus(placeName: String, latitude: Double?, longitude: Double?) {
        pendingGlobeFocus = GlobeFocus(placeName, latitude, longitude)
    }

    fun consumeGlobeFocus(): GlobeFocus? {
        val current = pendingGlobeFocus
        pendingGlobeFocus = null
        return current
    }

    suspend fun personMemoryCount(personId: String): Int = withContext(Dispatchers.IO) {
        peopleRepository.memories(personId).size
    }

    suspend fun sampleImageCases(): List<SampleImages.Case> = withContext(Dispatchers.IO) {
        SampleImages.cases(getApplication())
    }

    /** 生成星球标记：同一坐标聚合，未确认坐标的记录不会进入地球。 */
    fun globeMarkers(
        timeRange: TimeRange,
        category: PlanetCategory,
    ): List<GlobeMarker> {
        val from = when (timeRange) {
            TimeRange.THIS_MONTH -> TimeBounds.startOfMonth()
            TimeRange.THIS_YEAR -> TimeBounds.startOfYear()
            TimeRange.ALL -> null
        }
        val filtered = timeline.filter { entry ->
            val place = entry.place ?: return@filter false
            if (!place.confirmed || place.latitude == null || place.longitude == null) return@filter false
            val time = entry.event.eventTime ?: entry.event.createdAt
            if (from != null && time < from) return@filter false
            when (category) {
                PlanetCategory.ALL, PlanetCategory.MEMORY -> true
                PlanetCategory.TRAVEL -> entry.event.eventType == EventType.TRAVEL
                PlanetCategory.SPEND -> entry.hasExpense
                PlanetCategory.INTENT -> entry.hasIntent
            }
        }
        return filtered.groupBy { entry ->
            val lat = (entry.place!!.latitude!! * 100).toInt() / 100.0
            val lon = (entry.place.longitude!! * 100).toInt() / 100.0
            lat to lon
        }.map { (coordinate, entries) ->
            val first = entries.first()
            GlobeMarker(
                eventId = first.event.id,
                latitude = coordinate.first,
                longitude = coordinate.second,
                category = first.event.eventType.key,
                label = first.place?.name ?: "",
                count = entries.size,
                isSample = entries.any { it.event.isSample },
            )
        }
    }

    // ---------------------------------------------------------------------
    // 人脉
    // ---------------------------------------------------------------------

    suspend fun personDetail(personId: String): PersonDetail? = withContext(Dispatchers.IO) {
        peopleRepository.personDetail(personId)
    }

    suspend fun allMemories(): List<PersonMemory> = withContext(Dispatchers.IO) {
        peopleRepository.allMemories(showSample)
    }

    suspend fun savePerson(person: Person): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val id = peopleRepository.savePerson(person)
            peopleRepository.person(id)?.let(::schedulePersonReminder)
            withContext(Dispatchers.Main) { refreshAll() }
            id
        }
    }

    suspend fun deletePerson(personId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val avatar = peopleRepository.deletePerson(personId)
            avatar?.let { imageStore.delete(it) }
            ReminderScheduler.cancel(getApplication(), "person-$personId")
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    suspend fun addInteraction(
        personId: String,
        kind: InteractionKind,
        occurredAt: Long,
        note: String,
        eventId: String? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            peopleRepository.addInteraction(personId, kind, occurredAt, note, eventId)
            peopleRepository.person(personId)?.let(::schedulePersonReminder)
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    suspend fun deleteInteraction(interactionId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val personId = peopleRepository.deleteInteraction(interactionId)
            personId?.let { id ->
                peopleRepository.person(id)?.let(::schedulePersonReminder)
            }
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    suspend fun updateInteraction(
        interactionId: String,
        kind: InteractionKind,
        occurredAt: Long,
        note: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val personId = peopleRepository.updateInteraction(interactionId, kind, occurredAt, note)
            personId?.let { id ->
                peopleRepository.person(id)?.let(::schedulePersonReminder)
            }
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    suspend fun addAnniversary(anniversary: Anniversary): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            peopleRepository.addAnniversary(anniversary)
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    suspend fun deleteAnniversary(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            peopleRepository.deleteAnniversary(id)
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    suspend fun addGift(
        personId: String,
        direction: GiftDirection,
        amountFen: Long,
        occasion: String,
        occurredAt: Long,
        note: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            peopleRepository.addGift(
                GiftRecord(
                    id = "",
                    personId = personId,
                    direction = direction,
                    amountFen = amountFen,
                    occasion = occasion,
                    occurredAt = occurredAt,
                    note = note,
                ),
            )
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    suspend fun deleteGift(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            peopleRepository.deleteGift(id)
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    suspend fun linkEvent(personId: String, eventId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            peopleRepository.linkEvent(personId, eventId)
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    suspend fun unlinkEvent(personId: String, eventId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            peopleRepository.unlinkEvent(personId, eventId)
            withContext(Dispatchers.Main) { refreshAll() }
        }
    }

    private fun schedulePersonReminder(person: Person) {
        val triggerAt = person.nextContactAt
        if (person.cadenceDays > 0 && triggerAt != null) {
            ReminderScheduler.schedule(
                getApplication(), "person-${person.id}", triggerAt,
                "该联系${person.name}了（节奏 ${person.cadenceDays} 天）",
            )
        } else {
            ReminderScheduler.cancel(getApplication(), "person-${person.id}")
        }
    }

    /** AI 写联系消息：使用端侧 MiniCPM-V，生成内容由用户确认后才会发送。 */
    suspend fun aiWriteMessage(
        personId: String,
        scenario: ContactScenario,
        extra: String,
    ): Result<String> {
        val detail = personDetail(personId)
            ?: return Result.failure(IllegalStateException("人脉不存在"))
        if (detail.person.aiOptOut) {
            return Result.failure(IllegalStateException("已为 TA 关闭 AI 使用，可手动编辑消息。"))
        }
        val prompt = PeoplePrompts.messagePrompt(detail, scenario, extra)
        aiStreaming = ""
        var text = aiTextResult(
            modelManager.generateText(PeoplePrompts.systemPrompt, prompt, 220, onToken = { aiStreaming = it }),
            "模型没有生成可用内容",
        ).getOrElse { return Result.failure(it) }
        if (scenario != ContactScenario.BIRTHDAY &&
            scenario != ContactScenario.CUSTOM &&
            !text.contains(detail.person.name)
        ) {
            text = "${detail.person.name}，$text"
        }
        return Result.success(text)
    }

    /** AI 整理聊天记录：只提取要点，不自动写入，用户可确认后保存为联系记录。 */
    suspend fun aiSummarizeChat(personId: String, chatText: String): Result<String> {
        if (chatText.isBlank()) return Result.failure(IllegalStateException("请先粘贴聊天记录"))
        val person = people.firstOrNull { it.id == personId }
            ?: return Result.failure(IllegalStateException("人脉不存在"))
        if (person.aiOptOut) {
            return Result.failure(IllegalStateException("已为 TA 关闭 AI 使用。"))
        }
        val prompt = PeoplePrompts.summarizePrompt(person, chatText)
        aiStreaming = ""
        return aiTextResult(
            modelManager.generateText(PeoplePrompts.systemPrompt, prompt, 300, onToken = { aiStreaming = it }),
            "模型没有提取到内容",
        )
    }

    /** AI 下一步建议：结合联系节奏、生日与最近记录，给一个轻量动作。 */
    suspend fun aiNextStep(personId: String): Result<String> {
        val detail = personDetail(personId)
            ?: return Result.failure(IllegalStateException("人脉不存在"))
        if (detail.person.aiOptOut) {
            return Result.failure(IllegalStateException("已为 TA 关闭 AI 使用。"))
        }
        val prompt = PeoplePrompts.nextStepPrompt(detail)
        aiStreaming = ""
        return aiTextResult(
            modelManager.generateText(PeoplePrompts.systemPrompt, prompt, 160, onToken = { aiStreaming = it }),
            "模型没有给出建议",
        )
    }

    /** 把引擎结果转成人脉 AI 使用的文本结果；用户中途停止时保留已经生成的内容。 */
    private fun aiTextResult(
        result: com.myworld.planet.ai.EngineResult,
        emptyReason: String,
    ): Result<String> {
        val text = when (result) {
            is com.myworld.planet.ai.EngineResult.Success -> cleanAiText(result.text)
            is com.myworld.planet.ai.EngineResult.Cancelled -> cleanAiText(result.partialText)
            is com.myworld.planet.ai.EngineResult.Failure ->
                return Result.failure(IllegalStateException(result.reason))
        }
        return if (text.isBlank()) {
            Result.failure(IllegalStateException(emptyReason))
        } else {
            Result.success(text)
        }
    }

    private fun cleanAiText(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```").removeSuffix("```").trim()
        }
        text = text.removePrefix("消息：").removePrefix("建议：").trim()
        return text.trim('"', '“', '”', '「', '」').trim()
    }

    /** 备份导出：ZIP（data.json + 可选图片），不加密；失败会抛错由调用方提示。 */    suspend fun exportBackup(uri: Uri, includeImages: Boolean): Result<BackupCodec.ExportSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val output = getApplication<Application>().contentResolver.openOutputStream(uri)
                    ?: error("无法写入所选文件")
                output.use { stream ->
                    BackupCodec.write(
                        context = getApplication(),
                        db = MyWorldDb.get(getApplication()).writableDatabase,
                        output = stream,
                        includeImages = includeImages,
                    )
                }
            }
        }

    /** 备份导入：只新增不覆盖，按记录 ID 去重；失败自动回滚。 */
    suspend fun importBackup(uri: Uri): Result<BackupCodec.ImportSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val input = getApplication<Application>().contentResolver.openInputStream(uri)
                    ?: error("无法读取所选备份文件")
                val summary = input.use { stream ->
                    BackupCodec.read(
                        context = getApplication(),
                        db = MyWorldDb.get(getApplication()).writableDatabase,
                        input = stream,
                    )
                }
                withContext(Dispatchers.Main) { refreshAll() }
                summary
            }
        }

    /** 读取本地对话历史。 */
    fun refreshChat() {
        viewModelScope.launch {
            chatMessages = withContext(Dispatchers.IO) { repository.chatMessages() }
        }
    }

    /** 端侧对话：普通聊天需要模型已加载；“记一下”这类记录请求即使没有模型也能先用本地规则出卡片。 */
    fun sendChat(text: String, imagePath: String? = null, thumbPath: String? = null) {
        val message = text.trim()
        if ((message.isEmpty() && imagePath == null) || chatBusy) return
        val modelLoaded = modelManager.state.value.loadStatus == com.myworld.planet.ai.ModelLoadStatus.LOADED
        val recordMode = imagePath != null || ChatRecordCue.looksLikeRecord(message)
        if (!modelLoaded && imagePath != null) {
            _messages.trySend("图片识别需要端侧模型，请先点「加载模型」再发送。")
            return
        }
        if (!modelLoaded && !recordMode) {
            _messages.trySend("本机模型尚未加载，请先点「加载模型」再发送。")
            return
        }
        chatBusy = true
        chatError = null
        lastChatPrompt = message
        lastChatImagePath = imagePath
        lastChatThumbPath = thumbPath
        lastChatRecordMode = recordMode
        viewModelScope.launch {
            try {
                chatImageResults = if (imagePath == null) searchImages(message) else emptyList()
                val now = System.currentTimeMillis()
                withContext(Dispatchers.IO) {
                    repository.addChatMessage(
                        ChatMessage(
                            id = java.util.UUID.randomUUID().toString(),
                            role = "user",
                            text = message,
                            imagePath = imagePath,
                            createdAt = now,
                        ),
                    )
                }
                chatMessages = withContext(Dispatchers.IO) { repository.chatMessages() }
                if (recordMode) {
                    generateChatRecord(message, imagePath, thumbPath, modelLoaded)
                } else {
                    generateChatReply(message, imagePath)
                }
            } finally {
                chatBusy = false
                chatPhase = ""
            }
        }
    }

    /** 生成失败后重试：复用同一条用户消息，不重复入库。 */
    fun retryChat() {
        val message = lastChatPrompt ?: return
        if (chatBusy) return
        val imagePath = lastChatImagePath
        val modelLoaded = modelManager.state.value.loadStatus == com.myworld.planet.ai.ModelLoadStatus.LOADED
        if (!modelLoaded && imagePath != null) {
            _messages.trySend("图片识别需要端侧模型，请先加载模型。")
            return
        }
        if (!modelLoaded && !lastChatRecordMode) {
            _messages.trySend("本机模型尚未加载，请先加载模型。")
            return
        }
        chatBusy = true
        chatError = null
        viewModelScope.launch {
            try {
                chatImageResults = if (imagePath == null) searchImages(message) else emptyList()
                if (lastChatRecordMode) {
                    generateChatRecord(message, imagePath, lastChatThumbPath, modelLoaded)
                } else {
                    generateChatReply(message, imagePath)
                }
            } finally {
                chatBusy = false
                chatPhase = ""
            }
        }
    }

    /** 模型未加载时也允许先在本地检索图片，结果会显示在对话页。 */
    fun searchChatImages(query: String) {
        viewModelScope.launch {
            chatImageResults = searchImages(query)
        }
    }

    private suspend fun searchImages(query: String): List<ImageSearchHit> =
        withContext(Dispatchers.IO) {
            val tokens = imageTokens(query)
            if (tokens.isEmpty()) return@withContext emptyList()
            repository.imageRecords().mapNotNull { record ->
                val haystack = listOf(
                    record.title,
                    record.summary,
                    record.ocrText,
                    record.rawText,
                ).joinToString(" ").lowercase()
                val score = tokens.count { haystack.contains(it) }
                if (score > 0) record.copy(score = score) else null
            }.sortedWith(
                compareByDescending<ImageSearchHit> { it.score }
                    .thenByDescending { it.eventTime ?: 0L },
            ).take(5)
        }

    private fun imageTokens(query: String): List<String> {
        val lower = query.lowercase()
        val latin = Regex("[a-z0-9]{2,}").findAll(lower).map { it.value }.toList()
        val cjk = Regex("[\\u4e00-\\u9fa5]{2,}").findAll(query).flatMap { match ->
            val text = match.value
            if (text.length == 2) {
                listOf(text)
            } else {
                (0..text.length - 2).map { text.substring(it, it + 2) }
            }
        }.toList()
        val stop = setOf(
            "照片", "图片", "截图", "找一", "一下", "看看", "之前", "那次",
            "什么", "内容", "文字", "里面", "里边", "有没", "没有", "一张",
            "这张", "那张", "我的",
        )
        return (latin + cjk).filter { it !in stop }.distinct().take(8)
    }

    private suspend fun generateChatReply(message: String, imagePath: String? = null) {
        val history = chatMessages.takeLast(8).joinToString("\n") { item ->
            if (item.role == "user") "用户：${item.text}" else "助手：${item.text}"
        }
        val peopleContext = buildString {
            val date = java.text.SimpleDateFormat("M月d日", java.util.Locale.CHINA)
                .format(java.util.Date())
            appendLine("今天日期：$date。")
            if (people.isNotEmpty()) {
                appendLine("用户共有 ${people.size} 位人脉。")
            }
            if (contactSuggestions.isNotEmpty()) {
                appendLine("今天建议联系：")
                contactSuggestions.take(8).forEach { item ->
                    val reasons = item.reasons.joinToString("；") { it.label }
                    appendLine("- ${item.person.name}（${item.person.relationText}）：$reasons")
                }
            } else {
                appendLine("今天没有待联系提醒。")
            }
        }
        val imageContext = buildString {
            if (chatImageResults.isNotEmpty()) {
                appendLine("用户本地图片检索结果：")
                chatImageResults.take(3).forEach { hit ->
                    append("- ${hit.title}：${hit.summary.take(60)}")
                    if (hit.ocrText.isNotBlank()) {
                        append("；图片文字：${hit.ocrText.take(60)}")
                    }
                    appendLine()
                }
            }
        }
        val prompt = buildString {
            appendLine("以下是用户本地的真实数据，回答时优先使用：")
            appendLine(peopleContext)
            if (imageContext.isNotBlank()) {
                appendLine(imageContext)
            }
            if (history.isNotBlank()) {
                appendLine("以下是最近的对话：")
                appendLine(history)
                appendLine()
            }
            appendLine("用户：${message.ifBlank { if (imagePath != null) "请描述这张图片里的内容，并读出能看清的文字。" else "" }}")
            if (imagePath != null) {
                appendLine("用户同时发送了一张图片。请先用简体中文说明图片里看到的内容和能看清的文字，再回答用户的问题。")
            }
            appendLine("请直接回复最后一条用户消息，简洁自然，用简体中文，不要输出分析过程或 <think> 标签。")
        }
        chatStreaming = ""
        val result = if (imagePath == null) {
            modelManager.generateText(
                CHAT_SYSTEM_PROMPT,
                prompt,
                400,
                onToken = { chatStreaming = replyVisibleText(it) },
            )
        } else {
            modelManager.analyze(
                prompt = "$CHAT_SYSTEM_PROMPT\n\n$prompt",
                imagePath = imagePath,
                maxTokens = 480,
                temperature = 0.7f,
                onToken = { chatStreaming = replyVisibleText(it) },
            )
        }
        when (result) {
            is com.myworld.planet.ai.EngineResult.Success -> {
                val reply = ensureChineseText(replyVisibleText(result.text).trim())
                if (reply.isNotEmpty()) {
                    saveChatReply(reply)
                } else {
                    chatError = "模型没有返回内容，请重试或换个说法。"
                }
            }
            is com.myworld.planet.ai.EngineResult.Cancelled -> {
                // 用户主动停止：已经生成的内容照常保留为回复
                val partial = replyVisibleText(result.partialText).trim()
                if (partial.isNotEmpty()) {
                    saveChatReply(partial)
                } else {
                    chatError = "已停止生成。"
                }
            }
            is com.myworld.planet.ai.EngineResult.Failure -> {
                chatError = result.reason
            }
        }
        chatStreaming = ""
        chatMessages = withContext(Dispatchers.IO) { repository.chatMessages() }
    }

    private suspend fun saveChatReply(text: String, draftJson: String? = null) {
        withContext(Dispatchers.IO) {
            repository.addChatMessage(
                ChatMessage(
                    id = java.util.UUID.randomUUID().toString(),
                    role = "assistant",
                    text = text,
                    createdAt = System.currentTimeMillis(),
                    draftJson = draftJson,
                ),
            )
        }
    }

    /**
     * 对话里的记录请求：优先让端侧模型整理，失败或未加载时退回本地规则（非 AI），
     * 结果以卡片形式回到对话里，用户确认后才会写入正式数据。
     */
    private suspend fun generateChatRecord(
        message: String,
        imagePath: String?,
        thumbPath: String?,
        modelLoaded: Boolean,
    ) {
        chatStreaming = ""
        var draft: ChatDraft? = null
        var fallbackReason: String? = null
        if (modelLoaded) {
            chatPhase = if (imagePath != null) "正在用端侧模型看图整理…" else "正在用端侧模型整理记录…"
            val userPrompt = PromptBuilder.buildUserPrompt(
                message.ifBlank { "请阅读图片，提取可见文字和可以保存的信息。" },
                java.time.OffsetDateTime.now().toString(),
                java.util.TimeZone.getDefault().id,
            )
            val result = modelManager.analyze(
                prompt = PromptBuilder.systemPrompt + "\n\n" + userPrompt,
                imagePath = imagePath,
                maxTokens = 900,
                // 这里是结构化 JSON，不适合直接铺在气泡里；只显示阶段与计时。
                onToken = null,
            )
            when (result) {
                is com.myworld.planet.ai.EngineResult.Success ->
                    when (val parsed = DraftParser.parse(result.text, message)) {
                        is DraftParseResult.Success ->
                            draft = ChatDraftBuilder.fromModel(
                                ensureChineseDraft(parsed.draft),
                                message,
                                imagePath,
                                thumbPath,
                            )
                        is DraftParseResult.Failure -> {
                            android.util.Log.w("MyWorldAI", "chat record parse failed: ${parsed.reason}")
                            fallbackReason = parsed.reason
                        }
                    }
                is com.myworld.planet.ai.EngineResult.Cancelled -> {
                    chatStreaming = ""
                    chatError = "已停止生成。"
                    chatMessages = withContext(Dispatchers.IO) { repository.chatMessages() }
                    return
                }
                is com.myworld.planet.ai.EngineResult.Failure -> fallbackReason = result.reason
            }
        } else {
            fallbackReason = "端侧模型尚未加载"
        }
        chatStreaming = ""
        if (draft == null && imagePath != null && message.isBlank()) {
            chatError = "端侧模型没有返回可保存的内容：${fallbackReason ?: "未知原因"}"
            chatMessages = withContext(Dispatchers.IO) { repository.chatMessages() }
            return
        }
        val card = draft ?: ChatDraftBuilder.fromText(message, imagePath, thumbPath)
        saveChatReply(buildChatRecordReply(card, fallbackReason), ChatDraftBuilder.encode(card))
        chatMessages = withContext(Dispatchers.IO) { repository.chatMessages() }
    }

    /** 卡片气泡上方的说明文字：如实标注是端侧模型还是本地规则整理。 */
    private fun buildChatRecordReply(card: ChatDraft, fallbackReason: String?): String {
        val prefix = when {
            card.isAi && card.imagePath != null -> "我已用端侧模型看懂图片并整理出一张记录卡片，请核对后保存。"
            card.isAi -> "我已用端侧模型整理出一张记录卡片，请核对后保存。"
            fallbackReason.isNullOrBlank() -> "我先用本地规则整理了一张记录卡片（非 AI），请逐项核对。"
            else -> "端侧模型暂不可用（$fallbackReason），我先用本地规则整理了一张记录卡片（非 AI），请逐项核对。"
        }
        val details = buildList {
            if (card.eventDate != null) {
                add("时间 " + formatChatTime(card.eventDate, card.timeText, card.hasClock))
            } else if (card.timeText.isNotBlank()) {
                add("时间 ${card.timeText}")
            }
            card.amountFen?.let { add("消费 " + com.myworld.planet.data.Money.formatFen(it)) }
            if (card.itemName.isNotBlank()) add("物品 ${card.itemName}")
            if (card.intentTitle.isNotBlank()) add("待办 ${card.intentTitle}")
            if (card.locationText.isNotBlank()) add("地点 ${card.locationText}")
        }
        return if (details.isEmpty()) prefix else prefix + "\n" + details.joinToString(" · ")
    }

    private fun formatChatTime(epoch: Long, timeText: String, hasClock: Boolean): String {
        val pattern = if (hasClock) "M月d日 HH:mm" else "M月d日"
        val formatted = java.time.Instant.ofEpochMilli(epoch)
            .atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern(pattern))
        return if (timeText.isBlank()) formatted else "$formatted（$timeText）"
    }

    /** 确认保存对话里的记录卡片：写入正式数据并把卡片标记为已保存。 */
    fun saveChatDraft(messageId: String) {
        val message = chatMessages.firstOrNull { it.id == messageId } ?: return
        val draft = ChatDraftBuilder.decode(message.draftJson) ?: return
        if (message.savedEventId != null) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val (eventId, _) = repository.save(draft.toSaveRequest())
                    repository.markChatDraftSaved(messageId, eventId)
                    eventId
                }
            }
            result.onSuccess {
                refreshAll()
                refreshChat()
                _messages.trySend("已保存，可在「记忆」中查看。")
            }.onFailure { error ->
                _messages.trySend("保存失败：${error.message ?: "未知错误"}")
            }
        }
    }

    /** 不保存这张卡片：只从对话里移除草稿，不影响其他数据。 */
    fun dismissChatDraft(messageId: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.updateChatDraft(messageId, null) }
            refreshChat()
        }
    }

    private fun hasCjk(text: String): Boolean = text.any { it.code in 0x4E00..0x9FA5 }

    /** 模型偶尔会用英文回答；没有中文字符时让同一个端侧模型改写成中文。 */
    private suspend fun ensureChineseText(text: String): String {
        if (text.isBlank() || hasCjk(text)) return text
        val result = modelManager.generateText(
            "你是中文改写助手，只输出简体中文。",
            "把下面这段话改写成简体中文，保持原意，不要新增信息，只输出改写结果：\n$text",
            400,
        )
        val rewritten = (result as? com.myworld.planet.ai.EngineResult.Success)?.text?.trim()
        return if (rewritten.isNullOrBlank()) text else rewritten
    }

    /** 整理草稿里的标题、摘要、物品、待办如果不是中文，统一改写成中文。 */
    private suspend fun ensureChineseDraft(draft: ExtractedDraft): ExtractedDraft {
        val titleNeeds = draft.title.isNotBlank() && !hasCjk(draft.title)
        val summaryNeeds = draft.summary.isNotBlank() && !hasCjk(draft.summary)
        val itemNeeds = draft.itemName.isNotBlank() && !hasCjk(draft.itemName)
        val intentNeeds = draft.intentTitle.isNotBlank() && !hasCjk(draft.intentTitle)
        if (!titleNeeds && !summaryNeeds && !itemNeeds && !intentNeeds) return draft
        val request = buildString {
            appendLine("把下面内容改写成简体中文，保持原意，不要新增信息。")
            if (titleNeeds) appendLine("标题：${draft.title}")
            if (summaryNeeds) appendLine("摘要：${draft.summary}")
            if (itemNeeds) appendLine("物品：${draft.itemName}")
            if (intentNeeds) appendLine("待办：${draft.intentTitle}")
            appendLine("按“标题：…”“摘要：…”“物品：…”“待办：…”逐行输出，没有的不要写。")
        }
        val result = modelManager.generateText("你是中文改写助手，只输出简体中文。", request, 260)
        val text = (result as? com.myworld.planet.ai.EngineResult.Success)?.text ?: return draft
        fun pick(label: String): String? =
            Regex(label + "[:：]\\s*(.+)").find(text)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
        return draft.copy(
            title = if (titleNeeds) pick("标题") ?: draft.title else draft.title,
            summary = if (summaryNeeds) pick("摘要") ?: draft.summary else draft.summary,
            itemName = if (itemNeeds) pick("物品") ?: draft.itemName else draft.itemName,
            intentTitle = if (intentNeeds) pick("待办") ?: draft.intentTitle else draft.intentTitle,
        )
    }

    /** 对话回复的可见文本：模型若先输出思考过程，只展示 </think> 之后的内容。 */
    private fun replyVisibleText(raw: String): String {
        val end = raw.indexOf("</think>")
        return when {
            end >= 0 -> raw.substring(end + "</think>".length)
            raw.trimStart().startsWith("<think>") -> ""
            else -> raw
        }
    }

    /** 请求停止正在生成的对话回复。 */
    fun cancelChat() {
        modelManager.cancelGeneration()
    }

    fun clearChat() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repository.clearChat() }
            chatMessages = emptyList()
            chatError = null
            chatImageResults = emptyList()
            lastChatPrompt = null
            lastChatRecordMode = false
            lastChatImagePath = null
            lastChatThumbPath = null
            _messages.trySend("对话记录已清空。")
        }
    }

    override fun onCleared() {
        modelManager.unload()
        super.onCleared()
    }

    companion object {
        private const val PEOPLE_SEED_VERSION = 3
        private const val CHAT_SYSTEM_PROMPT =
            "你是 MyWorld 的小万，一名运行在用户手机上的端侧生活助手。" +
                "回答简洁、自然、真实；不编造看不到的信息；涉及金额、日期或地点时以用户输入为准。" +
                "无论用户用什么语言提问，始终用简体中文回答。" +
                "如果用户只是闲聊，就正常聊天；不要提及自己是模型或 AI；" +
                "只输出最终回复，不要输出 <think> 标签或任何思考过程。"
    }
}

/** 星球定位请求：记录保存后跳到星球并打开对应地点。 */
data class GlobeFocus(
    val placeName: String,
    val latitude: Double?,
    val longitude: Double?,
)

/** 星球页分类筛选。 */
enum class PlanetCategory(val label: String) {
    ALL("全部"),
    TRAVEL("旅行"),
    SPEND("消费"),
    MEMORY("记忆"),
    INTENT("意图"),
}
