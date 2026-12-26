package com.catdock.app.ui.tasks

import android.util.Log
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.data.ApiException
import com.catdock.app.data.AppRepository
import com.catdock.app.data.AuthExpiredException
import com.catdock.app.data.DownloadReq
import com.catdock.app.data.Task
import com.catdock.app.ui.ScreenModel
import com.catdock.app.ui.components.BadgeKind
import com.catdock.app.ui.components.CatActionSheet
import com.catdock.app.ui.components.CatAlertDialog
import com.catdock.app.ui.components.CatBottomSheet
import com.catdock.app.ui.components.CatCard
import com.catdock.app.ui.components.CatCell
import com.catdock.app.ui.components.CatStatusBadge
import com.catdock.app.ui.components.CatDivider
import com.catdock.app.ui.components.CatEmptyState
import com.catdock.app.ui.components.CatErrorState
import com.catdock.app.ui.components.CatFormArea
import com.catdock.app.ui.components.CatFormCell
import com.catdock.app.ui.components.CatGroup
import com.catdock.app.ui.components.CatGroupFooter
import com.catdock.app.ui.components.CatNavBar
import com.catdock.app.ui.components.CatPrimaryButton
import com.catdock.app.ui.components.CatProgress
import com.catdock.app.ui.components.CatSectionHeader
import com.catdock.app.ui.components.CatSheetAction
import com.catdock.app.ui.components.CatSkeleton
import com.catdock.app.ui.components.CatStatusText
import com.catdock.app.ui.components.CatTextAction
import com.catdock.app.ui.components.CatToast
import com.catdock.app.ui.components.CatToastHost
import com.catdock.app.ui.components.HealthDot
import com.catdock.app.ui.components.HealthState
import com.catdock.app.ui.components.catPressable
import com.catdock.app.ui.components.rememberCatToastState
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 任务页模型：4s 静默轮询 + 任务操作 + 新建任务 */
class TasksModel(private val repo: AppRepository) : ScreenModel() {

    private val _tasks = MutableStateFlow<List<Task>>(emptyList())
    val tasks: StateFlow<List<Task>> = _tasks

    // 初值 true：首个响应到达前显示骨架，之后不再由轮询打开（见 refresh）
    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading

    // 首次加载失败标记：展示错误占位 + 重试；轮询失败不置位，保留已有列表
    private val _loadError = MutableStateFlow(false)
    val loadError: StateFlow<Boolean> = _loadError

    private val _messages = MutableSharedFlow<CatToast>(extraBufferCapacity = 8)
    val messages: SharedFlow<CatToast> = _messages

    private val _authError = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val authError: SharedFlow<String> = _authError

    private var pollJob: Job? = null

