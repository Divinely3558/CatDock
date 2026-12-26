package com.catdock.app.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.BuildConfig
import com.catdock.app.data.ApiException
import com.catdock.app.data.AppSettings
import com.catdock.app.data.AppRepository
import com.catdock.app.data.AuthExpiredException
import com.catdock.app.data.SavedAccount
import com.catdock.app.data.ServerConfig
import com.catdock.app.data.Session
import com.catdock.app.data.SessionStore
import com.catdock.app.data.ThemeMode
import com.catdock.app.ui.components.BadgeKind
import com.catdock.app.ui.components.CatAlertDialog
import com.catdock.app.ui.components.CatAvatar
import com.catdock.app.ui.components.CatBottomSheet
import com.catdock.app.ui.components.CatCell
import com.catdock.app.ui.components.CatDialog
import com.catdock.app.ui.components.CatDialogActions
import com.catdock.app.ui.components.CatDivider
import com.catdock.app.ui.components.CatFormCell
import com.catdock.app.ui.components.CatGroup
import com.catdock.app.ui.components.CatGroupFooter
import com.catdock.app.ui.components.CatNavBar
import com.catdock.app.ui.components.CatStatusBadge
import com.catdock.app.ui.components.CatSectionHeader
import com.catdock.app.ui.components.CatSkeleton
import com.catdock.app.ui.components.CatSwitch
import com.catdock.app.ui.components.CatTextAction
import com.catdock.app.ui.components.catPressable
import com.catdock.app.ui.filters.FiltersEditor
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlinx.coroutines.launch

