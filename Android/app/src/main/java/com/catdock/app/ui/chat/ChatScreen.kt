package com.catdock.app.ui.chat

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.data.ApiException
import com.catdock.app.data.AppRepository
import com.catdock.app.data.AuthExpiredException
import com.catdock.app.data.ChatMessage
import com.catdock.app.ui.ScreenModel
import com.catdock.app.ui.components.CatActionSheet
import com.catdock.app.ui.components.CatAlertDialog
import com.catdock.app.ui.components.CatEmptyState
import com.catdock.app.ui.components.CatNavAction
import com.catdock.app.ui.components.CatNavBar
import com.catdock.app.ui.components.CatSheetAction
import com.catdock.app.ui.components.CatTextAction
import com.catdock.app.ui.components.CatToast
import com.catdock.app.ui.components.CatToastHost
import com.catdock.app.ui.components.rememberCatToastState
import com.catdock.app.ui.shareTextFile
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 聊天室模型：固定节拍轮询（对齐网页端 setInterval + 防重入） */
class ChatModel(
    private val repo: AppRepository,
    val selfUser: String,
) : ScreenModel() {

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages

    private val _latestId = MutableStateFlow(0L)
    val latestId: StateFlow<Long> = _latestId

    private val _toasts = MutableSharedFlow<CatToast>(extraBufferCapacity = 8)
    val toasts: SharedFlow<CatToast> = _toasts

    private val _authError = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val authError: SharedFlow<String> = _authError

    private var inFlight = false
    private var started = false

    /** 按 id 去重后追加：同一条被重复投递时，LazyColumn 的重复 key 会直接崩掉进程 */
    private fun merge(incoming: List<ChatMessage>) {
        if (incoming.isEmpty()) return
        val seen = _messages.value.mapTo(HashSet(incoming.size)) { it.id }
        val fresh = incoming.filterNot { it.id in seen }
        if (fresh.isNotEmpty()) _messages.value = _messages.value + fresh
    }

    fun start() {
        if (started) return
        started = true
        scope.launch {
            while (isActive) {
                if (!inFlight) {
                    inFlight = true
                    try {
                        val data = repo.chatAfter(_latestId.value)
                        merge(data.messages)
                        data.lastId.takeIf { it > _latestId.value }?.let { _latestId.value = it }
                    } catch (e: AuthExpiredException) {
                        _authError.tryEmit(e.message ?: "登录已过期")
                    } catch (e: Exception) {
                        Log.w("CatdockNet", "chat poll error: ${e.javaClass.simpleName}: ${e.message}")
                    } finally {
                        inFlight = false
                    }
                }
                delay(5000)
            }
        }
    }

    fun send(text: String, onSent: () -> Unit = {}) {
        val msg = text.trim()
        if (msg.isEmpty() || msg.length > 500) {
            _toasts.tryEmit(
                CatToast(
                    if (msg.length > 500) "消息过长（最多 500 字）" else "消息不能为空",
                    error = true,
                ),
            )
            return
        }
        scope.launch {
            try {
                val item = repo.sendChat(msg)
                // 不抬高轮询水位：服务端 id 单调递增，用自己消息的 id 抬高后，
                // 轮询尚未拉到、id 更小的他人消息会被永久跳过。
                merge(listOf(item))
                onSent()
            } catch (e: AuthExpiredException) {
                _authError.tryEmit(e.message ?: "登录已过期")
            } catch (e: ApiException) {
                _toasts.tryEmit(CatToast(e.message ?: "发送失败", error = true))
            } catch (e: Exception) {
                _toasts.tryEmit(CatToast("网络错误：${e.message ?: ""}", error = true))
            }
        }
    }

    /** 清除本账号聊天水位：服务端存档不删，其他用户不受影响 */
    fun clear() {
        scope.launch {
            try {
                val resp = repo.clearChat()
                _latestId.value = resp.clearedId
                _messages.value = emptyList()
                _toasts.tryEmit(CatToast("已清除聊天记录"))
            } catch (e: AuthExpiredException) {
                _authError.tryEmit(e.message ?: "登录已过期")
            } catch (e: ApiException) {
                _toasts.tryEmit(CatToast(e.message ?: "清除失败", error = true))
            } catch (e: Exception) {
                _toasts.tryEmit(CatToast("网络错误：${e.message ?: ""}", error = true))
            }
        }
    }

    /** 导出近 7 天记录，回调交给系统分享面板 */
    fun export(onText: (ByteArray) -> Unit) {
        scope.launch {
            try {
                onText(repo.chatExport())
                _toasts.tryEmit(CatToast("已生成聊天记录文件"))
            } catch (e: AuthExpiredException) {
                _authError.tryEmit(e.message ?: "登录已过期")
            } catch (e: Exception) {
                _toasts.tryEmit(CatToast(e.message ?: "导出失败", error = true))
            }
        }
    }
}