    fun startPolling() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            while (isActive) {
                refresh()
                delay(4000)
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    suspend fun refresh() {
        val firstAttempt = _loading.value
        try {
            _tasks.value = repo.tasks()
            _loadError.value = false
        } catch (e: AuthExpiredException) {
            _authError.tryEmit(e.message ?: "登录已过期")
        } catch (e: Exception) {
            Log.w("CatdockNet", "tasks poll error: ${e.javaClass.simpleName}: ${e.message}")
            if (firstAttempt) _loadError.value = true
        } finally {
            if (firstAttempt) _loading.value = false
        }
    }

    /** 错误占位的重试入口：重新进入加载态后拉取一次 */
    fun retry() {
        _loading.value = true
        _loadError.value = false
        scope.launch { refresh() }
    }

    fun op(action: String, id: String) {
        scope.launch {
            try {
                val msg = when (action) {
                    "pause" -> repo.pauseTask(id)
                    "resume" -> repo.resumeTask(id)
                    "pin" -> repo.pinTask(id)
                    "delete" -> repo.deleteTask(id)
                    else -> "未知操作"
                }
                _messages.tryEmit(CatToast(msg))
                refresh()
            } catch (e: AuthExpiredException) {
                _authError.tryEmit(e.message ?: "登录已过期")
            } catch (e: ApiException) {
                _messages.tryEmit(CatToast(e.message ?: "操作失败", error = true))
            } catch (e: Exception) {
                _messages.tryEmit(CatToast("网络错误：${e.message ?: ""}", error = true))
            }
        }
    }

    fun submit(req: DownloadReq) {
        scope.launch {
            try {
                val resp = repo.download(req)
                val blocked = resp.blocked == true
                _messages.tryEmit(
                    CatToast(
                        if (blocked) "已被广告关键字拦截：${resp.keyword ?: ""}"
                        else resp.message ?: "已提交",
                        error = blocked,
                    ),
                )
                refresh()
            } catch (e: AuthExpiredException) {
                _authError.tryEmit(e.message ?: "登录已过期")
            } catch (e: ApiException) {
                _messages.tryEmit(CatToast(e.message ?: "提交失败", error = true))
            } catch (e: Exception) {
                _messages.tryEmit(CatToast("网络错误：${e.message ?: ""}", error = true))
            }
        }
    }
}

private val STATUS_LABEL = mapOf(
    "queued" to "排队中",
    "collecting" to "收集中",
    "running" to "下载中",
    "paused" to "已暂停",
    "done" to "已完成",
    "failed" to "失败",
)

@Composable
fun TasksScreen(
    vm: TasksModel,
    health: HealthState,
    onAuthExpired: (String) -> Unit,
    onOpenPlayer: (String) -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val tasks by vm.tasks.collectAsState()
    val loading by vm.loading.collectAsState()
    val loadError by vm.loadError.collectAsState()
    val clipboard = LocalClipboardManager.current
    val toast = rememberCatToastState()

    var newTaskOpen by remember { mutableStateOf(false) }
    var sheetTask by remember { mutableStateOf<Task?>(null) }
    var confirmTask by remember { mutableStateOf<Task?>(null) }

    DisposableEffect(Unit) {
        vm.startPolling()
        onDispose { vm.stopPolling() }
    }
    LaunchedEffect(Unit) {
        vm.messages.collect { toast.show(it) }
    }
    LaunchedEffect(vm.authError) {
        vm.authError.collect { onAuthExpired(it) }
    }

    fun copyInfo(task: Task) {
        clipboard.setText(AnnotatedString(task.outputFile ?: task.url ?: task.id))
        toast.show(CatToast("已复制"))
    }

    // 悬浮操作按钮：可拖动；靠近左右边缘时自动吸附，只留一小截在屏幕内
    val density = LocalDensity.current
    val fabSizePx = with(density) { 56.dp.toPx() }
    val fabMarginX = with(density) { spec.screenPadding.dp.toPx() }
    val fabMarginBottom = with(density) { 16.dp.toPx() }
    val snapEdgePx = with(density) { 48.dp.toPx() }
    // 吸附后露在屏幕内的宽度，只留一点点提示位置
    val snapVisiblePx = with(density) { 10.dp.toPx() }
    // 吸附隐藏时向屏幕内额外给出的可抓取区域（视觉上仍然只有一小截）
    val grabWidth = 44.dp
    // 小于这个位移视为轻点，不触发吸附
    val snapMovementPx = with(density) { 12.dp.toPx() }
    var pageSize by remember { mutableStateOf(IntSize.Zero) }
    var dragShift by remember { mutableStateOf(Offset.Zero) }
    var snapShift by remember { mutableStateOf(Offset.Zero) }
    var dragging by remember { mutableStateOf(false) }
    var dragDistance by remember { mutableStateOf(0f) }
    // -1 吸在左边、0 在页面内、1 吸在右边
    var snapSide by remember { mutableStateOf(0) }
    val fabShift by animateOffsetAsState(
        targetValue = if (dragging) dragShift else snapShift,
        animationSpec = if (dragging) snap() else tween(220),
    )
    // 未拖动时（右下角）按钮左上角的位置
    val restLeft = pageSize.width - fabMarginX - fabSizePx

    // 从隐藏状态完整露出来：吸在左边就回到左边距，吸在右边就回到原位
    fun revealFab(fromDrag: Boolean) {
        val targetLeft = if (snapSide < 0) fabMarginX else restLeft
        val target = Offset(targetLeft - restLeft, dragShift.y)
        dragShift = target
        snapShift = target
        // 拖动中不清除吸附侧标记，否则抓取区域会在手势中途被移除，拖动会中断
        if (!fromDrag) snapSide = 0
    }

    fun endFabDrag() {
        dragging = false
        val left = restLeft + dragShift.x
        // 轻点不算拖动（静止位置本身就在右边缘的吸附区内），
        // 只有真的拖动过，才在靠近左/右边缘时吸附隐藏
        val target: Offset
        val side: Int
        when {
            dragDistance < snapMovementPx -> {
                target = dragShift
                side = 0
            }

            left < snapEdgePx -> {
                target = Offset(snapVisiblePx - fabSizePx - restLeft, dragShift.y)
                side = -1
            }

            left + fabSizePx > pageSize.width - snapEdgePx -> {
                target = Offset(pageSize.width - snapVisiblePx - restLeft, dragShift.y)
                side = 1
            }

            else -> {
                target = dragShift
                side = 0
            }
        }
        dragShift = target
        snapShift = target
        snapSide = side
    }

    fun dragFabBy(delta: Offset) {
        dragDistance += abs(delta.x) + abs(delta.y)
        // 拖动时限制在页面内：水平留 screenPadding，垂直上下各 16dp
        val maxShiftX = (pageSize.width - fabSizePx - fabMarginX * 2).coerceAtLeast(0f)
        val maxShiftY = (pageSize.height - fabSizePx - fabMarginBottom * 2).coerceAtLeast(0f)
        dragShift = Offset(
            (dragShift.x + delta.x).coerceIn(-maxShiftX, 0f),
            (dragShift.y + delta.y).coerceIn(-maxShiftY, 0f),
        )
    }

    Box(Modifier.fillMaxSize().onSizeChanged { pageSize = it }) {
        Column(Modifier.fillMaxSize()) {
            CatNavBar(
                title = "下载",
                leading = { HealthDot(health) },
            )

            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading -> CatSkeleton(
                        rows = 6,
                        modifier = Modifier.padding(top = spec.groupGap.dp),
                    )

                    loadError -> Box(
                        Modifier.fillMaxSize().padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CatErrorState(
                            icon = Icons.Filled.Warning,
                            text = "任务加载失败",
                            hint = "请检查服务器连接后重试",
                            onRetry = vm::retry,
                        )
                    }

                    tasks.isEmpty() -> Box(
                        Modifier.fillMaxSize().padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CatEmptyState(
                            icon = Icons.Filled.Download,
                            text = "暂无任务",
                            hint = "点右下角按钮新建下载任务",
                        )
                    }

                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = spec.screenPadding.dp,
                            end = spec.screenPadding.dp,
                            top = 4.dp,
                            bottom = 12.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(spec.cardGap.dp),
                    ) {
                        itemsIndexed(tasks, key = { _, t -> t.id }) { _, task ->
                            CatCard(
                                onClick = { sheetTask = task },
                                onLongClick = { sheetTask = task },
                            ) {
                                TaskRow(task = task)
                            }
                        }
                    }
                }
            }
        }
        FloatingActionButton(
            onClick = {
                // 未隐藏：单击直接打开面板；吸边隐藏：第一下先把按钮完整滑出，再点一次才打开
                if (snapSide == 0) newTaskOpen = true else revealFab(fromDrag = false)
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = spec.screenPadding.dp, bottom = 16.dp)
                .offset { IntOffset(fabShift.x.roundToInt(), fabShift.y.roundToInt()) }
                .pointerInput(pageSize) {
                    detectDragGestures(
                        onDragStart = {
                            dragging = true
                            dragDistance = 0f
                            // 隐藏状态抓起来时先完整露出来，再跟手拖动
                            if (snapSide != 0) revealFab(fromDrag = true)
                        },
                        onDragCancel = { dragging = false },
                        onDragEnd = { endFabDrag() },
                        onDrag = { change, drag ->
                            change.consume()
                            dragFabBy(drag)
                        },
                    )
                },
            containerColor = p.primary,
            contentColor = p.onPrimary,
            shape = CircleShape,
        ) {
            Icon(Icons.Filled.Add, contentDescription = "新建下载任务")
        }
        // 隐藏时视觉只留一小截，但可点击/抓取范围向屏幕内多给一块：
        // 单击先把按钮完整滑出（再点一次打开面板），拖动则先弹出再跟手
        if (snapSide != 0) {
            Box(
                Modifier
                    .align(if (snapSide < 0) Alignment.BottomStart else Alignment.BottomEnd)
                    .offset { IntOffset(0, fabShift.y.roundToInt()) }
                    .padding(
                        start = if (snapSide < 0) with(density) { snapVisiblePx.toDp() } else 0.dp,
                        end = if (snapSide > 0) with(density) { snapVisiblePx.toDp() } else 0.dp,
                        bottom = 16.dp,
                    )
                    .size(width = grabWidth, height = 56.dp)
                    .pointerInput(pageSize, snapSide) {
                        detectDragGestures(
                            onDragStart = {
                                dragging = true
                                dragDistance = 0f
                                revealFab(fromDrag = true)
                            },
                            onDragCancel = { dragging = false },
                            onDragEnd = { endFabDrag() },
                            onDrag = { change, drag ->
                                change.consume()
                                dragFabBy(drag)
                            },
                        )
                    }
                    .pointerInput(snapSide) {
                        detectTapGestures(
                            onTap = { revealFab(fromDrag = false) },
                        )
                    },
            )
        }
        CatToastHost(toast)
    }

    sheetTask?.let { task ->
        val actions = buildList {
            if (task.status == "running" || task.status == "paused") {
                add(CatSheetAction("预览播放") {
                    sheetTask = null
                    onOpenPlayer(task.id)
                })
            }
            when (task.status) {
                "running", "collecting" -> add(CatSheetAction("暂停下载") {
                    sheetTask = null
                    vm.op("pause", task.id)
                })

                "paused" -> add(CatSheetAction("恢复下载") {
                    sheetTask = null
                    vm.op("resume", task.id)
                })

                "queued" -> add(CatSheetAction("置顶") {
                    sheetTask = null
                    vm.op("pin", task.id)
                })
            }
            add(CatSheetAction("删除任务", danger = true) {
                sheetTask = null
                confirmTask = task
            })
        }
        CatActionSheet(
            onDismiss = { sheetTask = null },
            title = task.saveName ?: task.id,
            subtitle = task.outputFile ?: task.url,
            onSubtitleClick = { copyInfo(task) },
            actions = actions,
        )
    }

    confirmTask?.let { task ->
        CatAlertDialog(
            title = "删除任务？",
            message = "任务记录和下载进度会一并从服务器上移除，已下载的文件不会被删。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                confirmTask = null
                vm.op("delete", task.id)
            },
            onDismiss = { confirmTask = null },
        )
    }

    if (newTaskOpen) {
        NewTaskSheet(
            onDismiss = { newTaskOpen = false },
            onSubmit = { req ->
                newTaskOpen = false
                vm.submit(req)
            },
        )
    }
}

