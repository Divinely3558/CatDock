package com.catdock.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.catdock.app.data.AppRepository
import com.catdock.app.data.ReleaseSource
import com.catdock.app.data.Session
import com.catdock.app.data.SessionStore
import com.catdock.app.data.UpdateChecker
import com.catdock.app.data.UpdateResult
import com.catdock.app.ui.ScreenModel
import com.catdock.app.ui.chat.ChatModel
import com.catdock.app.ui.chat.ChatScreen
import com.catdock.app.ui.components.CatTab
import com.catdock.app.ui.components.CatTabBar
import com.catdock.app.ui.components.HealthState
import com.catdock.app.ui.components.rememberSystemNavBarBottom
import com.catdock.app.ui.ops.OpsScreen
import com.catdock.app.ui.profile.ProfileScreen
import com.catdock.app.ui.profile.ReleaseNotesDialog
import com.catdock.app.ui.profile.UpdateDownloadDialog
import com.catdock.app.ui.rememberScreenModel
import com.catdock.app.ui.tasks.TasksModel
import com.catdock.app.ui.tasks.TasksScreen
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 顶栏状态灯模型：10s 健康检查（对齐网页 /health 节拍）。
 */
class HealthModel(private val repo: AppRepository) : ScreenModel() {
    private val _state = MutableStateFlow(HealthState.CHECKING)
    val state: StateFlow<HealthState> = _state

    init {
        scope.launch {
            while (isActive) {
                _state.value = runCatching {
                    if (repo.healthOk()) HealthState.OK else HealthState.BAD
                }.getOrDefault(HealthState.BAD)
                delay(10_000)
            }
        }
    }
}

/**
 * 主界面壳：悬浮胶囊标签栏 + 当前页。
 *   下载用户 = 任务 / 聊天 / 我的
 *   管理员   = 运维 / 聊天 / 我的
 * 状态模型按账号 keying：切号即销毁重建，旧账号轮询随之停止。
 *
 * 页面保活：用 [rememberSaveableStateHolder] 按 Tab key 保存离开页面的
 * rememberSaveable / 可保存滚动状态，切回时恢复滚动位置与临时状态；
 * 轮询模型在壳层持有，切 Tab 不中断。
 * 导航弹线动画仅在点击 Tab 时播放（见 CatTabBar），切号重置属于外部切换，直接落点。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(
    repository: AppRepository,
    sessionStore: SessionStore,
    session: Session,
    onAuthExpired: (String) -> Unit,
    onOpenPlayer: (String) -> Unit,
    onAddAccount: () -> Unit,
    onSwitchAuthFailed: () -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val tabs = if (session.isAdmin) {
        listOf(
            CatTab("运维", Icons.Filled.Tune),
            CatTab("聊天", Icons.AutoMirrored.Filled.Chat),
            CatTab("我的", Icons.Filled.Person),
        )
    } else {
        listOf(
            CatTab("任务", Icons.Filled.Download),
            CatTab("聊天", Icons.AutoMirrored.Filled.Chat),
            CatTab("我的", Icons.Filled.Person),
        )
    }
    val keys = if (session.isAdmin) listOf("ops", "chat", "me") else listOf("tasks", "chat", "me")

    val uiScope = rememberCoroutineScope()
    // 切号后回到第一个 Tab；tab 本身可保存，进程重建不丢
    var tab by rememberSaveable(session.accountKey) { mutableIntStateOf(0) }

    // 状态提升到主界面级别：切 Tab 不丢状态、轮询不断连；聊天对齐网页——打开 App 即持续轮询
    val tasksVm = rememberScreenModel(session.accountKey) { TasksModel(repository) }
    val chatVm = rememberScreenModel(session.accountKey) { ChatModel(repository, session.username) }
    val healthVm = rememberScreenModel(session.accountKey) { HealthModel(repository) }

    val health by healthVm.state.collectAsState()
    LaunchedEffect(chatVm) { chatVm.start() }
    val chatLast by chatVm.latestId.collectAsState()
    var chatSeen by remember(session.accountKey) { mutableStateOf(0L) }
    LaunchedEffect(session.accountKey) {
        chatSeen = sessionStore.chatSeenFor(session.accountKey)
    }

    // 启动自动更新检查：全局开关开启且不在「我的」页（避免与关于弹窗叠加）时才弹
    val updateChecker = remember { UpdateChecker() }
    var releaseNotesSources by remember { mutableStateOf<List<ReleaseSource>?>(null) }
    var releaseDownloadSources by remember { mutableStateOf<List<ReleaseSource>?>(null) }
    LaunchedEffect(session.accountKey) {
        val settings = sessionStore.settings.first()
        if (!settings.updatePromptEnabled) return@LaunchedEffect
        val result = updateChecker.check()
        // 直接展示更新说明弹窗，不再先弹「发现新版本」提示
        if (result is UpdateResult.Available && tab != 2) {
            val newest = UpdateChecker.normalizeTag(result.sources.first().tagName)
            // 用户已「忽略该版本」时启动不再打扰，手动检查仍可看到
            if (newest != settings.ignoredUpdateVersion) {
                releaseNotesSources = result.sources
            }
        }
    }

    val imeVisible = WindowInsets.isImeVisible
    val navBottom = rememberSystemNavBarBottom()
    // 悬浮导航占用的底部高度：系统安全区 + 胶囊高度（药丸高亮在胶囊内部）
    val tabClearance = navBottom + spec.tabHeight.dp

    Box(Modifier.fillMaxSize().background(p.bg)) {
        // 内容区底部让出悬浮胶囊；键盘弹起时胶囊隐藏，输入栏自行 imePadding
        Column(
            Modifier
                .fillMaxSize()
                .padding(bottom = if (imeVisible) 0.dp else tabClearance),
        ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                val stateHolder = rememberSaveableStateHolder()
                stateHolder.SaveableStateProvider(keys[tab]) {
                    when (keys[tab]) {
                        "tasks" -> TasksScreen(tasksVm, health, onAuthExpired, onOpenPlayer)
                        "ops" -> OpsScreen(repository, session, onAuthExpired)
                        "chat" -> ChatScreen(chatVm, onAuthExpired) { id ->
                            chatSeen = id
                            uiScope.launch { sessionStore.markChatSeen(session.accountKey, id) }
                        }
                        else -> ProfileScreen(
                            repository,
                            sessionStore,
                            session,
                            onAuthExpired,
                            onAddAccount,
                            onSwitchAuthFailed,
                        )
                    }
                }
            }
        }

        if (!imeVisible) {
            CatTabBar(
                tabs = tabs,
                selected = tab,
                onSelect = { tab = it },
                dotIndices = if (chatLast > chatSeen) setOf(1) else emptySet(),
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        releaseNotesSources?.let { sources ->
            ReleaseNotesDialog(
                sources = sources,
                dismissLabel = "忽略该版本",
                onDownload = {
                    releaseDownloadSources = sources
                    releaseNotesSources = null
                },
                onDismiss = {
                    releaseNotesSources = null
                    // 记住该版本：下次启动不再自动弹，其他新版本仍会提示
                    val version = sources.firstOrNull()?.tagName?.let { UpdateChecker.normalizeTag(it) }
                    uiScope.launch { sessionStore.setIgnoredUpdateVersion(version) }
                },
            )
        }

        releaseDownloadSources?.let { sources ->
            UpdateDownloadDialog(
                sources = sources,
                onDismiss = { releaseDownloadSources = null },
            )
        }
    }
}