@Composable
fun ChatScreen(
    vm: ChatModel,
    onAuthExpired: (String) -> Unit,
    onSeen: (Long) -> Unit,
) {
    val context = LocalContext.current
    val p = LocalPalette.current
    val msgs by vm.messages.collectAsState()
    val latestId by vm.latestId.collectAsState()
    var input by remember { mutableStateOf("") }
    var sheetOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val toast = rememberCatToastState()

    DisposableEffect(Unit) {
        vm.start()
        onDispose { }
    }
    LaunchedEffect(Unit) {
        vm.toasts.collect { toast.show(it) }
    }
    LaunchedEffect(vm.authError) {
        vm.authError.collect { onAuthExpired(it) }
    }
    // 打开聊天即视为已读（网页端 chatSeen_<user> 水位）
    LaunchedEffect(latestId) { if (latestId > 0) onSeen(latestId) }
    LaunchedEffect(msgs.size) {
        if (msgs.isEmpty()) return@LaunchedEffect
        // 用户上翻回看历史时不强行拽回底部；仅在接近底部时跟随新消息
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        if (lastVisible >= msgs.size - 2) {
            listState.animateScrollToItem(msgs.size - 1)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            CatNavBar(
                title = "聊天",
                center = true,
                actions = {
                    CatNavAction(
                        Icons.Filled.MoreHoriz,
                        onClick = { sheetOpen = true },
                        contentDescription = "聊天操作",
                    )
                },
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (msgs.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                        CatEmptyState(
                            icon = Icons.AutoMirrored.Filled.Chat,
                            text = "暂无消息",
                            hint = "在下方输入，发送后 5 秒内同步到网页端",
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(msgs, key = { _, m -> m.id }) { index, m ->
                            ChatRow(m, mine = m.user == vm.selfUser, prev = msgs.getOrNull(index - 1))
                        }
                    }
                }
            }
            ChatInputBar(
                value = input,
                onValueChange = { if (it.length <= 500) input = it },
                onSend = { vm.send(input) { input = "" } },
            )
        }
        CatToastHost(toast)
    }

    if (sheetOpen) {
        CatActionSheet(
            onDismiss = { sheetOpen = false },
            actions = listOf(
                CatSheetAction("导出聊天记录") {
                    sheetOpen = false
                    vm.export { bytes -> shareTextFile(context, bytes, "catdock_chat.txt") }
                },
                CatSheetAction("清除聊天记录", danger = true) {
                    sheetOpen = false
                    confirmClear = true
                },
            ),
        )
    }

    if (confirmClear) {
        CatAlertDialog(
            title = "清除聊天记录？",
            message = "只清除当前账号的聊天记录，其他账号不受影响。",
            confirmText = "清除",
            danger = true,
            onConfirm = {
                confirmClear = false
                vm.clear()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

/** 微信式消息行：自己的靠右、他人的靠左，跨天插日期 */
@Composable
private fun ChatRow(m: ChatMessage, mine: Boolean, prev: ChatMessage?) {
    val p = LocalPalette.current
    val day = m.time.take(10)
    if (prev == null || prev.time.take(10) != day) {
        Text(
            day,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 12.sp,
            color = p.text3,
            textAlign = TextAlign.Center,
        )
    }
    val newGroup = prev == null || prev.user != m.user || prev.time.take(10) != day
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
    ) {
        Column(
            horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 300.dp),
        ) {
            if (newGroup) {
                Text(
                    "${m.user} · ${m.time.take(16)}",
                    modifier = Modifier.padding(bottom = 4.dp),
                    fontSize = 12.sp,
                    color = p.text3,
                )
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (mine) p.bubbleSelf else p.bubbleOther)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    m.msg,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    color = if (mine) p.onPrimary else p.text,
                )
            }
        }
    }
}

/** 聊天输入条：白底 + 顶部发丝线，输入 36dp，右侧「发送」文字 */
@Composable
private fun ChatInputBar(value: String, onValueChange: (String) -> Unit, onSend: () -> Unit) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    Column(Modifier.fillMaxWidth().background(p.surface).imePadding()) {
        Box(Modifier.fillMaxWidth().height(spec.hairline.dp).background(p.hairline))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(p.bg)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 16.sp, color = p.text),
                    cursorBrush = SolidColor(p.primary),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.isEmpty()) {
                                Text("说点什么…", fontSize = 14.sp, color = p.text3, maxLines = 1)
                            }
                            inner()
                        }
                    },
                )
            }
            CatTextAction(text = "发送", enabled = value.isNotBlank(), onClick = onSend)
        }
    }
}
