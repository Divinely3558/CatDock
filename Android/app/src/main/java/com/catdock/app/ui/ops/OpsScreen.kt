package com.catdock.app.ui.ops

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.data.AdminUser
import com.catdock.app.data.ApiException
import com.catdock.app.data.AppRepository
import com.catdock.app.data.AuthExpiredException
import com.catdock.app.data.BanEntry
import com.catdock.app.data.Session
import com.catdock.app.ui.ScreenModel
import com.catdock.app.ui.components.CatActionSheet
import com.catdock.app.ui.components.CatAlertDialog
import com.catdock.app.ui.components.CatCard
import com.catdock.app.ui.components.CatCell
import com.catdock.app.ui.components.CatDialog
import com.catdock.app.ui.components.CatDialogActions
import com.catdock.app.ui.components.CatDivider
import com.catdock.app.ui.components.CatDot
import com.catdock.app.ui.components.CatFormCell
import com.catdock.app.ui.components.CatGroup
import com.catdock.app.ui.components.CatGroupFooter
import com.catdock.app.ui.components.CatNavAction
import com.catdock.app.ui.components.CatNavBar
import com.catdock.app.ui.components.CatPrimaryButton
import com.catdock.app.ui.components.CatSectionHeader
import com.catdock.app.ui.components.CatSheetAction
import com.catdock.app.ui.components.CatStatusText
import com.catdock.app.ui.components.CatSwitch
import com.catdock.app.ui.components.CatTextAction
import com.catdock.app.ui.components.catNumeric
import com.catdock.app.ui.components.catPressable
import com.catdock.app.ui.filters.FiltersEditor
import com.catdock.app.ui.rememberScreenModel
import com.catdock.app.ui.shareTextFile
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import com.catdock.app.ui.theme.catControlShape
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 运维页状态：对齐网页 admin.html 的五张卡——用户 / IP 封禁 / AUTH_KEY / 过滤 / 日志导出。
 */
class OpsModel(private val repo: AppRepository) : ScreenModel() {

    private val _users = MutableStateFlow<List<AdminUser>>(emptyList())
    val users: StateFlow<List<AdminUser>> = _users
    private val _bans = MutableStateFlow<List<BanEntry>>(emptyList())
    val bans: StateFlow<List<BanEntry>> = _bans
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice
    private val _authEvent = MutableStateFlow<String?>(null)
    val authEvent: StateFlow<String?> = _authEvent

    init {
        loadUsers()
        loadBans()
    }

    fun clearError() { _error.value = null }
    fun clearAuth() { _authEvent.value = null }

    fun loadUsers() {
        scope.launch {
            _notice.value = null
            try {
                _users.value = repo.adminUsers()
                _error.value = null
            } catch (e: Exception) {
                handle(e)
            }
        }
    }

    fun loadBans() {
        scope.launch {
            _notice.value = null
            try {
                _bans.value = repo.adminBans()
                _error.value = null
            } catch (e: Exception) {
                handle(e)
            }
        }
    }

    fun addUser(username: String, password: String, role: String) =
        mutate("用户", reload = ::loadUsers) { repo.adminAddUser(username, password, role) }

    fun deleteUser(username: String) =
        mutate("删除", reload = ::loadUsers) { repo.adminDeleteUser(username) }

    fun setPassword(username: String, newPassword: String) =
        mutate("改密", reload = ::loadUsers) { repo.adminUserPassword(username, newPassword) }

    fun banUser(username: String) =
        mutate("禁用", reload = ::loadUsers) { repo.adminBanUser(username) }

    fun unbanUser(username: String) =
        mutate("解禁", reload = ::loadUsers) { repo.adminUnbanUser(username) }

    fun banIp(ip: String) =
        mutate("封禁", reload = ::loadBans) { repo.adminBanIp(ip) }

    fun unbanIp(ip: String) =
        mutate("解封", reload = ::loadBans) { repo.adminUnbanIp(ip) }

    /** 全员下线：成功后本会话令牌即失效，走 authEvent 回登录页（对应网页 backToLogin） */
    fun setAuthKey(newKey: String) {
        _error.value = null
        scope.launch {
            try {
                _authEvent.value = repo.setAuthKey(newKey) + "，请重新登录"
            } catch (e: AuthExpiredException) {
                _authEvent.value = e.message ?: "登录已过期"
            } catch (e: Exception) {
                _error.value = e.message ?: "保存失败"
            }
        }
    }

