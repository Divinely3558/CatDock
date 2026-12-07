package com.catdock.app.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.catdock.app.data.AppRepository
import com.catdock.app.data.Session
import com.catdock.app.data.SessionStore
import com.catdock.app.ui.ScreenModel
import com.catdock.app.ui.chat.ChatModel
import com.catdock.app.ui.chat.ChatScreen
import com.catdock.app.ui.components.CatTab
import com.catdock.app.ui.components.CatTabBar
import com.catdock.app.ui.components.HealthState
import com.catdock.app.ui.ops.OpsScreen
import com.catdock.app.ui.profile.ProfileScreen
import com.catdock.app.ui.rememberScreenModel
import com.catdock.app.ui.tasks.TasksModel
import com.catdock.app.ui.tasks.TasksScreen
import com.catdock.app.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
 * 主界面壳：标签栏 + 当前页。
 *   下载用户 = 任务 / 聊天 / 我的
 *   管理员   = 运维 / 聊天 / 我的
 * 状态模型按账号 keying：切号即销毁重建，旧账号轮询随之停止。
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
) {
    val p = LocalPalette.current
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
    var tab by remember(session.accountKey) { mutableIntStateOf(0) }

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

    Column(Modifier.fillMaxSize().background(p.bg)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (keys[tab]) {
                "tasks" -> TasksScreen(tasksVm, health, onAuthExpired, onOpenPlayer)
                "ops" -> OpsScreen(repository, session, onAuthExpired)
                "chat" -> ChatScreen(chatVm, onAuthExpired) { id ->
                    chatSeen = id
                    uiScope.launch { sessionStore.markChatSeen(session.accountKey, id) }
                }
                else -> ProfileScreen(repository, sessionStore, session, onAuthExpired, onAddAccount)
            }
        }
        if (!WindowInsets.isImeVisible) {
            CatTabBar(
                tabs = tabs,
                selected = tab,
                onSelect = { tab = it },
                dotIndices = if (chatLast > chatSeen) setOf(1) else emptySet(),
            )
        }
    }
}
