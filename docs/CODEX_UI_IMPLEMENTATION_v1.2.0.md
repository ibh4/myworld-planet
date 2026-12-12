# MyWorld 万物星球 v1.2.0 APK 实现与交互说明书

> 用途：供 Codex / 其他 AI 编码代理快速理解当前 APK 的产品边界、技术架构、界面设计、页面结构、操控逻辑与已知问题，并在不破坏本地优先原则的前提下继续优化 UI 与交互。
>
> 基线版本：`1.2.0`（versionCode 3），包名 `com.myworld.planet`，APK 归档：
> `/Users/pwngwc/Apkcode/apk_outputs/MyWorld-万物星球-v1.2.0-debug-20261202.apk`
>
> 源码根目录：`/Users/pwngwc/Apkcode/MyWorld`
>
> 本文所有结论以当前源码与模拟器实测为准；不要依据旧版本文档或旧截图推断。

---

## 0. 先读这里：修改前必须遵守的 8 条规则

1. **本地优先**：应用不申请 `INTERNET` 权限，不上传任何记录、图片或人脉；新增功能不得引入网络请求、CDN、云同步。
2. **不伪造 AI**：端侧模型未加载/推理失败时，界面必须如实提示，不能展示假结果；AI 输出必须标注“AI 生成，请核对”。
3. **示例数据隔离**：所有示例记录、人物、消费、物品、待办都必须写 `is_sample = 1`，并带“示例”标签；真实数据不能示例，示例统计不能混入真实统计。
4. **示例升级有版本闸门**：示例人脉升级由 `SharedPreferences.people_seed_version = 3` 控制；删除示例联系人后，重启不得自动补回。
5. **用户确认后写入**：记录与 AI 结果必须先进入可编辑草稿，用户点“确认保存”后才落库；模型结果不得直接入库。
6. **AI 使用可被个人关闭**：`Person.aiOptOut = true` 时，写消息、整理聊天、下一步建议都必须拒绝使用该人物资料。
7. **不破坏既有基线**：当前保留 17 条示例记忆/地点/照片、20 位示例联系人、7 个底部入口、对话历史持久化、47+ 项既有回归能力。
8. **只做增量优化**：不要重做信息架构或替换整套技术栈；优先在现有 Compose + ViewModel + SQLite 结构内改进。

---

## 1. 产品定位与能力总览

### 1.1 产品定位

MyWorld 是一个“个人生活宇宙”：

- 用文字/图片记录生活，整理成**记忆、消费、物品、待办**；
- 把有可靠坐标的记忆放到**本地 3D 地球**上；
- 用**人脉**管理关系：今天该联系谁、关系图谱、纪念日、礼金、共同记忆；
- 用**端侧 MiniCPM-V** 做对话、写消息、整理聊天、下一步建议；
- 全部数据在本机 SQLite 与私有目录，模型也在本机推理。

### 1.2 版本能力清单（v1.2.0）

| 模块 | 能力 |
| --- | --- |
| 星球 | 3D 地球、拖动旋转/双指缩放、标记聚合、分类筛选、时间筛选、地点聚合、未定位入口、最近记忆 |
| 记录 | 文字/图片导入、EXIF 读取、手动填写、结构化草稿确认、消费/物品/待办联动创建 |
| 记忆 | 全局搜索、示例开关、时间线/事件/物品档案/消费四个子页、日期/类型/地点筛选 |
| 意图 | 待办新建/编辑/删除、状态流转、截止日期、提醒开关与通知权限 |
| 人脉 | 今天联系谁、名录（21 位）、关系图谱（20 节点）、纪念日、人情往来、人物详情/编辑、联系TA、联系记录、共同记忆 |
| 对话 | 端侧 MiniCPM-V 多轮对话、快捷问题、模型加载状态、消息本地持久化、思维链过滤 |
| 我的 | 模型管理入口、示例世界、备份导出/导入、隐私说明、功能清单、许可说明 |
| 模型 | 主模型/视觉投影导入、GGUF 校验、SHA-256、进度/取消、加载/卸载、文字/图片测试 |
| 数据 | SQLite v3、10+ 张表、示例隔离、ZIP 备份（不加密）、本地提醒 |

### 1.3 已实测结果（Android 15 arm64 模拟器）

- APK 安装启动正常，底部 7 个入口显示正常。
- 人脉名录 21 位（20 位示例 + 1 位真实），关系标签显示“大学室友 / 烘焙搭子 / 铁哥们”等。
- MiniCPM-V 主模型 + 视觉投影加载成功：`model loaded ctx=2048 threads=4 vision=yes`。
- 对话页发送“帮我看看今天该联系谁”，返回真实本地数据（周宁今天生日、小满两天后生日、林夏五天后生日等），且无 `<think>` 标签。
- 重启应用后对话历史仍保留；`people_seed_version=3` 生效。
- 无 `FATAL EXCEPTION`。

> 说明：无头模拟器中 WebView 使用独立渲染层，`adb screencap` 捕获不到地球图层，截图中地球区域为空白；真机需复核显示。

---

## 2. 技术架构

### 2.1 技术栈

| 层 | 技术 |
| --- | --- |
| UI | Kotlin + Jetpack Compose + Material 3，单 Activity |
| 状态 | `AndroidViewModel` + `mutableStateOf` + `StateFlow` + `collectAsStateWithLifecycle` |
| 数据 | `SQLiteOpenHelper`（`myworld.db`，v3），手写 SQL |
| 图片 | `ImageStore`：复制到私有目录、EXIF、缩放、缩略图 |
| 端侧 AI | JNI + llama.cpp + mtmd，`libmyworld_llama.so`，arm64-v8a |
| 3D 地球 | Android WebView + 本地 Three.js + 本地纹理 |
| 构建 | Gradle 9.5.0 / AGP 9.3.0 / Kotlin 2.3.21 / Compose BOM 2026.04.01 / NDK 29.0.14206865 |
| 兼容 | `minSdk 26` / `targetSdk 36` / `compileSdk 36`，仅 `arm64-v8a` |

### 2.2 运行时链路

```text
MainActivity (edge-to-edge)
  └─ MyWorldTheme
      └─ MyWorldRoot (Scaffold + 7 tabs + overlay)
          ├─ PlanetScreen ──► GlobeView (WebView) ──► assets/globe/index.html + globe.js + Three.js
          ├─ PeopleScreen ──► PersonDetail / PersonEditor / ContactComposer
          ├─ ChatScreen   ──► AppViewModel.sendChat ──► ModelManager.generateText ──► LlamaCppEngine ──► JNI
          ├─ MemoryScreen ──► DetailScreen / ExpenseScreen
          ├─ RecordScreen ──► AppViewModel.saveRecord ──► WorldRepository.save (事务)
          ├─ IntentScreen ──► ReminderScheduler
          └─ ProfileScreen ──► ModelScreen / BackupCodec

AppViewModel
  ├─ WorldRepository  ──► SQLite (events/places/expenses/items/intents/chat_messages...)
  ├─ PeopleRepository ──► SQLite (people/interactions/anniversaries/gifts/event_people)
  ├─ ImageStore       ──► filesDir/images
  └─ ModelManager     ──► filesDir/models + LlamaCppEngine
```

### 2.3 线程与生命周期

- 所有数据库、文件、推理调用都在 `Dispatchers.IO`；UI 状态回到主线程赋值。
- `AppViewModel` 在 `onCleared()` 时调用 `modelManager.unload()`。
- 模型**不会**在应用启动时自动加载，必须由用户手动点“加载模型”；进程重启后需重新加载。
- 对话生成期间 `chatBusy = true`，禁止重复发送；页面切换不会取消生成，生成完成后消息仍会入库。
- 地球 WebView 在 `ON_PAUSE` 调 `setPaused(true)`，`ON_RESUME` 恢复；Composable 销毁时 `stopLoading + loadUrl(about:blank) + destroy()`。

### 2.4 状态管理约定

- 列表/统计等跨页面数据统一放在 `AppViewModel`，通过 `refreshAll()` 一次性读取快照。
- 页面内部的筛选、输入、弹窗状态用 `remember` / `rememberSaveable`。
- 一次性反馈用 `Channel<String>` + Snackbar：`viewModel.postMessage(...)`。
- 长时间操作（保存、AI、导入、备份）用局部 `saving/loading` 布尔状态 + 按钮禁用/进度条。

---

## 3. 信息架构与导航

### 3.1 底部 7 个一级入口