    fun exportLogs(start: String, end: String, onBytes: (ByteArray) -> Unit) {
        _error.value = null
        scope.launch {
            try {
                onBytes(repo.logsExport(start, end))
            } catch (e: AuthExpiredException) {
                _authEvent.value = e.message ?: "登录已过期"
            } catch (e: Exception) {
                _error.value = e.message ?: "导出失败"
            }
        }
    }

    private fun mutate(label: String, reload: () -> Unit, block: suspend () -> String) {
        _error.value = null
        _notice.value = null
        scope.launch {
            try {
                _notice.value = block()
                reload()
            } catch (e: AuthExpiredException) {
                _authEvent.value = e.message ?: "登录已过期"
            } catch (e: ApiException) {
                _error.value = e.message ?: "${label}失败"
            } catch (e: Exception) {
                _error.value = e.message ?: "${label}失败"
            }
        }
    }

    private fun handle(e: Throwable) {
        when (e) {
            is AuthExpiredException -> _authEvent.value = e.message ?: "登录已过期"
            else -> _error.value = e.message ?: "加载失败"
        }
    }
}

private enum class OpsSection(val label: String) {
    USERS("用户管理"), BANS("IP 封禁"), KEY("服务器配置"), FILTERS("过滤规则"), LOGS("日志导出")
}