/** 账号头部品牌卡：主色柔和底 + 头像 + 角色徽章 + 服务器地址；整卡点击切换账号 */
@Composable
private fun AccountHeroCard(
    username: String,
    serverLine: String,
    isAdmin: Boolean,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(spec.cardRadius.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = spec.screenPadding.dp)
            .shadow(
                spec.cardElevation.dp,
                shape,
                ambientColor = p.cardShadow,
                spotColor = p.cardShadow,
            )
            .clip(shape)
            .background(p.primarySoft)
            .then(if (p.isDark) Modifier.border(1.dp, p.hairline, shape) else Modifier)
            .catPressable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        CatAvatar(username, 58.dp)
        Column(Modifier.weight(1f)) {
            Text(username, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = p.text, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Text(
                serverLine,
                fontSize = 12.sp,
                color = p.text2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CatStatusBadge(
            text = if (isAdmin) "管理员" else "用户",
            kind = if (isAdmin) BadgeKind.PRIMARY else BadgeKind.NEUTRAL,
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "切换账号",
            tint = p.text2,
            modifier = Modifier.size(22.dp),
        )
    }
}

private enum class ProfilePage { MAIN, SERVICE, FILTERS }

/**
 * 「我的」页：账号 / 服务信息（二级页）/ 我的过滤规则（二级页）/ 修改密码 / 切换账号 / 退出。
 * 页面同时可见分组不超过 3 组。
 */
@Composable
fun ProfileScreen(
    repository: AppRepository,
    sessionStore: SessionStore,
    session: Session,
    onAuthExpired: (String) -> Unit,
    onAddAccount: () -> Unit,
    onSwitchAuthFailed: () -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val scope = rememberCoroutineScope()
    val accounts by sessionStore.accounts.collectAsState(initial = emptyList())
    val settings by sessionStore.settings.collectAsState(initial = AppSettings())
    var config by remember(session.accountKey) { mutableStateOf<ServerConfig?>(null) }
    var page by remember(session.accountKey) { mutableStateOf(ProfilePage.MAIN) }
    var showChangePwd by remember { mutableStateOf(false) }
    var showSwitcher by remember { mutableStateOf(false) }
    /** 正在验证/静默重登的目标账号 key；非空时切换面板显示加载态并禁止重复点击 */
    var switchingKey by remember { mutableStateOf<String?>(null) }
    var showLogout by remember { mutableStateOf(false) }
    var showTheme by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }

    BackHandler(enabled = page != ProfilePage.MAIN) { page = ProfilePage.MAIN }

    LaunchedEffect(session.accountKey) {
        try {
            config = repository.serverConfig()
        } catch (e: AuthExpiredException) {
            onAuthExpired(e.message ?: "登录已过期")
        } catch (e: Exception) {
            // 服务信息加载失败不阻塞页面
        }
    }

    Column(Modifier.fillMaxSize()) {
        when (page) {
            ProfilePage.MAIN -> CatNavBar(title = "我的")
            ProfilePage.SERVICE -> CatNavBar(title = "服务信息", center = true, onBack = { page = ProfilePage.MAIN })
            ProfilePage.FILTERS -> CatNavBar(title = "我的过滤规则", center = true, onBack = { page = ProfilePage.MAIN })
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (page) {
                ProfilePage.MAIN -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(spec.groupGap.dp),
                ) {
                    // 账号头部：主色柔和底品牌卡，点击即切换账号（不再单列入口）
                    AccountHeroCard(
                        username = session.username,
                        serverLine = "${session.serverUrl.trimEnd('/')}/${session.urlPrefix}",
                        isAdmin = session.isAdmin,
                        onClick = { showSwitcher = true },
                    )

                    CatSectionHeader("外观", modifier = Modifier.padding(top = 4.dp))
                    CatGroup(plain = true) {
                        CatCell(
                            title = "主题",
                            value = themeLabel(settings.themeMode),
                            chevron = true,
                            showDivider = true,
                            onClick = { showTheme = true },
                        )
                        CatCell(
                            title = "自动更新提示",
                            subtitle = "启动时发现新版本主动弹窗；关闭后仍可在「关于」手动检查",
                            trailing = {
                                CatSwitch(
                                    checked = settings.updatePromptEnabled,
                                    onCheckedChange = { enabled ->
                                        scope.launch { sessionStore.setUpdatePromptEnabled(enabled) }
                                    },
                                )
                            },
                        )
                    }

                    CatSectionHeader("通用")
                    CatGroup(plain = true) {
                        CatCell(
                            title = "服务信息",
                            chevron = true,
                            showDivider = true,
                            onClick = { page = ProfilePage.SERVICE },
                        )
                        if (!session.isAdmin) {
                            CatCell(
                                title = "我的过滤规则",
                                chevron = true,
                                showDivider = true,
                                onClick = { page = ProfilePage.FILTERS },
                            )
                        }
                        CatCell(
                            title = "修改密码",
                            chevron = true,
                            onClick = { showChangePwd = true },
                        )
                    }

                    CatSectionHeader("关于")
                    CatGroup(plain = true) {
                        CatCell(
                            title = "版本",
                            value = BuildConfig.VERSION_NAME,
                            chevron = true,
                            onClick = { showAbout = true },
                        )
                    }

                    // 危险操作独立成组，红字居中
                    CatGroup(plain = true) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = spec.rowHeight.dp)
                                .catPressable(onClick = { showLogout = true }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("退出登录", fontSize = 17.sp, color = p.danger)
                        }
                    }
                }

                ProfilePage.SERVICE -> ServiceInfoPage(config)

                ProfilePage.FILTERS -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 8.dp, bottom = 16.dp),
                ) {
                    FiltersEditor(isAdmin = false, repository = repository, onAuthExpired = onAuthExpired)
                }
            }
        }
    }

    if (showChangePwd) {
        ChangePasswordDialog(
            onDismiss = { showChangePwd = false },
            onSubmit = { oldPwd, newPwd, onResult ->
                scope.launch {
                    try {
                        repository.changePassword(oldPwd, newPwd)
                        onResult(null)
                        onAuthExpired("密码已修改，请重新登录")
                    } catch (e: AuthExpiredException) {
                        onResult(null)
                        onAuthExpired(e.message ?: "登录已过期")
                    } catch (e: ApiException) {
                        onResult(e.message ?: "修改失败")
                    } catch (e: Exception) {
                        onResult("网络错误：${e.message ?: ""}")
                    }
                }
            },
        )
    }

    if (showSwitcher) {
        AccountSwitcherSheet(
            accounts = accounts,
            session = session,
            switchingKey = switchingKey,
            onDismiss = { if (switchingKey == null) showSwitcher = false },
            onSwitch = { acc ->
                if (switchingKey != null) return@AccountSwitcherSheet
                switchingKey = acc.key
                scope.launch {
                    // 先在不改变当前会话的前提下验证目标令牌；失效则用已存密码静默重登，
                    // 只有验证/重登都失败才跳登录页；网络等非鉴权错误不踢登录
                    val verify = runCatching { repository.verifyToken(acc) }
                    val authFailed = verify.exceptionOrNull() is AuthExpiredException
                    when {
                        verify.isSuccess -> sessionStore.switchAccount(acc)
                        authFailed -> {
                            val cred = sessionStore.credentialsFor(acc.key)
                            val relogin = if (cred != null && cred.second.isNotBlank()) {
                                runCatching {
                                    repository.login(
                                        acc.serverUrl,
                                        acc.urlPrefix,
                                        cred.first,
                                        acc.username,
                                        cred.second,
                                        acc.trustAll,
                                    )
                                }.isSuccess
                            } else {
                                false
                            }
                            if (!relogin) {
                                // 切到该账号（登录页据此预填），再跳登录页手动登录
                                sessionStore.switchAccount(acc)
                                switchingKey = null
                                showSwitcher = false
                                onSwitchAuthFailed()
                                return@launch
                            }
                            // login() 已 upsert 并激活该账号，无需再 switchAccount
                        }
                        else -> {
                            // 网络/服务器错误：照常切换，留在主界面由各页重试
                            sessionStore.switchAccount(acc)
                        }
                    }
                    switchingKey = null
                    showSwitcher = false
                }
            },
            onRemove = { acc -> scope.launch { sessionStore.removeAccount(acc) } },
            onAdd = {
                showSwitcher = false
                onAddAccount()
            },
        )
    }

    if (showLogout) {
        CatAlertDialog(
            title = "退出登录？",
            message = "本机保存的登录态会被清除，下次进入要重新输入账号密码。",
            confirmText = "退出",
            danger = true,
            onConfirm = {
                showLogout = false
                scope.launch {
                    repository.logout()
                    onAuthExpired("已注销")
                }
            },
            onDismiss = { showLogout = false },
        )
    }

    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }

    if (showTheme) {
        ThemeModeSheet(
            current = settings.themeMode,
            onSelect = { mode ->
                showTheme = false
                scope.launch { sessionStore.setThemeMode(mode) }
            },
            onDismiss = { showTheme = false },
        )
    }
}