| 索引 | 文案 | 图标 | 页面 | 说明 |
| --- | --- | --- | --- | --- |
| 0 | 星球 | `Icons.Filled.Star` | `PlanetScreen` | 首页、3D 地球、最近记忆 |
| 1 | 人脉 | `Icons.Filled.Favorite` | `PeopleScreen` | 今天/名录/图谱/纪念日 |
| 2 | 对话 | `Icons.Filled.Email` | `ChatScreen` | 端侧 MiniCPM 对话 |
| 3 | 记忆 | `Icons.Filled.DateRange` | `MemoryScreen` | 时间线/事件/物品/消费 |
| 4 | 记录 | `Icons.Filled.Add` | `RecordScreen` | 新建记录 |
| 5 | 意图 | `Icons.Filled.CheckCircle` | `IntentScreen` | 待办与提醒 |
| 6 | 我的 | `Icons.Filled.Person` | `ProfileScreen` | 模型、数据、隐私 |

导航栏样式：

- 容器 `SpaceSurface`，alpha 0.97，`tonalElevation = 0`；
- 选中图标/文字 `PlanetBlue`，indicator `PlanetBlue` alpha 0.16；
- 未选中 `TextSecondary`；
- 外层 `navigationBarsPadding()`。

### 3.2 Overlay 路由（二级页面）

`MyWorldRoot` 用一个 `Overlay` sealed interface 管理二级页面，**不是** Navigation Compose：

| Overlay | 入口 | 返回行为 |
| --- | --- | --- |
| `Detail(eventId)` | 星球/记忆/记录保存后/人脉共同记忆/消费列表 | `overlay = null` |
| `PersonDetail(personId)` | 人脉列表/图谱/纪念日/建议卡 | `overlay = null` |
| `PersonEditor(personId?)` | 人脉添加/编辑 | 返回人物详情；保存后回人物详情 |
| `Contact(personId)` | 建议卡/详情/联系TA | 返回人物详情 |
| `Model` | 我的/记录页/星球提示 | `overlay = null` |
| `Expense` | 星球月消费/记忆消费 tab | `overlay = null` |

行为特征：

- 有 overlay 时底部导航隐藏，内容区额外加 `navigationBarsPadding()`，避免底部按钮被系统导航栏遮挡。
- 硬件返回键只在 overlay 存在时拦截；在 tab 页按返回键会退出应用。
- 二级页面切换没有转场动画，是直接替换。
- **没有真正的返回栈**：例如“人物详情 → 打开共同记忆详情”后返回，会回到人脉 tab，而不是人物详情。优化时建议改为显式返回栈或 Navigation Compose。

### 3.3 启动与首次引导

- `MainActivity` 使用 `enableEdgeToEdge`，状态栏/导航栏透明、深色图标风格。
- `MyWorldRoot` 首启弹出 `AlertDialog`：
  - 标题“欢迎来到 MyWorld”；
  - 说明示例数据、本地存储、无网络；
  - 主按钮“体验示例世界” → `completeOnboarding(true)`；
  - 次按钮“从空白开始” → `completeOnboarding(false)`；
  - 点击外部或返回也按“从空白开始”处理（`onDismissRequest`）。
- `onboarding_done` 存在 SharedPreferences `myworld`。

### 3.4 Safe area / 键盘

- Root：`Scaffold.contentWindowInsets = WindowInsets(0,0,0,0)`，内容 `statusBarsPadding()`；底部栏自己 `navigationBarsPadding()`。
- 聊天页：`imePadding()`，输入框随键盘上移；`windowSoftInputMode = adjustResize`。
- 编辑类页面（人物编辑、记录草稿、消费、模型）使用 `verticalScroll`，底部留 24–32dp。

### 3.5 Snackbar

- 全局 `SnackbarHost`，所有页面通过 `viewModel.messages` 接收一次性提示。
- 常见文案：保存成功、删除成功、AI 失败、模型未加载、导入/导出结果。
- Snackbar 默认显示在底部导航之上（Scaffold 管理）。

---

## 4. 设计系统

### 4.1 色彩 Token（`ui/theme/Color.kt`）

| Token | Hex | 用途 |
| --- | --- | --- |
| `SpaceBackground` | `#070B1A` | 主背景 |
| `SpaceBackgroundDeep` | `#04060F` | 背景渐变深端 |
| `SpaceSurface` | `#101731` | 卡片/导航栏 |
| `SpaceSurfaceHigh` | `#16203F` | 输入框/次表面/助手气泡 |
| `SpaceBorder` | `#243258` | 卡片/输入描边 |
| `PlanetBlue` | `#4C8DFF` | 主色、选中态、用户气泡、主按钮 |
| `NebulaPurple` | `#9B7BFF` | 次要强调、纪念日、意图主按钮 |
| `AuroraTeal` | `#4ED6C8` | 成功/旅行/联系完成 |
| `WarmOrange` | `#FFB25B` | 消费/生日/家人 |
| `SoftGreen` | `#6BD98A` | 已加载/收到礼金 |
| `SoftYellow` | `#FFD166` | 示例标签/提醒/超期 |
| `DangerRed` | `#FF6B7A` | 删除/错误 |
| `TextPrimary` | `#EEF3FF` | 主文字 |
| `TextSecondary` | `#9FB0D0` | 次要文字/说明 |
| `TextTertiary` | `#6C7C9E` | 更弱文字 |

标记色：

| 类别 | 颜色 |
| --- | --- |
| 旅行 | `#4ED6C8` |
| 消费 | `#FF9F45` |
| 生活 | `#6BD98A` |
| 记忆 | `#A98CFF` |
| 待办 | `#FFD166` |
| 其他 | `#8FA3C8` |

关系色（`relationColor`）：

| 关系 | 颜色 |
| --- | --- |
| 亲人 | `WarmOrange` |
| 朋友 | `AuroraTeal` |
| 同学 | `NebulaPurple` |
| 同事 | `PlanetBlue` |
| 客户 | `SoftGreen` |
| 其他 | `SoftYellow` |

### 4.2 字体与字号（`ui/theme/Type.kt`）

- 字体：`FontFamily.SansSerif`（系统无衬线），无自定义字体文件。
- `displaySmall`：SemiBold，letterSpacing 0.5sp。
- `headlineMedium`：SemiBold，0.2sp。
- `headlineSmall`：SemiBold（页面渐变标题使用）。
- `titleLarge`：SemiBold（统计数字）。
- `titleMedium`：Medium（卡片标题、区块标题）。
- `bodyLarge`：lineHeight 24sp。
- `bodyMedium`：lineHeight 21sp（正文、聊天气泡）。
- `bodySmall`：12sp / lineHeight 18sp / `TextSecondary`（说明、标签、辅助信息）。
- `labelLarge`：Medium。
- `labelSmall`：letterSpacing 0.4sp（Tag、时间戳）。

### 4.3 形状

`MyWorldShapes`：

| 名称 | 圆角 |
| --- | --- |
| extraSmall | 8dp |
| small | 12dp |
| medium | 16dp |
| large | 22dp（GlassCard 使用） |
| extraLarge | 28dp |

其他常用：Chips/按钮胶囊 50%；聊天输入 16dp；用户/助手气泡 16dp（靠近说话人一侧底角 4dp）。

### 4.4 间距与布局

- 页面左右统一 16dp。
- 列表项间距：星球/记忆/意图 12–14dp；人脉 8–10dp；聊天 8dp。
- 卡片内边距：12–16dp；统计卡 14×12dp。
- 页面底部留白：20–32dp。
- 标题区：顶部 8dp + 标题 + 4dp + 副标题。
- 地球卡高度 360dp；关系图谱 400dp；记录图片预览 190dp；详情大图 220dp。

### 4.5 核心通用组件（`ui/components/Common.kt`）

| 组件 | 规格与行为 |
| --- | --- |
| `SpaceBackdrop` | 垂直渐变 `#04060F → #070B1A → #0A1024`；固定种子 `Random(42)` 绘制 70 个星点，alpha 0.12–0.47，半径 0.4–1.8px；避免重组抖动 |
| `GlassCard` | Material3 `Card`，容器 `SpaceSurface` alpha 0.86，圆角 22dp，1dp `SpaceBorder` alpha 0.7 描边 |
| `ClickableGlassCard` | GlassCard + clickable |
| `SectionTitle` | 3×16dp 渐变竖条（PlanetBlue → AuroraTeal）+ 8dp + titleMedium SemiBold；可带 trailing |
| `GradientTitle` | headlineSmall Bold，文字渐变 `TextPrimary → PlanetBlue → NebulaPurple` |
| `StatTile` | 玻璃卡；label bodySmall；value 20sp SemiBold，颜色由调用方指定 |
| `Tag` | 胶囊标签；文字 labelSmall；背景颜色 alpha 0.14；1dp 边框 alpha 0.35；水平 8dp / 垂直 3dp |
| `LocalImage` | 异步解码本地文件；16dp 圆角；失败/空显示“图片” |
| `EmptyState` | 54dp 径向渐变圆 + 标题 + 居中提示，上下 36dp |
| 时间格式化 | `yyyy年M月d日`、`yyyy年M月d日 HH:mm`、`yyyy年M月`；空值“时间待确认/—” |

### 4.6 人脉 UI 组件（`ui/people/PeopleUi.kt`）