@Composable
fun OpsScreen(repository: AppRepository, session: Session, onAuthExpired: (String) -> Unit) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val context = LocalContext.current
    val model = rememberScreenModel(session.accountKey) { OpsModel(repository) }

    val users by model.users.collectAsState()
    val bans by model.bans.collectAsState()
    val error by model.error.collectAsState()
    val notice by model.notice.collectAsState()
    val auth by model.authEvent.collectAsState()

    var section by remember(session.accountKey) { mutableStateOf<OpsSection?>(null) }
    var addOpen by remember { mutableStateOf(false) }
    var banOpen by remember { mutableStateOf(false) }
    var sheetUser by remember { mutableStateOf<AdminUser?>(null) }
    var pwdFor by remember { mutableStateOf<String?>(null) }
    var confirmDeleteUser by remember { mutableStateOf<AdminUser?>(null) }
    var sheetBan by remember { mutableStateOf<BanEntry?>(null) }
    var confirmUnban by remember { mutableStateOf<BanEntry?>(null) }
    var newKey by remember { mutableStateOf("") }

    LaunchedEffect(auth) { auth?.let { onAuthExpired(it); model.clearAuth() } }
    LaunchedEffect(section) { model.clearError() }
    BackHandler(enabled = section != null) { section = null }

    Column(Modifier.fillMaxSize()) {
        CatNavBar(
            title = section?.label ?: "运维",
            center = section != null,
            onBack = section?.let { { section = null } },
            actions = {
                when (section) {
                    OpsSection.USERS -> CatNavAction(
                        Icons.Filled.Refresh,
                        onClick = { model.loadUsers() },
                        contentDescription = "刷新用户",
                        tint = p.text2,
                    )

                    OpsSection.BANS -> {
                        CatNavAction(
                            Icons.Filled.Add,
                            onClick = { banOpen = true },
                            contentDescription = "封禁 IP",
                            tint = p.text2,
                        )
                        CatNavAction(
                            Icons.Filled.Refresh,
                            onClick = { model.loadBans() },
                            contentDescription = "刷新封禁",
                            tint = p.text2,
                        )
                    }

                    else -> Unit
                }
            },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (val s = section) {
                null -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())

                        .padding(top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(spec.groupGap.dp),
                ) {
                    InlineMsg(error, notice)
                    CatSectionHeader("概览", modifier = Modifier.padding(top = 0.dp))
                    // 便当统计格：2×2 独立卡片
                    val statItems = listOf(
                        "用户" to users.size,
                        "正常" to users.count { !it.disabled },
                        "已禁用" to users.count { it.disabled },
                        "IP 封禁" to bans.size,
                    )
                    Column(
                        Modifier.padding(horizontal = spec.screenPadding.dp),
                        verticalArrangement = Arrangement.spacedBy(spec.cardGap.dp),
                    ) {
                        statItems.chunked(2).forEach { rowItems ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spec.cardGap.dp),
                            ) {
                                rowItems.forEach { (label, value) ->
                                    StatTile(label, value, Modifier.weight(1f))
                                }
                                if (rowItems.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    CatSectionHeader("管理")
                    CatGroup(plain = true) {
                        CatCell(
                            title = "用户管理", icon = Icons.Filled.Person, chevron = true, showDivider = true,
                            onClick = { section = OpsSection.USERS },
                        )
                        CatCell(
                            title = "IP 封禁", icon = Icons.Filled.Block, chevron = true, showDivider = true,
                            onClick = { section = OpsSection.BANS },
                        )
                        CatCell(
                            title = "服务器配置", icon = Icons.Filled.Lock, chevron = true, showDivider = true,
                            onClick = { section = OpsSection.KEY },
                        )
                        CatCell(
                            title = "过滤规则", icon = Icons.Filled.Tune, chevron = true, showDivider = true,
                            onClick = { section = OpsSection.FILTERS },
                        )
                        CatCell(
                            title = "日志导出", icon = Icons.Filled.Download, chevron = true,
                            onClick = { section = OpsSection.LOGS },
                        )
                    }
                }

                else -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())

                        .padding(top = 8.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(spec.groupGap.dp),
                ) {
                    InlineMsg(error, notice)
                    when (s) {
                        OpsSection.USERS -> UsersSection(
                            users = users,
                            onAdd = { addOpen = true },
                            onOpen = { sheetUser = it },
                        )

                        OpsSection.BANS -> BansSection(bans = bans, onOpen = { sheetBan = it })
                        OpsSection.KEY -> KeySection(
                            newKey = newKey,
                            onNewKey = { newKey = it },
                            onSave = { model.setAuthKey(it) },
                        )

                        OpsSection.LOGS -> LogsSection(model = model, context = context)
                        OpsSection.FILTERS -> FiltersEditor(
                            isAdmin = true,
                            repository = repository,
                            onAuthExpired = onAuthExpired,
                        )
                    }
                }
            }
        }
    }

    sheetUser?.let { user ->
        val actions = listOf(
            CatSheetAction("修改密码") {
                sheetUser = null
                pwdFor = user.username
            },
            CatSheetAction(if (user.disabled) "解禁" else "禁用") {
                sheetUser = null
                if (user.disabled) model.unbanUser(user.username) else model.banUser(user.username)
            },
            CatSheetAction("删除用户", danger = true) {
                sheetUser = null
                confirmDeleteUser = user
            },
        )
        CatActionSheet(
            onDismiss = { sheetUser = null },
            title = user.username,
            subtitle = user.createdAt.ifBlank { null },
            actions = actions,
        )
    }

    confirmDeleteUser?.let { user ->
        CatAlertDialog(
            title = "删除 ${user.username}？",
            message = "连账号带其任务、聊天记录一起从服务器上抹掉，不可恢复。要临时停用请改用「禁用」。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                confirmDeleteUser = null
                model.deleteUser(user.username)
            },
            onDismiss = { confirmDeleteUser = null },
        )
    }

    sheetBan?.let { ban ->
        CatActionSheet(
            onDismiss = { sheetBan = null },
            title = ban.ip,
            subtitle = ban.bannedAt.takeIf { it.isNotBlank() } ?: ban.reasonLabel,
            actions = listOf(
                CatSheetAction("解封", danger = true) {
                    sheetBan = null
                    confirmUnban = ban
                },
            ),
        )
    }

    confirmUnban?.let { ban ->
        CatAlertDialog(
            title = "解封 ${ban.ip}？",
            message = "解封后该 IP 立即可重新访问服务器；若仍触发风控会被再次自动封禁。",
            confirmText = "解封",
            danger = true,
            onConfirm = {
                confirmUnban = null
                model.unbanIp(ban.ip)
            },
            onDismiss = { confirmUnban = null },
        )
    }

    if (addOpen) {
        AddUserDialog(
            onDismiss = { addOpen = false },
            onSubmit = { u, pw, role ->
                addOpen = false
                model.addUser(u, pw, role)
            },
        )
    }
    if (banOpen) {
        BanIpDialog(
            onDismiss = { banOpen = false },
            onSubmit = { ip ->
                banOpen = false
                model.banIp(ip)
            },
        )
    }
    pwdFor?.let { name ->
        ChangePasswordDialog(
            username = name,
            onDismiss = { pwdFor = null },
            onSubmit = { pw ->
                pwdFor = null
                model.setPassword(name, pw)
            },
        )
    }
}

