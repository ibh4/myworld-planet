package com.myworld.planet

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myworld.planet.ui.ChatScreen
import com.myworld.planet.ui.ContactComposerScreen
import com.myworld.planet.ui.DetailScreen
import com.myworld.planet.ui.ExpenseScreen
import com.myworld.planet.ui.IntentScreen
import com.myworld.planet.ui.MemoryScreen
import com.myworld.planet.ui.ModelScreen
import com.myworld.planet.ui.PersonDetailScreen
import com.myworld.planet.ui.PersonEditorScreen
import com.myworld.planet.ui.PersonMemoriesScreen
import com.myworld.planet.ui.PlanetScreen
import com.myworld.planet.ui.ProfileScreen
import com.myworld.planet.ui.RecordScreen
import com.myworld.planet.ui.components.SpaceBackdrop
import com.myworld.planet.globe.GlobeWebViewProvider
import com.myworld.planet.ui.people.PeopleScreen
import com.myworld.planet.ui.theme.PlanetBlue
import com.myworld.planet.ui.theme.SpaceSurface
import com.myworld.planet.ui.theme.TextSecondary
import com.myworld.planet.ui.theme.TextTertiary

private sealed interface Overlay {
    data class Detail(val eventId: String) : Overlay
    data class PersonDetail(val personId: String) : Overlay
    data class PersonEditor(val personId: String?) : Overlay
    data class Contact(val personId: String) : Overlay
    data class PersonMemories(val personId: String) : Overlay
    data object Model : Overlay
    data object Expense : Overlay
}

private fun overlayKey(overlay: Overlay): String = when (overlay) {
    is Overlay.Detail -> "detail-${overlay.eventId}"
    is Overlay.PersonDetail -> "person-${overlay.personId}"
    is Overlay.PersonEditor -> "editor-${overlay.personId ?: "new"}"
    is Overlay.Contact -> "contact-${overlay.personId}"
    is Overlay.PersonMemories -> "memories-${overlay.personId}"
    Overlay.Model -> "model"
    Overlay.Expense -> "expense"
}

private data class TabItem(val label: String, val icon: ImageVector)

private val tabs = listOf(
    TabItem("星球", Icons.Filled.Star),
    TabItem("人脉", Icons.Filled.Favorite),
    TabItem("对话", Icons.Filled.Email),
    TabItem("记忆", Icons.Filled.DateRange),
    TabItem("记录", Icons.Filled.Add),
    TabItem("意图", Icons.Filled.CheckCircle),
    TabItem("我的", Icons.Filled.Person),
)