| 组件 | 规格 |
| --- | --- |
| `PersonAvatar(path, name, size)` | 圆形；有头像显示图片；否则用姓名首字 + 渐变（颜色由姓名 hash 选关系色，再与 NebulaPurple 渐变） |
| `PillChip(text, selected, onClick)` | Material3 `FilterChip`；胶囊 50%；未选中 `SpaceSurfaceHigh` alpha 0.7 + 描边；选中 `PlanetBlue` + 白字 |
| `InfoLine(label, value)` | label 固定 78dp，bodySmall 次要色；value bodyMedium 主色 |
| `PeopleSectionHeader(title, action)` | 与 SectionTitle 同款渐变竖条，可带右侧操作 |
| `daysLabel(days)` | 今天/明天/N 天后/已过 N 天 |

### 4.7 组件使用惯例

- **主按钮**：`Button` + `PlanetBlue`，胶囊 50%；记录保存、联系人保存、对话加载等。
- **次按钮**：`OutlinedButton`，胶囊 50%。
- **意图新建**：`NebulaPurple`；“发了，记一下”用 `AuroraTeal`。
- **破坏操作**：文字按钮/图标 `DangerRed`，必须二次确认。
- **筛选**：横向滚动 `FilterChip`，每个页面各自实现（星球 ChoiceChip、记忆 TypeChip、意图 StatusChip、人脉 PillChip）。
- **列表**：`LazyColumn`，卡片点击用无涟漪 `clickableNoRipple` 或默认 `clickable`（人脉/记忆有混用）。
- **图标**：Material Icons Filled，尺寸 18–24dp；箭头统一 `›` 文本。
- **无自定义动画**：除进度指示、地球旋转/光晕外，Compose 层没有 `animate*` 转场。

---

## 5. 页面级实现与操控逻辑

### 5.1 星球页 `PlanetScreen`

**目标**：一屏看到“我的世界”的统计、地球和最近记忆。

布局顺序（`LazyColumn`，14dp 间距，左右 16dp）：

1. 标题行：`GradientTitle("MyWorld 万物星球")` + 条件 `Tag("含示例", SoftYellow)`；
2. 副标题：“让散落的生活信息，长成属于自己的世界。”；
3. 第一行统计：记忆数（PlanetBlue）、到访地点（AuroraTeal）；
4. 第二行统计：未完成意图（NebulaPurple）、本月消费（WarmOrange，可点击进消费页）；
5. 时间筛选：本月/本年/全部（横向滚动胶囊）；
6. 分类筛选：全部/旅行/消费/记忆/意图（横向滚动胶囊）；
7. 地球卡：
   - 360dp 高 WebView，顶部圆角 22dp，径向渐变底；
   - 左下角图例：旅行/消费/生活/记忆/待办；
   - 底部说明“拖动旋转 · 双指缩放 · 点击标记查看记录”；
   - 右侧“地点 N”按钮 → `ModalBottomSheet` 地点聚合；
   - “未定位 N”按钮 → `ModalBottomSheet` 未定位列表；
8. 全宽主按钮“添加记忆”→ 切到记录 tab（索引 4）；
9. `SectionTitle("最近记忆")`；
10. 最近 6 条记忆卡（64dp 缩略图、标题、类型 Tag、示例 Tag、日期 + 地点）；空态“还没有记忆”。

交互与状态：

- `timeRange` / `category` 只影响地球标记（`globeMarkers`），**不影响**“最近记忆”列表；这是已知逻辑不一致。
- 地点聚合按 `place.name` 分组，只包含 `place.confirmed && lat/lon != null` 的记录。
- 地球点击标记 → `onOpenDetail(eventId)` → Overlay 详情。
- 地球渲染失败时显示“当前设备无法渲染 3D 地球，已切换为列表模式。”+“重试”（重试只清除错误状态，会重新尝试渲染）。
- 地点 BottomSheet 点击任意地点 → 打开该地点第一条记录详情。
- 未定位 BottomSheet 最多展示 12 条。

优化注意：

- 统计卡与筛选是 `LazyColumn` 的 item，滚动后标题会离开屏幕；可考虑折叠式 TopBar。
- 地球 360dp 在矮屏上占比过大；可加“展开/收起”。
- 最近记忆固定 6 条，无“查看全部”入口。

### 5.2 人脉首页 `PeopleScreen`

**目标**：以“今天该联系谁”为默认入口，兼顾名录、关系图谱和纪念日。

顶部（固定，不随 tab 滚动）：

1. 标题行：`GradientTitle("人脉")` + “＋ 添加”；
2. 副标题：“今天该联系谁，一生人脉帮你记着。”；
3. 4 个胶囊 tab（横向滚动）：
   - 今天 N（N = 建议数）；
   - 名录 N（N = 总人数）；
   - 图谱（无计数）；
   - 纪念日 N（N = 近期庆祝数）。

#### 5.2.1 今天 tab `TodayTab`

- 汇总卡：左侧“今天可以联系”+ 大数字 + 说明；右侧 54dp 圆形爱心；
- 建议卡列表（`LazyColumn`，10dp 间距）：
  - 头像 48dp；
  - 姓名 + 具体关系 Tag（`relationText`，颜色按关系类别）+ 示例 Tag；
  - 上次联系摘要：优先“上次 见面/电话/消息：备注”，否则“上次联系：N 天前”/日期/“还没有联系记录”；
  - 右侧 `›`；
  - 原因标签横向滚动（生日/纪念日/计划/久未联系，按优先级排序，颜色不同）；
  - 两个按钮：“联系TA”（主）、“记一下”（次）。
- 空态：EmptyState + 全宽“添加人脉”按钮。
- 点击卡片 → 人物详情；“记一下” → `InteractionLogDialog`。

#### 5.2.2 名录 tab `DirectoryTab`

- 搜索框：`OutlinedTextField`，圆角 14dp，占位“搜索姓名、拼音、标签或电话”；
- 关系筛选胶囊：全部 + 亲人/朋友/同学/同事/客户/其他；
- 计数：“共 N 位 · 当前 M 位”；
- 人物行（玻璃卡，8dp 间距）：
  - 44dp 头像；
  - 姓名 + 关系 Tag + 示例 Tag；
  - 标签用“ · ”连接；
  - 上次联系日期/“还没有联系记录”；
  - 右侧 `›`；
- 列表底部“添加人脉”按钮；
- 空态“没有找到人脉”。

> 搜索是**客户端即时过滤**：`person.searchable()` 包含姓名、关系类别、具体关系、标签、电话、拼音与首字母；不区分大小写。与全局 `searchQuery` 解耦。

#### 5.2.3 图谱 tab `GraphTab`

- 400dp 高的 `Canvas` 关系图谱（玻璃卡内，8dp 内边距）；
- 说明：“中心是「我」，实线表示关系类别，紫色虚线表示谁介绍了谁。点按头像查看详情。”；
- 关系图例横向滚动。

图谱绘制逻辑（`PeopleGraph.kt`）：

- 中心“我”：`PlanetBlue` 实心圆 + 白色描边；
- 节点半径：`min(宽,高) * 0.055`，限制 18–52px；
- 布局：前 8 人内圈半径 `0.24 * base`（不足 20 人时内圈 `0.33 * base`），其余外圈 `0.42 * base`，从 12 点方向顺时针均分；
- 每个人到中心画实线，颜色为关系色 alpha 0.42；
- 有介绍人时，介绍人 → 被介绍人画紫色虚线（10/9 虚线，alpha 0.55）；
- 头像：本地图片裁剪成圆；无图用首字；
- 每个节点外圈有 alpha 0.22 光晕 + 2.2dp 关系色描边；
- 点击命中：取最近节点，距离 ≤ 半径×1.5 即打开详情。

> 当前不支持缩放/拖动；20 人时外圈 12 个节点，标签开始变密。

#### 5.2.4 纪念日 tab `CelebrationsTab`

- `PeopleSectionHeader("近期生日与纪念日")`；
- 庆祝项：头像 42dp、姓名 · 标题、公历/农历日期、右侧天数 Tag（≤1 天 WarmOrange，否则 NebulaPurple）；
- 空态“近期没有纪念日”；
- `PeopleSectionHeader("人情往来")`；
- 两个统计卡：我送出（WarmOrange）、我收到（SoftGreen）；
- 礼金列表：头像 36dp、姓名 · 场合、日期、金额（送出前加 `-`，收到 `+`）；
- 空态“还没有礼金记录”。

### 5.3 人物详情 `PersonDetailScreen`

结构（`verticalScroll`）：

1. 顶部行：返回、编辑图标、删除图标；
2. 头像 72dp + 渐变姓名 + 标签横排（具体关系、最多 4 个标签、示例、AI 已停用）；
3. 两个按钮：“联系TA”（PlanetBlue）、“记一下”（Outlined）；
4. 全宽 OutlinedButton：“AI 帮我想下一步”（加载中显示“端侧模型思考中…”；`aiOptOut` 时禁用）；
5. 信息卡：
   - 生日 + 下次天数；“出生年份”；“认识纪念日”；“下次纪念”；“联系节奏”；“上次联系”；“下次联系”；“电话”；“备注”；“介绍人”（可点击跳转）；