@Composable
private fun InlineMsg(error: String?, notice: String?) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    error?.let {
        Text(
            it,
            modifier = Modifier.padding(horizontal = spec.rowPadding.dp),
            fontSize = 13.sp,
            color = p.danger,
        )
    }
    notice?.let {
        Text(
            it,
            modifier = Modifier.padding(horizontal = spec.rowPadding.dp),
            fontSize = 13.sp,
            color = p.text2,
        )
    }
}

/** 便当统计卡：大数字 + 标签 */
@Composable
private fun StatTile(label: String, value: Int, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    CatCard(modifier = modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Text("$value", style = catNumeric(26, p.primary, FontWeight.Medium))
            Spacer(Modifier.height(6.dp))
            Text(label, fontSize = 13.sp, color = p.text2, maxLines = 1)
        }
    }
}

@Composable
private fun UsersSection(users: List<AdminUser>, onAdd: () -> Unit, onOpen: (AdminUser) -> Unit) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    CatGroup(plain = true) {
        if (users.isEmpty()) {
            Text("暂无用户", modifier = Modifier.padding(16.dp), fontSize = 14.sp, color = p.text2)
            CatDivider(indent = 0.dp)
        }
        users.forEachIndexed { index, u ->
            val admin = u.isAdmin
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = spec.rowHeightDouble.dp)
                    .catPressable(onClick = { onOpen(u) }, enabled = !admin)
                    .padding(horizontal = spec.rowPadding.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(u.username, fontSize = 17.sp, color = p.text, maxLines = 1)
                    Text(
                        u.createdAt.ifBlank { "-" },
                        fontSize = 13.sp,
                        color = p.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                CatStatusText(
                    text = when {
                        admin -> "管理员"
                        u.disabled -> "已禁用"
                        else -> "正常"
                    },
                    color = when {
                        admin -> p.text2
                        u.disabled -> p.danger
                        else -> p.text2
                    },
                )
            }
            CatDivider()
        }
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = spec.rowHeight.dp)
                .catPressable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Text("添加用户", fontSize = 17.sp, color = p.primary)
        }
    }
    CatGroupFooter("管理员的改密、删除请在容器内用 adminctl 操作。")
}

@Composable
private fun BansSection(bans: List<BanEntry>, onOpen: (BanEntry) -> Unit) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    CatGroup(plain = true) {
        if (bans.isEmpty()) {
            Text("当前没有被封禁的 IP", modifier = Modifier.padding(16.dp), fontSize = 14.sp, color = p.text2)
        }
        bans.forEachIndexed { index, b ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = spec.rowHeightDouble.dp)
                    .catPressable(onClick = { onOpen(b) })
                    .padding(horizontal = spec.rowPadding.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(b.ip, fontSize = 17.sp, color = p.text, maxLines = 1)
                    Text(
                        b.bannedAt.ifBlank { "-" },
                        fontSize = 13.sp,
                        color = p.text2,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                CatStatusText(
                    text = b.reasonLabel,
                    color = if (b.reason == "auto_perm") p.danger else p.text2,
                    dot = if (b.reason == "auto" || b.reason == "auto_perm") p.warning else null,
                )
            }
            if (index != bans.lastIndex) CatDivider()
        }
    }
    CatGroupFooter("点击条目可解封；命中风控会自动追加临时封禁。")
}

@Composable
private fun KeySection(
    newKey: String,
    onNewKey: (String) -> Unit,
    onSave: (String) -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    var localErr by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth().padding(horizontal = spec.rowPadding.dp).padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        CatDot(p.warning)
        Text(
            "更换后：猫抓插件的 key 需同步更新，网页需重新登录。",
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = p.text2,
        )
    }
    CatGroup(plain = true) {
        CatFormCell(
            label = "AUTH_KEY",
            value = newKey,
            onValueChange = {},
            placeholder = "点右侧随机生成",
            readOnly = true,
            trailing = {
                CatTextAction("随机", onClick = { onNewKey(randomAuthKey()) })
            },
        )
    }
    localErr?.let {
        Text(it, modifier = Modifier.padding(horizontal = spec.rowPadding.dp), fontSize = 13.sp, color = p.danger)
    }
    Spacer(Modifier.height(4.dp))
    CatPrimaryButton(
        text = "保存并全员下线",
        modifier = Modifier.padding(horizontal = spec.rowPadding.dp),
        onClick = {
            if (newKey.isBlank()) {
                localErr = "请先点右侧「随机」生成 AUTH_KEY"
            } else {
                localErr = null
                confirm = true
            }
        },
    )

    if (confirm) {
        CatAlertDialog(
            title = "更换密钥并全员下线？",
            message = "所有客户端持有的旧令牌立即失效，需要重新登录才能继续访问。",
            confirmText = "确认",
            danger = true,
            onConfirm = {
                confirm = false
                onSave(newKey)
            },
            onDismiss = { confirm = false },
        )
    }
}