@Composable
fun MyWorldRoot(viewModel: AppViewModel = viewModel()) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var overlayStack by remember { mutableStateOf<List<Overlay>>(emptyList()) }
    var reselectTick by remember { mutableStateOf(0) }
    var reselectTab by remember { mutableStateOf(-1) }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // 地球 WebView 跨标签保留：切走只暂停渲染，切回不重新加载贴图。
    val globeProvider = remember { GlobeWebViewProvider(context, lifecycle) }
    DisposableEffect(globeProvider) {
        onDispose { globeProvider.destroy() }
    }
    val saveableStateHolder = rememberSaveableStateHolder()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    fun push(overlay: Overlay) {
        reselectTab = -1
        overlayStack = overlayStack + overlay
    }

    fun pop() {
        overlayStack = overlayStack.dropLast(1)
    }

    BackHandler(enabled = overlayStack.isNotEmpty()) { pop() }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (overlayStack.isEmpty()) {
                NavigationBar(
                    containerColor = SpaceSurface.copy(alpha = 0.97f),
                    tonalElevation = 0.dp,
                    modifier = Modifier.navigationBarsPadding(),
                ) {
                    tabs.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = {
                                if (selectedTab == index) {
                                    reselectTab = index
                                    reselectTick += 1
                                } else {
                                    selectedTab = index
                                    reselectTab = -1
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = PlanetBlue,
                                selectedTextColor = PlanetBlue,
                                indicatorColor = PlanetBlue.copy(alpha = 0.14f),
                                unselectedIconColor = TextTertiary,
                                unselectedTextColor = TextTertiary,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        SpaceBackdrop {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .then(if (overlayStack.isNotEmpty()) Modifier.navigationBarsPadding() else Modifier),
            ) {
                AnimatedContent(
                    targetState = overlayStack,
                    transitionSpec = {
                        val pushing = targetState.size > initialState.size
                        if (pushing) {
                            (slideInHorizontally(tween(240)) { it / 5 } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(180)) { -it / 10 } + fadeOut(tween(160)))
                        } else {
                            (slideInHorizontally(tween(220)) { -it / 8 } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(180)) { it / 6 } + fadeOut(tween(160)))
                        }
                    },
                    label = "overlay",
                ) { stack ->
                    val current = stack.lastOrNull()
                    if (current == null) {
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                            },
                            label = "tab",
                        ) { tab ->
                            saveableStateHolder.SaveableStateProvider("tab-$tab") {
                                when (tab) {
                                    0 -> PlanetScreen(
                                        viewModel = viewModel,
                                        onOpenDetail = { push(Overlay.Detail(it)) },
                                        onAddRecord = { selectedTab = 4 },
                                        onOpenModel = { push(Overlay.Model) },
                                        onOpenExpenses = { push(Overlay.Expense) },
                                        scrollToTopTick = if (reselectTab == 0) reselectTick else 0,
                                        globeProvider = globeProvider,
                                    )
                                    1 -> PeopleScreen(
                                        viewModel = viewModel,
                                        onOpenPerson = { push(Overlay.PersonDetail(it)) },
                                        onAddPerson = { push(Overlay.PersonEditor(null)) },
                                        onContact = { push(Overlay.Contact(it)) },
                                        onOpenMemories = { push(Overlay.PersonMemories(it)) },
                                    )
                                    2 -> ChatScreen(
                                        viewModel = viewModel,
                                        onOpenDetail = { push(Overlay.Detail(it)) },
                                        onOpenModel = { push(Overlay.Model) },
                                        scrollToTopTick = if (reselectTab == 2) reselectTick else 0,
                                    )
                                    3 -> MemoryScreen(
                                        viewModel = viewModel,
                                        onOpenDetail = { push(Overlay.Detail(it)) },
                                        onOpenExpenses = { push(Overlay.Expense) },
                                        scrollToTopTick = if (reselectTab == 3) reselectTick else 0,
                                    )
                                    4 -> RecordScreen(
                                        viewModel = viewModel,
                                        onOpenModel = { push(Overlay.Model) },
                                        onSaved = { eventId ->
                                            selectedTab = 3
                                            push(Overlay.Detail(eventId))
                                        },
                                        onViewOnPlanet = { placeName, latitude, longitude ->
                                            selectedTab = 0
                                            viewModel.requestGlobeFocus(placeName, latitude, longitude)
                                        },
                                    )
                                    5 -> IntentScreen(
                                        viewModel = viewModel,
                                        onOpenDetail = { push(Overlay.Detail(it)) },
                                        scrollToTopTick = if (reselectTab == 5) reselectTick else 0,
                                    )
                                    else -> ProfileScreen(
                                        viewModel = viewModel,
                                        onOpenModel = { push(Overlay.Model) },
                                    )
                                }
                            }
                        }
                    } else {
                        saveableStateHolder.SaveableStateProvider(
                            "overlay-${stack.size}-${overlayKey(current)}",
                        ) {
                            when (current) {
                                is Overlay.Detail -> DetailScreen(
                                    viewModel = viewModel,
                                    eventId = current.eventId,
                                    onBack = { pop() },
                                )
                                is Overlay.PersonDetail -> PersonDetailScreen(
                                    viewModel = viewModel,
                                    personId = current.personId,
                                    onBack = { pop() },
                                    onEdit = { push(Overlay.PersonEditor(current.personId)) },
                                    onOpenEvent = { push(Overlay.Detail(it)) },
                                    onContact = { push(Overlay.Contact(current.personId)) },
                                    onOpenPerson = { push(Overlay.PersonDetail(it)) },
                                    onOpenMemories = { push(Overlay.PersonMemories(current.personId)) },
                                )
                                is Overlay.PersonEditor -> PersonEditorScreen(
                                    viewModel = viewModel,
                                    personId = current.personId,
                                    onBack = { pop() },
                                    onSaved = { personId ->
                                        overlayStack = overlayStack.dropLast(1)
                                        if (overlayStack.none {
                                                it is Overlay.PersonDetail && it.personId == personId
                                            }
                                        ) {
                                            overlayStack = overlayStack + Overlay.PersonDetail(personId)
                                        }
                                    },
                                )
                                is Overlay.Contact -> ContactComposerScreen(
                                    viewModel = viewModel,
                                    personId = current.personId,
                                    onBack = { pop() },
                                    onLogged = { pop() },
                                )
                                is Overlay.PersonMemories -> PersonMemoriesScreen(
                                    viewModel = viewModel,
                                    personId = current.personId,
                                    onBack = { pop() },
                                    onOpenEvent = { push(Overlay.Detail(it)) },
                                )
                                Overlay.Model -> ModelScreen(
                                    viewModel = viewModel,
                                    onBack = { pop() },
                                )
                                Overlay.Expense -> ExpenseScreen(
                                    viewModel = viewModel,
                                    onBack = { pop() },
                                    onOpenDetail = { push(Overlay.Detail(it)) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (!viewModel.onboardingDone) {
        AlertDialog(
            onDismissRequest = { viewModel.completeOnboarding(false) },
            title = { Text("欢迎来到 MyWorld") },
            text = {
                Text(
                    "让散落的生活信息，长成属于自己的世界。\n\n" +
                        "你可以从空白开始，也可以先体验示例世界：示例记录都带有“示例”标记，" +
                        "不会混入真实统计，且可一键清除。\n\n" +
                        "所有图片与记录仅保存在本机；应用不申请网络权限，不会上传你的内容。",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.completeOnboarding(true) }) {
                    Text("体验示例世界")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.completeOnboarding(false) }) {
                    Text("从空白开始")
                }
            },
        )
    }
}