6. “共同记忆”区块 + “关联”按钮：
   - 横向卡片 176dp，图 104dp，标题、日期 · 地点；
   - 右上角 `×` 取消关联；
   - 空态引导“选择记忆”；
7. “联系记录”区块：右侧“AI 整理聊天”“记一下”；
   - 每条记录：方式 Tag、日期、备注、关联记忆标题、编辑/删除；
8. “纪念日”区块：标题、日期/农历、剩余天数、删除；
9. “人情往来”区块：送出/收到统计、礼金行、删除；
10. 底部 32dp。

交互：

- 所有写操作完成后 `reloadKey++` 重新读取 `personDetail`，不依赖全局刷新。
- AI 结果弹窗：标题“xxx · AI 生成”，正文可滚动；“复制”；若可保存则“存为联系记录”；底部“内容由端侧 MiniCPM-V 生成，可能存在偏差，请核对后使用。”
- 删除人物二次确认，说明会删联系记录/纪念日/礼金/记忆关联，但不删地图记忆。

### 5.4 人物编辑 `PersonEditorScreen`

结构（`verticalScroll`）：

1. 返回 / 删除（编辑态）；
2. `GradientTitle("添加人脉"/"编辑人脉")`；
3. 头像 84dp + “选择头像/移除”；
4. “基本信息”玻璃卡：
   - 姓名（必填）；
   - 关系类别胶囊（亲人/朋友/同学/同事/客户/其他）；
   - **具体关系**输入框：占位“大学室友 / 工作同事 / 铁哥们 / 家人”；
   - 标签输入（逗号分隔，最多 8 个）；
   - 电话；
   - 备注（多行）；
   - 标签预览；
5. “生日与纪念日”：
   - 公历/农历胶囊；
   - 年（可选）/月/日数字输入；
   - 认识纪念日日期选择；
6. “联系节奏”：
   - 说明；
   - 0/7/14/30/60/90/180 天胶囊；
   - 介绍人下拉；
   - “不把 TA 用于 AI”开关；
7. 错误文字；
8. 全宽主按钮“添加人脉/保存修改”（姓名非空才可用）；
9. 日期选择弹窗、删除确认弹窗。

保存逻辑：

- 新人物生成 UUID；人物 `relationDetail` 去空白后存 `null` 或具体文本；
- 生日必须同时有月和日；
- 自动用 ICU `Han-Latin` 生成拼音与首字母；
- 自动计算 `nextContactAt = startOfDay(lastContact ?: createdAt) + cadenceDays + 12h`；
- 保存后触发 `refreshAll()` 与该人物的本地提醒调度。

### 5.5 联系TA `ContactComposerScreen`

结构：

1. 返回；
2. 头像 52dp + “联系 xxx” + 关系标签；
3. 场景胶囊：问候近况/生日祝福/跟进上次/约见面/说声谢谢/自定义；
4. 消息编辑卡：
   - 多行输入（5–10 行）；
   - AI 生成标记“AI 生成 · 请核对后使用”（AuroraTeal）；
   - “想让 AI 知道的事（可选）”单行输入（`aiOptOut` 时禁用）；
   - “AI 按你们的记录改写”按钮（加载中“端侧模型正在写…”；停用时“已为 TA 关闭 AI 使用”）；
5. 操作按钮：“复制并打开微信”“复制并打开短信”“只复制消息”；
6. 复制后出现确认卡：
   - “发完了吗？”；
   - “发了，记一下”按钮（AuroraTeal）→ 新增 MESSAGE 联系记录，备注为消息前 300 字，返回人物详情；
7. 底部 32dp。

模板逻辑：

- 切换场景时，如果用户没有手动编辑过（`userEdited=false`），自动填入模板；
- AI 生成后 `userEdited=true`，切换场景不会覆盖 AI 文本；
- 微信：`getLaunchIntentForPackage("com.tencent.mm")`；短信：`ACTION_SENDTO smsto:phone`；
- 只复制不打开应用，也会显示“发了，记一下”。

### 5.6 对话 `ChatScreen`

结构（`Column` + `imePadding`）：

1. 标题行：`GradientTitle("对话")` + 副标题“和小万聊聊，所有推理都在本机完成。”；右侧清空图标（有消息时）；
2. 模型状态卡：
   - Tag“端侧模型已加载/未加载”；
   - Tag“llama.cpp + mtmd”；
   - 说明文字；
   - 未加载时右侧“加载模型”按钮；加载中显示 24dp 进度圈；
3. 消息区：
   - 无消息：欢迎语“你好，我是小万。”+ 说明 + 3 个快捷问题（今天该联系谁 / 给周宁写问候 / 总结人脉）；
   - 有消息：`LazyColumn`，消息气泡：
     - 用户：右对齐，PlanetBlue 底，白字；
     - 助手：左对齐，SpaceSurfaceHigh 底，TextPrimary；
     - 最大宽度 86%，16dp 圆角，靠近说话人一侧底角 4dp；
     - 下方 HH:mm 时间戳；
   - 生成中：额外“小万正在本机思考…”气泡 + 16dp 进度圈；
4. 输入区：
   - `OutlinedTextField`，占位“和小万说点什么…”，maxLines 4，圆角 16dp；
   - IME 动作为 Send；
   - 48dp 发送按钮，输入非空且非 busy 时 PlanetBlue，否则 SpaceSurfaceHigh；
5. 自动滚动：消息数变化或 busy 变化时滚到最新。

对话 Prompt 组装（`AppViewModel.sendChat`）：

1. 用户消息先入库（无论模型是否加载）；
2. 若模型未 `LOADED`：Snackbar 提示去加载，结束（**不会产生助手回复**）；
3. 取最近 8 条消息拼成“用户：…/助手：…”；
4. 注入本地上下文：
   - 今天日期（M月d日）；
   - 人脉总数；
   - 今天建议联系的前 8 位：姓名（具体关系）：原因；
   - 若无建议，写“今天没有待联系提醒”；
5. 提示词要求“直接回复最后一条用户消息，简洁自然，不要输出分析过程或 `<think>` 标签”；
6. `generateText(CHAT_SYSTEM_PROMPT, prompt, 400)`；
7. 成功：回复入库；空回复提示；
8. 失败：Snackbar“端侧对话失败：…”；
9. `chatBusy=false`。

其他：

- 对话历史存 `chat_messages`，读取最近 50 条，按时间正序展示；
- 清空按钮直接删全部对话（无二次确认）；
- 当前对话只支持文本，**没有图片输入入口**（虽然模型和 `ChatMessage.imagePath` 支持图片）；
- 生成中切换 tab 不会中断；回到对话页可看到最终结果；
- 生成失败不会自动重试，也没有“重新生成”按钮。

### 5.7 记忆 `MemoryScreen`

结构：

1. 标题“时空记忆”+ 副标题；
2. 搜索框（全局 `viewModel.searchQuery`，胶囊形填充样式）；
3. “显示示例数据”开关（全局 `showSample`）；
4. `TabRow`：时间线/事件/物品档案/消费；
5. 时间线/事件共享筛选：
   - 事件类型（前 5 类）；
   - 时间范围（本月/本年/全部）；
   - 地点（所有非空地点名）；
6. 内容：
   - 时间线：记忆卡（76dp 缩略图、标题、示例 Tag、摘要 2 行、类型/日期/地点 Tag、金额/物品/待办摘要）；
   - 事件：按事件类型分组，带数量标题；
   - 物品档案：新增按钮 + 物品卡（72dp 图、名称、品牌、价格/购买日期/存放、保修、来源/编辑/删除）；
   - 消费：一个“消费统计”入口卡，点击进 `ExpenseScreen`；
7. 空态按 tab 与搜索状态区分。

物品档案：

- 新增/编辑弹窗：名称、品牌型号、价格（元）、存放位置、保修说明；
- 价格保存为分；
- 删除只删物品档案，不删原始记录/消费；
- “来源”按钮仅在有 `sourceRecordId` 时可用。

### 5.8 记录 `RecordScreen`

结构（`verticalScroll`）：

1. 标题“记录生活”+ 副标题；
2. 模型状态卡：“端侧推理：未集成/未加载/加载中/已加载”+“模型只在本机处理你主动提交的内容。”+“模型管理”文字按钮；
3. 输入卡（未进入草稿态时）：
   - 多行输入（至少 150dp 高），占位示例“今天在北京买了一台咖啡机，花了 1299 元……”；
   - 图片预览 190dp + EXIF 信息：
     - “EXIF：拍摄时间 可用/不可用；地点 可用（需你确认后才会保存）/不可用”；
   - “选择图片 / 截图”（系统 Photo Picker）或“更换图片”；
   - “AI 帮我整理”（PlanetBlue）与“手动填写”（Outlined）并排；
   - 提示“模型未加载时仍可手动创建；模型结果必须经你确认后才会写入数据库。”；