/** 任务卡内容：标题 + 状态徽章，次行信息，可选圆角进度条；点击/长按由 CatCard 承接 */
@Composable
private fun TaskRow(task: Task) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val statusText = if (task.status == "running" && task.stage == "muxing") {
        "合成中"
    } else {
        STATUS_LABEL[task.status] ?: task.status
    }
    val badgeKind = when (task.status) {
        "running" -> BadgeKind.PRIMARY
        "collecting" -> BadgeKind.WARNING
        "failed" -> BadgeKind.DANGER
        "done" -> BadgeKind.SUCCESS
        else -> BadgeKind.NEUTRAL
    }
    val percent = task.progress.toInt()
    val second = when (task.status) {
        "running" -> if (task.stage == "muxing") "$percent% · 合成中" else buildString {
            append("$percent%")
            task.segments?.let { if (it.total > 0) append(" · ${it.done}/${it.total} 分段") }
        }

        "paused" -> "$percent% · 已暂停"
        "queued" -> task.queuePos?.let { "排队中 · 第 $it 位" } ?: "排队中"
        "done" -> "已完成 · ${task.outputFormat ?: "mp4"}"
        "failed" -> if (task.retryCount > 0) "失败 · 已重试 ${task.retryCount} 次" else "失败"
        "collecting" -> "解析分片链接中"
        else -> statusText
    }
    val showProgress = task.status == "running" || task.status == "paused"

    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = spec.rowHeightDouble.dp)
            .padding(horizontal = spec.rowPadding.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                task.saveName ?: task.id,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(10.dp))
            CatStatusBadge(
                text = statusText,
                kind = badgeKind,
                dot = task.status == "collecting",
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            second,
            fontSize = 13.sp,
            color = if (task.status == "failed") p.danger else p.text2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showProgress) {
            Spacer(Modifier.height(10.dp))
            CatProgress(fraction = (task.progress.toFloat() / 100f).coerceIn(0f, 1f))
        }
    }
}