/** 主题模式选择面板：跟随系统 / 浅色 / 深色，当前项打勾 */
@Composable
private fun ThemeModeSheet(
    current: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val options = listOf(
        ThemeMode.SYSTEM to "跟随系统",
        ThemeMode.LIGHT to "浅色",
        ThemeMode.DARK to "深色",
    )
    CatBottomSheet(onDismiss = onDismiss) {
        Text(
            "主题",
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            fontSize = 13.sp,
            color = p.text2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        CatGroup(Modifier.padding(horizontal = spec.screenPadding.dp)) {
            options.forEachIndexed { index, (mode, label) ->
                val active = mode == current
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = spec.rowHeight.dp)
                        .catPressable(onClick = { onSelect(mode) })
                        .padding(horizontal = spec.rowPadding.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        fontSize = 17.sp,
                        color = if (active) p.primary else p.text,
                        modifier = Modifier.weight(1f),
                    )
                    if (active) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "当前主题",
                            tint = p.primary,
                            modifier = Modifier.size(spec.iconSize.dp),
                        )
                    }
                }
                if (index != options.lastIndex) CatDivider()
            }
        }
        Spacer(Modifier.height(8.dp))
        CatGroup(Modifier.padding(horizontal = spec.screenPadding.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = spec.rowHeight.dp)
                    .catPressable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text("取消", fontSize = 17.sp, color = p.text)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "跟随系统"
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.DARK -> "深色"
}