4. 草稿确认态（`DraftFormCard`）：
   - “确认记录内容”+ 说明；
   - “本地规则填充（非 AI）”按钮（`LocalRules.extract`）；
   - 事件标题（必填）、摘要、事件类型下拉、事件日期、时间原文、地点名称；
   - 坐标确认：显示城市级坐标，勾选后才会上地球；否则提示会进入“未定位记忆”；
   - 图片预览 + EXIF 使用按钮（使用拍摄时间 / 使用 EXIF 坐标，均需确认）；
   - 消费卡：开关 + 金额 + 分类；
   - 物品卡：开关 + 名称/品牌/存放/保修；
   - 待办卡：开关 + 标题/分类/截止日期/时间原文；
   - 模型提取文字（如有）；
   - “需要你确认”警告/不确定项；
   - 返回 / 确认保存（保存中“保存中…”）；
   - “原始输入会与确认后的内容一起保留，便于回溯。”；
5. 日期选择弹窗（事件日期/待办截止日期）；
6. 模型引导弹窗。

**重要现状（Codex 必须知道）**：

- “AI 帮我整理”在 v1.2.0 中**还没有接入真实推理**：无论模型是否已加载，点击都会打开“端侧模型尚未可用”弹窗；弹窗里可去模型管理或转手动填写。
- 真实可用的 AI 入口目前是：对话页、人脉 AI 写消息、整理聊天、下一步建议、模型管理里的文字/图片测试。
- 记录保存流程是完整可用的：`SaveRequest.validate()` → 事务写入 source_record、place、event、expense/item/intent、record_relations。
- 没有可靠坐标（未勾选确认）时，`places.lat/lon` 存 null，记录进入“未定位”。

### 5.9 意图 `IntentScreen`

结构：

1. 标题“意图银行”+ 副标题“让每一个想法，都有机会变成行动。”；
2. 状态筛选胶囊：全部/待确认/待处理/进行中/已完成（前 4 个状态）；
3. 全宽主按钮“新建待办”（NebulaPurple）；
4. 分组列表：
   - 已过期 · N；
   - 有截止日期 · N；
   - 无日期 · N；
   - 已关闭 · N（已完成/已失效）；
5. 待办卡：
   - 标题 + 示例 Tag；
   - 状态 Tag（颜色随状态）、类型 Tag、截止日期 Tag；
   - 截止时间原文；
   - 备注；
   - “提醒”开关（需要 POST_NOTIFICATIONS；未授权时先请求，拒绝则不开启）；
   - “来源”文字按钮（有来源记录时）；
   - 编辑/删除图标；
   - 状态动作：开始 / 完成 / 标记失效 / 重新打开；
6. 新建/编辑弹窗：
   - 标题（必填）、分类下拉、状态下拉；
   - 截止时间原文；
   - 截止日期选择/清除；
   - 备注；
   - 提示“提醒不会默认开启；需要你回到列表后手动打开。”；
7. 删除确认弹窗。

提醒逻辑：

- 开关打开：`reminderAt = dueAt ?: now + 24h`，`AlarmManager.setAndAllowWhileIdle` 调度；
- 开关关闭：取消；
- Android 13+ 需通知权限；拒绝后不写 `reminderAt`；
- 提醒是本地非精确闹钟，可能有数分钟偏差。

### 5.10 我的 `ProfileScreen`

结构：

1. 标题“我的”+ 副标题；
2. “端侧模型”区块：
   - 玻璃卡：设置图标 + “MiniCPM-V 4.7 1B” + “模型管理 · 导入 / 校验 / 加载” + `›`；
   - 三个 Tag：主模型已导入/未导入、视觉投影已导入/未导入、推理引擎可用/未集成；
   - 点击进 `ModelScreen`；
3. “数据”区块（每行带图标 + 标题 + 副标题 + `›`）：
   - 体验示例世界；
   - 清除示例数据（二次确认，只删示例）；
   - 导出备份（ZIP + 可选图片；不加密）；
   - 导入备份（只增不覆盖、按 ID 跳过、失败回滚）；
4. “关于”区块：
   - 隐私说明弹窗；
   - 功能清单弹窗；
   - 开源资源与许可弹窗；
5. 页脚“MyWorld 万物星球 v1.0.0 · 本地优先”。

**已知 UI 不一致**：

- 页脚仍写 `v1.0.0`，应更新为 `v1.2.0`；
- 功能清单里“MiniCPM-V 端侧推理”仍标记为“未实现”，而实际已集成并实测；
- 所有“数据”行都复用 `Refresh` 图标，语义不准确（示例/导出/导入应换图标）。

### 5.11 模型管理 `ModelScreen`

结构：

1. 返回；
2. 标题“模型管理”+ 副标题“MiniCPM-V 4.7 1B · 本地优先”；
3. 状态横幅：
   - Tag“推理引擎已集成/未集成”；
   - Tag 加载状态（未加载/加载中/已加载/加载失败/不可用）；
   - 说明文字（集成后为 llama.cpp + mtmd 文案）；
   - 可用存储；
   - 最近消息；
4. “模型文件”：
   - 主模型卡：建议文件名、状态 Tag、大小、SHA-256 前 16 后 8、选择/重新导入；
   - 视觉投影卡：同上；
   - 导入进度卡：百分比/已复制字节、线性进度、取消导入；
5. “操作”：
   - 加载模型（加载中禁用并显示进度）；
   - 测试文字理解（弹窗输入 + 结果 + 耗时）；
   - 测试图片理解（系统图片选择器 + 结果 + 耗时）；
   - 卸载模型（二次确认，只删模型文件）；
   - 提示“卸载只删除模型文件，不会影响生活记录。”；
6. “导入提示”5 条；
7. 各类结果/确认弹窗。

状态机：

- 文件状态：未导入 / 导入中 / 已导入 / 文件无效；
- 加载状态：未加载 / 加载中 / 已加载 / 加载失败 / 不可用；
- 导入：`.part` 临时文件 → GGUF 魔数校验 → 重命名 → SHA-256 → 写 `model_settings`；
- 导入可取消，取消后删除临时文件；
- 存储不足会提前失败；
- 加载：主模型必需，视觉投影可选；线程数 `availableProcessors.coerceIn(2,6)`；上下文 2048。

### 5.12 记录详情 `DetailScreen`

结构：

1. 返回 / 编辑 / 删除；
2. 渐变标题（事件标题）+ 类型 Tag + 示例 Tag；
3. 大图 220dp（有图片时）；
4. 信息卡：时间、时间原文、地点、坐标（来源/精度）、摘要、创建时间、修改时间；
5. 关联消费（金额、类型、分类、日期）；
6. 物品档案（名称、型号、价格、存放、保修）；
7. 关联待办（标题、状态、分类、截止）；
8. 原始记录（用户原始输入、模型提取文字、可展开模型原始 JSON）；
9. 编辑弹窗（标题/摘要/类型/日期/时间原文/地点/经纬度/坐标确认）；
10. 删除确认（会删除关联消费、物品、待办；不可撤销）。

### 5.13 消费地球 `ExpenseScreen`

结构：

1. 返回；
2. 标题“消费地球”+ 副标题；
3. 两个统计卡：本月支出（CNY，笔数）、全部笔数（不同币种分开统计）；
4. “按分类”汇总；
5. “按地点”汇总（未定位显示“未定位消费”）；
6. “最近消费”列表：
   - 56dp 缩略图；
   - 金额（退款 AuroraTeal，其他 WarmOrange）；
   - 分类 · 类型 · 日期；
   - 地点 Tag；关联记录标题可点击；
   - 编辑/删除；
7. 编辑弹窗：金额、分类、类型；
8. 删除确认（只删消费，不删来源记忆）。

### 5.14 对话框清单

| 对话框 | 页面 | 字段/内容 |
| --- | --- | --- |
| 记一下 / 编辑联系记录 | 人脉 | 方式胶囊、时间（自动）、备注（必填） |
| 添加纪念日 | 人物详情 | 公历/农历、名称、月/日/年、备注 |
| 人情往来 | 人物详情 | 送出/收到、金额、场合、备注 |
| 关联照片/事件 | 人物详情 | 未关联记忆列表（缩略图、标题、日期、地点、关联） |
| AI 整理聊天 | 人物详情 | 多行聊天记录、提示、提取要点 |
| AI 结果 | 人物详情 | 可滚动正文、复制、存为联系记录 |
| 人物删除 | 人物详情/编辑 | 二次确认 |
| 物品新增/编辑 | 记忆 | 名称、品牌、价格、存放、保修 |
| 物品删除 | 记忆 | 二次确认 |
| 待办新建/编辑 | 意图 | 标题、分类、状态、截止原文、日期、备注 |
| 待办删除 | 意图 | 二次确认 |
| 记录编辑 | 详情 | 标题、摘要、类型、日期、时间原文、地点、经纬度、确认 |
| 记录删除 | 详情 | 二次确认 |
| 消费编辑 | 消费 | 金额、分类、类型 |
| 消费删除 | 消费 | 二次确认 |
| 模型卸载/测试 | 模型 | 二次确认/输入/结果 |
| 示例清除/导入/导出/隐私/功能/许可 | 我的 | 说明与确认 |
| 欢迎引导 | 启动 | 示例世界/空白开始 |