@Composable
private fun LogsSection(model: OpsModel, context: Context) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val today = remember { DateFormatter.today() }
    var start by remember { mutableStateOf(today) }
    var end by remember { mutableStateOf(today) }
    var localErr by remember { mutableStateOf<String?>(null) }

    CatGroup(plain = true) {
        CatFormCell(
            label = "开始日期",
            value = start,
            onValueChange = { start = it },
            placeholder = "yyyy-MM-dd",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
        CatDivider()
        CatFormCell(
            label = "结束日期",
            value = end,
            onValueChange = { end = it },
            placeholder = "yyyy-MM-dd",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
        )
    }
    CatGroupFooter("单次最多导出 15 天，无日志的日期自动跳过。")
    localErr?.let {
        Text(it, modifier = Modifier.padding(horizontal = spec.rowPadding.dp), fontSize = 13.sp, color = p.danger)
    }
    Spacer(Modifier.height(4.dp))
    CatPrimaryButton(
        text = "导出日志",
        modifier = Modifier.padding(horizontal = spec.rowPadding.dp),
        onClick = {
            localErr = validateRange(start, end, today)
            if (localErr == null) {
                model.exportLogs(start, end) { bytes -> shareTextFile(context, bytes, "log_export.log") }
            }
        },
    )
}

// yyyy-MM-dd 字符串可直接字典序比较，起止/未来判定无需解析
private fun validateRange(start: String, end: String, today: String): String? {
    if (!DATE_RE.matches(start) || !DATE_RE.matches(end)) return "日期格式应为 yyyy-MM-dd"
    if (start > end) return "开始日期不能晚于结束日期"
    if (end > today) return "不能导出未来日期的日志"
    val span = DateFormatter.daySpan(start, end) ?: return "日期无效"
    if (span > 15) return "导出范围不能超过 15 天"
    return null
}

private val DATE_RE = Regex("""\d{4}-\d{2}-\d{2}""")

private object DateFormatter {
    private val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    fun today(): String = fmt.format(Date())
    fun daySpan(start: String, end: String): Int? = runCatching {
        val s = fmt.parse(start)!!.time
        val e = fmt.parse(end)!!.time
        ((e - s) / 86_400_000L).toInt() + 1
    }.getOrNull()
}

/** 14 位密钥：≥1 大写 / 小写 / 数字，1-3 符号，余下取字母数字，Fisher-Yates 洗牌（对齐网页 genRandomKey） */
private fun randomAuthKey(): String {
    val upper = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    val lower = "abcdefghijklmnopqrstuvwxyz"
    val digit = "0123456789"
    val symbol = "!@#$%^&*"
    val all = upper + lower + digit
    val rnd = SecureRandom()
    fun pick(set: String) = set[rnd.nextInt(set.length)]
    val chars = mutableListOf(pick(upper), pick(lower), pick(digit))
    repeat(1 + rnd.nextInt(3)) { chars.add(pick(symbol)) }
    while (chars.size < 14) chars.add(pick(all))
    for (j in chars.size - 1 downTo 1) {
        val k = rnd.nextInt(j + 1)
        val t = chars[j]; chars[j] = chars[k]; chars[k] = t
    }
    return chars.joinToString("")
}