/** 服务信息二级页：三段列表，值右对齐 */
@Composable
private fun ServiceInfoPage(config: ServerConfig?) {
    val spec = LocalSpec.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(spec.groupGap.dp),
    ) {
        if (config == null) {
            CatSkeleton(rows = 4)
            return@Column
        }
        CatSectionHeader("服务端", modifier = Modifier.padding(top = 0.dp))
        CatGroup(plain = true) {
            CatCell("版本", value = config.version.ifEmpty { "未知" }, showDivider = true)
            CatCell("端口", value = config.apiPort.toString(), showDivider = true)
            CatCell("URL 前缀", value = config.urlPrefix.ifEmpty { "无" }, showDivider = true)
            CatCell("SSRF 防护", value = onOff(config.ssrfProtection))
        }

        CatSectionHeader("任务与并发", modifier = Modifier.padding(top = 0.dp))
        CatGroup(plain = true) {
            CatCell("单用户并发", value = config.maxConcurrentTasks.toString(), showDivider = true)
            CatCell("全局运行上限", value = config.maxTotalRunning.toString(), showDivider = true)
            CatCell("同视频聚合", value = onOff(config.sameVideoMode), showDivider = true)
            CatCell("下载用户数", value = if (config.userCount > 0) "${config.userCount} 个" else "未创建")
        }

        CatSectionHeader("过滤配置", modifier = Modifier.padding(top = 0.dp))
        CatGroup(plain = true) {
            CatCell(
                "广告拦截",
                value = "${onOff(config.keywordsEnabled)}（${config.adKeywordCount} 条）",
                showDivider = true,
            )
            CatCell(
                "文件名过滤",
                value = "${onOff(config.filenameFilterEnabled)}（${config.filenameFilterCount} 条）",
                showDivider = true,
            )
            CatCell(
                "正则去重",
                value = "${onOff(config.filenameDedupEnabled)}（${config.filenameDedupCount} 条）",
            )
        }
        CatGroupFooter("过滤规则在「我的过滤规则」里编辑，保存后立即生效。")
    }
}

private fun onOff(enabled: Boolean) = if (enabled) "开启" else "关闭"

/** 修改密码：旧密码 + 新密码两遍（与网页端一致），新密码至少 6 位 */
@Composable
private fun ChangePasswordDialog(
    onDismiss: () -> Unit,
    onSubmit: (old: String, new: String, onResult: (String?) -> Unit) -> Unit,
) {
    val p = LocalPalette.current
    var old by remember { mutableStateOf("") }
    var new1 by remember { mutableStateOf("") }
    var new2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val pwdOptions = KeyboardOptions(keyboardType = KeyboardType.Password)

    CatDialog(onDismiss) {
        Text(
            "修改密码",
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 8.dp),
            fontSize = 17.sp,
            color = p.text,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        CatFormCell(
            "旧密码",
            old,
            { old = it },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = pwdOptions,
        )
        CatDivider()
        CatFormCell(
            "新密码",
            new1,
            { new1 = it },
            placeholder = "至少 6 位",
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = pwdOptions,
        )
        CatDivider()
        CatFormCell(
            "确认新密码",
            new2,
            { new2 = it },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = pwdOptions,
        )
        err?.let {
            Text(
                it,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                fontSize = 13.sp,
                color = p.danger,
            )
        }
        Spacer(Modifier.height(8.dp))
        CatDialogActions(
            confirmText = if (busy) "提交中…" else "确认修改",
            onConfirm = {
                when {
                    old.isEmpty() || new1.isEmpty() -> err = "请填写完整"
                    new1.length < 6 -> err = "新密码至少 6 位"
                    new1 != new2 -> err = "两次输入的新密码不一致"
                    else -> {
                        err = null
                        busy = true
                        onSubmit(old, new1) { e ->
                            busy = false
                            err = e
                            if (e == null) onDismiss()
                        }
                    }
                }
            },
            dismissText = "取消",
            onDismiss = onDismiss,
            confirmEnabled = !busy,
        )
    }
}