---

## 6. 关键业务逻辑

### 6.1 “今天该联系谁”建议算法

输入：`people`（含示例，受 `showSample` 影响）、`anniversaries`、最近互动。

对每个人收集原因：

| 原因类型 | 触发条件 | 文案 | 优先级 |
| --- | --- | --- | --- |
| 生日 | 未来 0–7 天 | 今天生日 / 生日还有 N 天 | 今天 0，否则 1 |
| 纪念日 | 未来 0–7 天 | `{标题} · 今天/还有 N 天` | 今天 2，否则 3 |
| 计划联系 | `nextContactAt` 已到/已过 | 计划今天联系 / 计划联系已过 N 天 | 4 |
| 久未联系 | 有节奏且距上次 ≥ 节奏；无记录时按创建时间年龄 | 已 N 天没联系（节奏 N 天）/ 还没有联系记录 | 5 |

排序：

1. 原因去重（type + label）；
2. 按最小 priority；
3. 同优先级按“距上次联系天数”从大到小；
4. 再按姓名。

其他：

- 生日支持公历/农历；农历用 `android.icu.util.ChineseCalendar` 逐日查找，最多 400 天；闰月按同月同日近似。
- 纪念日 `recurring` 默认每年循环。
- 近期庆祝列表默认 90 天内。

### 6.2 联系时间重算

`addInteraction / updateInteraction / deleteInteraction` 后调用 `recomputeContact`：

- `last_contact_at = MAX(interactions.occurred_at)`；
- `next_contact_at = startOfDay(last) + cadenceDays 天 + 12 小时`（cadence > 0 且 last 非空）；
- 无互动时清空。

人物保存时同样按 `lastContactAt ?: createdAt` 计算 `nextContactAt`。

### 6.3 搜索

- 全局搜索 `searchQuery` 通过 `WorldRepository.timeline()` 影响星球/记忆的事件列表；`MemoryScreen` 的物品档案另做本地过滤。
- 人脉搜索独立：姓名、关系类别、具体关系、标签、电话、拼音、拼音首字母；SQL 中 `LIKE` 参数重复 7 次。
- 拼音由 `PinyinUtil`（ICU `Han-Latin`）生成；例如“周宁”→ `zhouning / zn`。

### 6.4 示例数据与版本迁移

- 示例世界：北京/上海/杭州/广州/成都等 17 条记忆、17 个地点、17 张照片（保持既有基线）。
- 示例人物：
  - `seedSamplePeople()`：仅当存在示例事件且没有示例人物时创建最初 6 位；
  - `upgradeSamplePeople()`：补全旧 6 位 `relation_detail`，并追加 14 位，共 20 位；
  - 关系覆盖：大学室友、工作同事、铁哥们、家人、客户、项目搭档、高中同学等；
  - 示例人物带 `is_sample=1`，并关联示例事件（共同记忆）、互动、纪念日、礼金。
- **版本闸门**：`AppViewModel` 启动时仅当 `people_seed_version < 3` 才执行升级，成功后写 3；用户删除示例联系人后不会被重新补回。用户主动“体验示例世界”时仍会显式调用 seed/upgrade。
- 清除示例：只删 `is_sample=1` 的记录及图片；真实数据不受影响。

### 6.5 记录保存事务

`WorldRepository.save(SaveRequest)`：

1. 校验标题、金额、坐标范围、物品/待办必填；
2. `beginTransaction()`；
3. 插入 `source_records`（原文、图片、模型文字、JSON、来源）；
4. 有地点则插入 `places`；只有 `placeConfirmed` 且坐标合法才写 lat/lon，否则写 null 且来源改 `text`；
5. 插入 `events`；
6. 按开关插入 `expenses / items / intents`；
7. 每条关联写 `record_relations`；
8. `setTransactionSuccessful()`，失败回滚。

### 6.6 端侧 AI（人脉）

| 功能 | 提示词 | maxTokens | 说明 |
| --- | --- | --- | --- |
| AI 写消息 | `PeoplePrompts.messagePrompt` | 220 | 按场景；只使用档案/互动；不编造；不足时通用问候 |
| AI 整理聊天 | `summarizePrompt` | 300 | 提取近况/跟进/约定/情绪，每条以 `-` 开头 |
| AI 下一步 | `nextStepPrompt` | 160 | 一个今天可执行动作，包含“做什么 + 说什么/问什么” |

共同点：

- 系统提示词 `PeoplePrompts.systemPrompt` 要求：只使用用户提供事实、不编造、不提 AI/模型、只输出消息正文；
- `aiOptOut` 时直接拒绝；
- 结果经 `cleanAiText`：去代码块、去“消息：/建议：”、去引号；
- 写消息若模型忘了称呼，非生日/自定义场景会自动补“姓名，”。

### 6.7 备份

- 格式：ZIP，`data.json` + 可选 `images/`；
- 不加密，界面明确提示；
- 导入：按表逐条插入，主键已存在则跳过，统计 `imported/skipped`；失败回滚；
- 导入后 `refreshAll()`；
- 备份包含：记录、地点、事件、消费、物品、待办、记录关系、人物、互动、纪念日、礼金、事件-人物关联；
- **当前不包含**：`chat_messages`（对话历史）、人物 `relation_detail`（具体关系）。导出 `schema = 2`，尚未随 v1.2 升级；Codex 修改备份结构时需同步导入与版本号。

### 6.8 图片

- 仅处理用户通过系统选择器主动选择的图片；
- 读取 bounds → 按最长边 1600 采样解码 → EXIF 方向修正 → JPEG 88 保存；
- 缩略图宽 480、JPEG 82；
- EXIF 拍摄时间与 GPS 只用于“建议”，用户确认后才写入；
- 删除记录时只删除不再被引用的图片。

---

## 7. 数据模型与数据库

### 7.1 数据库

- 名称：`myworld.db`
- 版本：`DB_VERSION = 3`
- 单例：`MyWorldDb.get(context)`
- 迁移：`onUpgrade` 按版本递增；v1→v2 创建人脉表；v2→v3 为 people 加 `relation_detail` + 创建 `chat_messages`；用 `PRAGMA table_info` 防重复列；不 drop 用户数据。

### 7.2 表结构（核心字段）

| 表 | 字段 |
| --- | --- |
| `source_records` | id, type, raw_text, image_path, thumb_path, model_text, draft_json, source, created_at, updated_at, is_sample |
| `places` | id, name, lat, lon, coordinate_source, accuracy, confirmed, is_sample |
| `events` | id, title, summary, event_type, event_time, time_text, place_id, source_record_id, created_at, updated_at, is_sample |
| `expenses` | id, amount_fen, currency, kind, category, occurred_at, place_id, event_id, source_record_id, is_sample |
| `items` | id, name, brand_model, purchase_at, price_fen, storage_location, warranty_text, image_path, thumb_path, source_record_id, is_sample |
| `intents` | id, title, type, status, due_at, due_text, notes, source_record_id, reminder_at, is_sample |
| `record_relations` | id, from_type, from_id, to_type, to_id, relation, is_sample |
| `model_settings` | id=1, main_path, main_size, main_sha256, mmproj_path, mmproj_size, mmproj_sha256, name, version, imported_at, updated_at |
| `people` | id, name, avatar_path, relation, relation_detail, tags, phone, note, birthday_year/month/day, birthday_calendar, meet_at, cadence_days, last_contact_at, next_contact_at, introducer_id, pinyin, pinyin_initials, ai_opt_out, is_sample, created_at, updated_at |
| `interactions` | id, person_id, kind, occurred_at, note, event_id, is_sample, created_at |
| `anniversaries` | id, person_id, title, year, month, day, calendar, recurring, note, is_sample, created_at |
| `gifts` | id, person_id, direction, amount_fen, occasion, occurred_at, note, is_sample, created_at |
| `event_people` | event_id, person_id, is_sample, created_at（联合主键） |
| `chat_messages` | id, role, text, image_path, created_at |

索引：

- `idx_events_time(event_time DESC)`、`idx_events_type(event_type)`；
- `idx_intents_status(status)`、`idx_expenses_time(occurred_at DESC)`；
- `idx_people_relation(relation)`、`idx_people_next_contact(next_contact_at)`；
- `idx_interactions_person(person_id, occurred_at DESC)`；
- `idx_anniversaries_person(person_id)`；
- `idx_gifts_person(person_id, occurred_at DESC)`；
- `idx_event_people_person(person_id)`；
- `idx_chat_created(created_at)`。