/** 新建任务：底部大面板（约 72% 屏高） */
@Composable
private fun NewTaskSheet(onDismiss: () -> Unit, onSubmit: (DownloadReq) -> Unit) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val clipboard = LocalClipboardManager.current
    var url by remember { mutableStateOf("") }
    var saveName by remember { mutableStateOf("") }
    var format by remember { mutableStateOf("mp4") }
    var referer by remember { mutableStateOf("") }
    var cookie by remember { mutableStateOf("") }
    var userAgent by remember { mutableStateOf("") }
    var clipboardHint by remember { mutableStateOf(false) }

    // 读剪贴板链接但只填不提交
    LaunchedEffect(Unit) {
        if (url.isBlank()) {
            val text = clipboard.getText()?.text?.trim().orEmpty()
            if (text.startsWith("http")) {
                url = text
                clipboardHint = true
            }
        }
    }

    CatBottomSheet(onDismiss = onDismiss, heightFraction = 0.72f, scrollable = false) {
        Text(
            "新建下载任务",
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp),
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = p.text,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spec.groupGap.dp),
        ) {
            CatSectionHeader("链接")
            CatGroup {
                CatFormArea(
                    label = "视频链接（m3u8 或直链）",
                    value = url,
                    onValueChange = { url = it },
                    placeholder = "http://…",
                )
            }
            if (clipboardHint) CatGroupFooter("已读取剪贴板链接")

            CatSectionHeader("保存")
            CatGroup {
                CatFormCell(
                    label = "文件名",
                    value = saveName,
                    onValueChange = { saveName = it },
                    placeholder = "可选，默认取链接标题",
                )
                CatDivider()
                CatCell(
                    title = "输出格式",
                    onClick = { format = if (format == "mp4") "mkv" else "mp4" },
                    trailing = {
                        CatTextAction(text = format.uppercase(), onClick = {
                            format = if (format == "mp4") "mkv" else "mp4"
                        })
                    },
                )
            }

            CatSectionHeader("高级选项")
            CatGroup {
                CatFormCell("Referer", referer, { referer = it }, placeholder = "可选")
                CatDivider()
                CatFormCell("Cookie", cookie, { cookie = it }, placeholder = "可选")
                CatDivider()
                CatFormCell("UA", userAgent, { userAgent = it }, placeholder = "可选")
            }
            Spacer(Modifier.height(8.dp))
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = spec.screenPadding.dp, vertical = 12.dp)) {
            CatPrimaryButton(
                text = "开始下载",
                enabled = url.isNotBlank(),
                onClick = {
                    onSubmit(
                        DownloadReq(
                            url = url.trim(),
                            saveName = saveName.trim().ifEmpty { null },
                            referer = referer.trim().ifEmpty { null },
                            cookie = cookie.trim().ifEmpty { null },
                            userAgent = userAgent.trim().ifEmpty { null },
                            format = format,
                        ),
                    )
                },
            )
        }
    }
}