@Composable
private fun AccountSwitcherSheet(
    accounts: List<SavedAccount>,
    session: Session,
    switchingKey: String?,
    onDismiss: () -> Unit,
    onSwitch: (SavedAccount) -> Unit,
    onRemove: (SavedAccount) -> Unit,
    onAdd: () -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    var pendingRemove by remember { mutableStateOf<SavedAccount?>(null) }

    CatBottomSheet(onDismiss = onDismiss) {
        // 验证目标账号期间显示进度，避免用户以为没反应而重复点击
        if (switchingKey != null) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = p.primary,
                )
                Spacer(Modifier.size(10.dp))
                Text("正在验证账号…", fontSize = 13.sp, color = p.text2)
            }
        }
        Text(
            "切换账号",
            modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
            fontSize = 13.sp,
            color = p.text2,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        CatGroup(Modifier.padding(horizontal = spec.screenPadding.dp)) {
            if (accounts.isEmpty()) {
                Text("还没有保存的账号", modifier = Modifier.padding(16.dp), fontSize = 14.sp, color = p.text2)
            }
            accounts.forEachIndexed { index, acc ->
                key(acc.key) {
                    val active = acc.key == session.accountKey
                    val switching = acc.key == switchingKey
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = spec.rowHeightDouble.dp)
                            .catPressable(
                                onClick = { if (!active && switchingKey == null) onSwitch(acc) },
                                enabled = !active && switchingKey == null,
                            )
                            .padding(horizontal = spec.rowPadding.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CatAvatar(acc.username, 42.dp)
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(acc.username, fontSize = 17.sp, color = p.text, maxLines = 1)
                                Spacer(Modifier.size(6.dp))
                                // 明确标注角色：管理员 / 用户
                                CatStatusBadge(
                                    text = if (acc.role == "admin") "管理员" else "用户",
                                    kind = if (acc.role == "admin") BadgeKind.PRIMARY else BadgeKind.NEUTRAL,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${acc.serverUrl.trimEnd('/')}/${acc.urlPrefix}",
                                    fontSize = 13.sp,
                                    color = p.text2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (acc.token.isEmpty()) {
                                    Spacer(Modifier.size(6.dp))
                                    CatStatusBadge("需登录", BadgeKind.WARNING)
                                }
                            }
                        }
                        when {
                            switching -> CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = p.primary,
                            )

                            active -> CatStatusBadge("当前", BadgeKind.PRIMARY)
                            else -> CatTextAction("删除", danger = true, onClick = { pendingRemove = acc })
                        }
                    }
                    if (index != accounts.lastIndex) CatDivider()
                }
            }
            if (accounts.isNotEmpty()) CatDivider()
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = spec.rowHeight.dp)
                    .catPressable(onClick = onAdd, enabled = switchingKey == null),
                contentAlignment = Alignment.Center,
            ) {
                Text("添加新账号", fontSize = 17.sp, color = p.primary)
            }
        }
        Spacer(Modifier.height(8.dp))
        CatGroup(Modifier.padding(horizontal = spec.screenPadding.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = spec.rowHeight.dp)
                    .catPressable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text("取消", fontSize = 17.sp, color = p.text)
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    pendingRemove?.let { acc ->
        CatAlertDialog(
            title = "删除账号？",
            message = "只是从这个 App 里移除本机登录态，服务器上的账号和数据都不受影响。",
            confirmText = "删除",
            danger = true,
            onConfirm = {
                pendingRemove = null
                onRemove(acc)
            },
            onDismiss = { pendingRemove = null },
        )
    }
}