### 7.3 枚举

- `EventType`：旅行/购物/学习/生活/工作/比赛/其他；
- `IntentStatus`：待确认/待处理/进行中/已完成/已失效；
- `ExpenseKind`：支出/收入/退款；
- `RelationCategory`：亲人/朋友/同学/同事/客户/其他；
- `InteractionKind`：见面/电话/消息/其他；
- `CalendarType`：公历/农历；
- `GiftDirection`：我送出/我收到；
- `ContactScenario`：问候近况/生日祝福/跟进上次/约见面/说声谢谢/自定义。

金额统一用 `Long` 分存储；`Money.parseYuanToFen` / `formatFen`。

---

## 8. 端侧 MiniCPM-V 实现

### 8.1 模型文件

| 文件 | 大小 | 用途 |
| --- | --- | --- |
| `MiniCPM-V-4_7-1B-Q4_K_M.gguf` | 672,003,680 B（约 641 MB） | 主模型 |
| `mmproj-model-f16.gguf` | 1,110,017,984 B（约 1.03 GB） | 视觉投影（图片理解） |

- 模型不打进 APK，用户通过系统文件选择器导入；
- 复制到 `filesDir/models/`；
- 主模型必需，视觉投影可选（无视觉投影时只能用文本）。

### 8.2 导入流程

1. `OpenDocument` 选择文件；
2. 查询显示名/大小；
3. 检查可用存储；
4. 以 1MB 缓冲复制到 `.part` 临时文件，每约 1MB 更新进度；
5. 校验 GGUF 魔数（`GGUF`）；
6. 删除旧文件并重命名；
7. 计算 SHA-256；
8. 写 `model_settings`；
9. UI 显示大小、SHA-256 前后缀、已导入。

导入可取消；取消/失败会删除临时文件并恢复状态。

### 8.3 加载与推理

- `LlamaCppEngine.load`：
  - 校验文件存在与非空；
  - 线程数 `availableProcessors.coerceIn(2,6)`；
  - 上下文 2048；
  - 调用 `nativeLoad(mainPath, mmprojPath, threads, contextSize)`；
  - 返回 handle；视觉投影存在时日志 `vision=yes`。
- `analyze`：
  - 未加载直接失败；
  - 调用 `nativeGenerate(handle, prompt, imagePath, maxTokens)`；
  - 原生错误以 `__ERROR__:` 前缀返回，Kotlin 转为 `EngineResult.Failure`；
  - 记录耗时。
- JNI：
  - ChatML 模板（system/user/assistant）；
  - 文本走 `llama_decode` + 采样；
  - 图片走 `mtmd_tokenize` + `mtmd_helper_eval_chunks`；
  - 上下文长度检查；
  - `nativeReset` / `nativeRelease`。

### 8.4 提示词与输出清洗

- `PromptBuilder.systemPrompt`：结构化 JSON 整理，只输出 JSON，不猜测金额/日期/坐标，不确定项进 `uncertainties`。
- `DraftParser`：
  - 提取第一个 `{` 到最后一个 `}`；
  - 兼容 Markdown 代码块；
  - JSON 解析/类型/范围校验；
  - 无法解析返回 Failure，保留原始内容。
- `ModelManager.generateText` 成功后会移除 `<think>...</think>` 与孤立标签，再 trim。
- 注意：模型管理的“测试文字/图片理解”走 `testText/testImage`，不经过 `generateText` 的 think 清洗；UI 可能看到思维链。
- 对话额外在系统提示词中明确禁止输出 think 标签。

### 8.5 性能与限制

- 模拟器（无 GPU）加载约 5 秒（mmap），一次人脉 AI 生成约 20–35 秒，对话回复约 15–45 秒；
- 内存占用较高（主模型 + 视觉投影约 1.7 GB）；
- 重启应用不会自动加载模型；
- 低内存设备建议只导入主模型使用文本能力。

---

## 9. 3D 地球实现

### 9.1 Android 容器 `GlobeView.kt`

- 本地地址：`https://appassets.androidplatform.net/assets/globe/index.html`；
- `WebViewAssetLoader` 只映射 `/assets/`；
- WebView 配置：
  - JS 开启，DOM storage 关闭；
  - 禁止文件/内容访问；
  - 无缓存；
  - 禁止混合内容；
  - 关闭缩放控件；
  - 透明背景；
- `shouldOverrideUrlLoading` 只允许 `appassets.androidplatform.net`；
- JS 桥 `Android` 仅暴露 `onMarkerClick(id)`、`onError(message)`、`onReady()`；
- 原生侧维护 `allowedIds` 白名单：只有当前 markers 的 eventId 能触发详情；
- markers 变化时序列化为 JSON 注入 `window.setMarkers([...])`；
- 生命周期：后台暂停渲染，前台恢复；销毁时移除桥、停止加载、destroy。

### 9.2 JS 场景 `globe.js`

- Three.js 本地模块；
- 透视相机 42°，position z=3.1；
- 地球球体半径 1，96×64 段；
- 贴图 `earth-blue-marble.jpg` + `earth-topology.png`（bumpScale 0.015）；
- 大气层：BackSide + 加法混合 + 菲涅尔 shader；
- 光：环境光 + 主方向光 + 蓝色轮廓光；
- 420 个星点；
- 标记：
  - 经纬度转 3D 坐标；
  - 按 `count` 缩放；
  - 标记球 + halo sprite（脉冲）；
  - `eventId` 绑定点击；
- 交互：
  - 单指拖动：`rotation.y += dx*0.0055`，`rotation.x` 限制 ±1.15；
  - 双指缩放：相机 z 限制 1.55–5.2；
  - 滚轮缩放；
  - 点击（移动 < 6px）用 Raycaster 选中标记，回调原生；
  - 交互后 4 秒恢复自动旋转；
  - 渲染限制 30fps；
  - `setPaused` / `setQuality` 由原生调用；
  - WebGL 上下文丢失 → `onError`。

### 9.3 标记生成（`AppViewModel.globeMarkers`）

- 只包含 `place.confirmed && lat/lon != null`；
- 时间筛选按 `eventTime ?: createdAt`；
- 分类筛选：
  - 全部/记忆：全部；
  - 旅行：`TRAVEL`；
  - 消费：有消费；
  - 意图：有待办；
- 同一坐标聚合到 2 位小数（约 1km 量级）；
- 每个聚合点取第一条事件 ID 作为打开目标，`count` 为聚合数量；
- 颜色按事件类型映射。

---

## 10. 操控与反馈规范

### 10.1 点击与手势

| 场景 | 行为 |
| --- | --- |
| 底部 tab | 切换页面；不保留 tab 内滚动/筛选状态（见优化清单） |
| 卡片 | 打开详情或执行主操作；星球/记忆卡片无涟漪 |
| 头像/节点 | 图谱节点命中半径 1.5×；打开人物详情 |
| 地球 | 拖动旋转、双指/滚轮缩放、点击标记打开详情 |
| 横向胶囊 | 滚动选择；单选 |
| 列表 | `LazyColumn` 纵向滚动；人物详情整体 `verticalScroll` |
| 返回键 | 有 overlay 关闭 overlay；否则退出 |
| 键盘 | 聊天 IME Send；其余页面默认 |
| 文件选择 | 记录/头像/测试图片用系统 Photo Picker；模型/备份用 SAF |
| 外部应用 | 联系TA 打开微信/短信；不读取内容 |

### 10.2 加载/空/错误

- 加载：按钮内 16dp 进度圈 + 文案（保存中/加载中/思考中/导入中）；
- 空态：`EmptyState`（标题 + 提示），部分页面加行动按钮；
- 错误：表单内红色 bodySmall 文案；全局 Snackbar；模型页横幅；
- 危险操作：AlertDialog 二次确认，确认按钮红色；
- AI 标识：Tag“AI 生成 · 请核对后使用”/“AI 生成”；人物详情弹窗底部免责声明。

### 10.3 文案风格

- 短句、口语、克制；不夸张承诺；
- AI 不自称模型；
- 隐私/限制直说（“备份未加密”“未实现的功能不会标记为可用”）；
- 示例数据明确标“示例”。

---

## 11. 已知问题与优化清单（按优先级）

### P0：会误导或明显影响体验