@Composable
private fun AddUserDialog(onDismiss: () -> Unit, onSubmit: (String, String, String) -> Unit) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    var username by remember { mutableStateOf("") }
    var pwd by remember { mutableStateOf("") }
    var pwd2 by remember { mutableStateOf("") }
    var admin by remember { mutableStateOf(false) }
    var errU by remember { mutableStateOf<String?>(null) }
    var errP by remember { mutableStateOf<String?>(null) }
    var errP2 by remember { mutableStateOf<String?>(null) }

    CatDialog(onDismiss) {
        Text(
            "添加用户",
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp),
            fontSize = 17.sp,
            color = p.text,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        CatFormCell("用户名", username, { username = it }, placeholder = "字母+数字")
        CatDivider()
        CatFormCell(
            "密码",
            pwd,
            { pwd = it },
            placeholder = "至少 6 位",
            visualTransformation = PasswordVisualTransformation(),
        )
        CatDivider()
        CatFormCell(
            "确认密码",
            pwd2,
            { pwd2 = it },
            visualTransformation = PasswordVisualTransformation(),
        )
        CatDivider()
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = spec.rowHeight.dp)
                .catPressable(onClick = { admin = !admin })
                .padding(horizontal = spec.rowPadding.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("添加为管理员", fontSize = 16.sp, color = p.text, modifier = Modifier.weight(1f))
            CatSwitch(checked = admin, onCheckedChange = { admin = it })
        }
        errU?.let { Text(it, modifier = Modifier.padding(horizontal = 16.dp), fontSize = 13.sp, color = p.danger) }
        errP?.let { Text(it, modifier = Modifier.padding(horizontal = 16.dp), fontSize = 13.sp, color = p.danger) }
        errP2?.let { Text(it, modifier = Modifier.padding(horizontal = 16.dp), fontSize = 13.sp, color = p.danger) }
        Spacer(Modifier.height(8.dp))
        CatDialogActions(
            confirmText = "确定",
            onConfirm = {
                errU = if (username.isBlank()) "用户名不能为空" else null
                errP = if (pwd.length < 6) "密码至少 6 位" else null
                errP2 = if (pwd != pwd2) "两次输入的密码不一致" else null
                if (errU == null && errP == null && errP2 == null) {
                    onSubmit(username.trim(), pwd, if (admin) "admin" else "user")
                }
            },
            dismissText = "取消",
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun ChangePasswordDialog(username: String, onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    val p = LocalPalette.current
    var pwd by remember { mutableStateOf("") }
    var pwd2 by remember { mutableStateOf("") }
    var errP by remember { mutableStateOf<String?>(null) }
    var errP2 by remember { mutableStateOf<String?>(null) }

    CatDialog(onDismiss) {
        Text(
            "修改密码 · $username",
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp),
            fontSize = 17.sp,
            color = p.text,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        CatFormCell(
            "新密码",
            pwd,
            { pwd = it },
            placeholder = "至少 6 位",
            visualTransformation = PasswordVisualTransformation(),
        )
        CatDivider()
        CatFormCell(
            "确认新密码",
            pwd2,
            { pwd2 = it },
            visualTransformation = PasswordVisualTransformation(),
        )
        errP?.let { Text(it, modifier = Modifier.padding(horizontal = 16.dp), fontSize = 13.sp, color = p.danger) }
        errP2?.let { Text(it, modifier = Modifier.padding(horizontal = 16.dp), fontSize = 13.sp, color = p.danger) }
        Spacer(Modifier.height(8.dp))
        CatDialogActions(
            confirmText = "确定",
            onConfirm = {
                errP = if (pwd.length < 6) "密码至少 6 位" else null
                errP2 = if (pwd != pwd2) "两次输入的密码不一致" else null
                if (errP == null && errP2 == null) onSubmit(pwd)
            },
            dismissText = "取消",
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun BanIpDialog(onDismiss: () -> Unit, onSubmit: (String) -> Unit) {
    val p = LocalPalette.current
    var ip by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    CatDialog(onDismiss) {
        Text(
            "封禁 IP",
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp),
            fontSize = 17.sp,
            color = p.text,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        CatFormCell(
            "IP 地址",
            ip,
            { ip = it },
            placeholder = "如 192.168.1.100",
        )
        err?.let { Text(it, modifier = Modifier.padding(horizontal = 16.dp), fontSize = 13.sp, color = p.danger) }
        Spacer(Modifier.height(8.dp))
        CatDialogActions(
            confirmText = "确定",
            onConfirm = {
                err = if (ip.isBlank()) "IP 地址不能为空" else null
                if (err == null) onSubmit(ip.trim())
            },
            dismissText = "取消",
            onDismiss = onDismiss,
        )
    }
}