1. **记录页“AI 帮我整理”未接真实推理**：点击永远弹“端侧模型尚未可用”，即使模型已加载。建议接 `analyzeText` + `DraftParser`，或明确改成“去模型管理”。
2. **功能清单过期**：`ProfileScreen` 将“MiniCPM-V 端侧推理”标为未实现，页脚还是 `v1.0.0`。与 v1.2.0 实际能力冲突。
3. **对话模型未加载时**：用户消息先入库，然后只弹 Snackbar，不产生回复，也没有重试/删除入口。建议发送前拦截，或允许稍后重试。
4. **对话宣称“文本与图片”**：模型状态卡写“文本与图片均在本机处理”，但对话没有图片入口。建议加图片按钮，或改文案为“文本”。
5. **二级返回没有栈**：人物详情 → 共同记忆详情，返回会回到人脉 tab 而不是人物详情。建议引入返回栈。

### P1：交互与信息架构

6. **7 个底部 tab 偏挤**：小屏上文字/触控区域紧张；可考虑“记录”改为悬浮按钮，或把“我的”收进顶部。
7. **tab 切换状态丢失**：星球筛选、人脉 tab/搜索、对话草稿输入等会重置；建议用 `SaveableStateHolder` 或把筛选状态提升到 ViewModel。
8. **关系图谱无缩放/拖动**：20 人以上会拥挤；建议加双指缩放、拖动、点击聚焦，或按关系聚类。
9. **星球筛选只作用于地球**：最近记忆列表不受时间/分类筛选影响，容易误解；应统一过滤或明确标注。
10. **搜索全局耦合**：记忆页搜索会同时影响星球时间线；建议搜索只作用当前页或显式显示“全局搜索”。
11. **AI 等待无进度/取消**：15–45 秒只有转圈；建议流式输出、可取消、重新生成、耗时显示。
12. **对话历史仅 50 条且无分页**：更早消息不可见；建议分页或“加载更多”。
13. **模型不自动加载**：每次进程启动都要手动加载；可提供“启动时自动加载”开关。
14. **测试文字/图片不过滤 think**：模型管理测试结果可能包含思维链；统一清洗。
15. **我的数据行图标全是 Refresh**：示例/导出/导入语义不清；换用对应图标。
16. **备份缺字段**：ZIP 不包含聊天历史与人物 `relation_detail`，换机/重装后会丢失“大学室友/铁哥们”等具体关系和对话；建议把 `schema` 升到 3，补齐 `chat_messages` 与 `relation_detail` 的导出/导入。

### P2：设计系统与可访问性

16. **Chips 三套实现**（ChoiceChip/TypeChip/StatusChip/PillChip）：样式重复且选中色不同；建议抽成统一 `MWChip(accent)`。
17. **InfoLine 两套实现**（Common 与人脉）：宽度/字号不同；统一。
18. **点击反馈不统一**：部分卡片无涟漪、部分有；建议统一“可点击卡片”组件与按压反馈。
19. **无 Compose 转场动画**：页面/弹窗切换生硬；可加共享元素或淡入。
20. **可访问性**：部分头像/图标 `contentDescription = null`；字号固定 sp，未验证大字体；Tag 对比度偏低。
21. **底部导航无徽标**：今天建议数、未完成待办数没有提示；可加 Badge。
22. **关系图谱标签可能重叠**：20 人外圈 12 个节点；建议标签避让或仅显示首字+点击展开。
23. **聊天清空无确认**：误触会丢全部历史；建议二次确认。
24. **“联系TA”返回路径**：从建议卡进入后返回落在人物详情，而非今天列表；可接受但应统一预期。

---

## 12. 源码索引与验证

### 12.1 关键文件

| 文件 | 职责 |
| --- | --- |
| `MyWorldRoot.kt` | 7 tab、overlay 路由、Snackbar、引导 |
| `AppViewModel.kt` | 全局状态、刷新、CRUD、对话、AI、备份 |
| `ui/theme/Color.kt` / `Type.kt` / `Theme.kt` | 颜色、字体、形状 |
| `ui/components/Common.kt` | 背景、玻璃卡、标题、Tag、空态、时间格式 |
| `ui/PlanetScreen.kt` | 星球首页、地球卡片、地点/未定位 sheet |
| `ui/people/PeopleScreen.kt` | 人脉四个 tab |
| `ui/people/PeopleGraph.kt` | Canvas 关系图谱 |
| `ui/people/PeopleUi.kt` | 头像、胶囊、InfoLine、关系色 |
| `ui/people/PeopleDialogs.kt` | 联系记录/纪念日/礼金/记忆选择 |
| `ui/PersonDetailScreen.kt` | 人物详情与 AI 入口 |
| `ui/PersonEditorScreen.kt` | 人物编辑 |
| `ui/ContactComposerScreen.kt` | 联系TA、模板、复制/打开微信短信 |
| `ui/ChatScreen.kt` | 端侧对话 |
| `ui/MemoryScreen.kt` | 记忆四 tab |
| `ui/RecordScreen.kt` | 记录与草稿确认 |
| `ui/IntentScreen.kt` | 待办与提醒 |
| `ui/ProfileScreen.kt` | 我的、备份、隐私 |
| `ui/ModelScreen.kt` | 模型导入/加载/测试 |
| `ui/DetailScreen.kt` | 记录详情与编辑 |
| `ui/ExpenseScreen.kt` | 消费统计与编辑 |
| `ui/theme/*` | 主题 |
| `data/MyWorldDb.kt` | 数据库与迁移 |
| `data/Models.kt` / `PeopleModels.kt` | 数据模型与枚举 |
| `data/WorldRepository.kt` | 世界数据、保存事务、示例世界、聊天存取 |
| `data/PeopleRepository.kt` | 人脉查询、建议、种子/升级、CRUD |
| `data/PeopleDates.kt` | 公历/农历、拼音 |
| `data/PeoplePrompts.kt` | 人脉 AI 提示词 |
| `data/BackupCodec.kt` | ZIP 备份 |
| `data/ImageStore.kt` | 图片落盘/EXIF/缩略图 |
| `ai/ModelManager.kt` | 模型状态机、导入、加载、生成、think 清洗 |
| `ai/LlamaCppEngine.kt` | JNI 桥接 |
| `ai/PromptBuilder` / `DraftParser` | 记录结构化提示词与解析 |
| `globe/GlobeView.kt` | WebView 容器与 JS 桥 |
| `assets/globe/globe.js` | Three.js 地球与手势 |
| `reminder/ReminderScheduler.kt` | 本地提醒 |

### 12.2 构建与安装

```bash
cd /Users/pwngwc/Apkcode/MyWorld
export JAVA_HOME=/opt/homebrew/Cellar/openjdk@17/17.0.19/libexec/openjdk.jdk/Contents/Home
./gradlew :app:assembleDebug :app:testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.myworld.planet/.MainActivity
```

### 12.3 关键验证命令

```bash
adb logcat -d -s "MyWorldLlama:*"
adb shell run-as com.myworld.planet cat shared_prefs/myworld.xml
adb shell screencap -p /sdcard/screen.png && adb pull /sdcard/screen.png /tmp/screen.png
```

### 12.4 截图

| 页面 | 文件 |
| --- | --- |
| 人脉首页（20 位示例 + 具体关系） | `screenshots/people-home.png` |
| 关系图谱 | `screenshots/people-graph.png` |
| 人物详情 | `screenshots/person-detail.png` |
| AI 写消息 | `screenshots/ai-message.png` |
| 对话页 | `screenshots/chat-home.png` |
| 端侧回复 | `screenshots/chat-reply.png` |
| 模型加载 | `screenshots/model-loaded.png` |

---

## 13. 给 Codex 的建议改造顺序

### 第一阶段：修正确性（低风险、高收益）

1. 接通记录页 AI 整理（`analyzeText` → `DraftParser` → 草稿表单）。
2. 修正“我的”页版本号与功能清单。
3. 对话发送前检查模型状态；未加载时保留输入，不写用户消息。
4. 统一 think 清洗到所有模型输出入口。
5. 统一 `InfoLine` 与 Chips，减少重复代码。

### 第二阶段：导航与状态

6. 引入返回栈（人物详情 → 记忆详情可返回人物）。
7. 用 `SaveableStateHolder` 保留 tab 内筛选/滚动/输入。
8. 对话加流式输出、取消、重新生成、耗时。
9. 对话加图片输入（复用 `mtmd` 与 `ChatMessage.imagePath`）。

### 第三阶段：视觉与关系体验

10. 图谱加缩放/拖动/聚焦与标签避让。
11. 底部导航加 Badge（今天建议、未完成待办）。
12. 统一按压反馈与转场动画。
13. 大字体/对比度/内容描述可访问性检查。

> 任何优化都必须保持：无网络、示例隔离、AI 不伪造、用户确认后写入、20 位示例人脉与 7 个入口不回退。

---

## 14. 一句话总结

v1.2.0 的 APK 已经形成“记录 → 地图 → 人脉 → 端侧对话”的完整本地闭环：Compose 深空界面 + SQLite 本地数据 + llama.cpp 端侧推理 + WebView 3D 地球。后续优化的核心不是加更多页面，而是把**状态保持、返回栈、AI 入口一致性、对话能力与设计系统统一**做扎实。
