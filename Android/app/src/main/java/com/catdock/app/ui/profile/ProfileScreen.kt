package com.catdock.app.ui.profile

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.data.ApiException
import com.catdock.app.data.AppRepository
import com.catdock.app.data.AuthExpiredException
import com.catdock.app.data.SavedAccount
import com.catdock.app.data.ServerConfig
import com.catdock.app.data.Session
import com.catdock.app.data.SessionStore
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
import com.catdock.app.ui.components.CatSectionHeader
import com.catdock.app.ui.components.CatSkeleton
import com.catdock.app.ui.components.CatTextAction
import com.catdock.app.ui.components.catPressable
import com.catdock.app.ui.filters.FiltersEditor
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlinx.coroutines.launch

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
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val scope = rememberCoroutineScope()
    val accounts by sessionStore.accounts.collectAsState(initial = emptyList())
    var config by remember(session.accountKey) { mutableStateOf<ServerConfig?>(null) }
    var page by remember(session.accountKey) { mutableStateOf(ProfilePage.MAIN) }
    var showChangePwd by remember { mutableStateOf(false) }
    var showSwitcher by remember { mutableStateOf(false) }
    var showLogout by remember { mutableStateOf(false) }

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
                    CatGroup(plain = true) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp)
                                .padding(horizontal = spec.rowPadding.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CatAvatar(session.username, 64.dp)
                            Column(Modifier.weight(1f)) {
                                Text(session.username, fontSize = 17.sp, color = p.text, maxLines = 1)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    buildString {
                                        append("${session.serverUrl.trimEnd('/')}/${session.urlPrefix}")
                                        append(" · ${if (session.isAdmin) "管理员" else "下载用户"}")
                                    },
                                    fontSize = 14.sp,
                                    color = p.text2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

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
                            showDivider = true,
                            onClick = { showChangePwd = true },
                        )
                        CatCell(
                            title = "切换账号",
                            chevron = true,
                            onClick = { showSwitcher = true },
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
            onDismiss = { showSwitcher = false },
            onSwitch = { acc ->
                showSwitcher = false
                scope.launch { sessionStore.switchAccount(acc) }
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
    onDismiss: () -> Unit,
    onSwitch: (SavedAccount) -> Unit,
    onRemove: (SavedAccount) -> Unit,
    onAdd: () -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    var pendingRemove by remember { mutableStateOf<SavedAccount?>(null) }

    CatBottomSheet(onDismiss = onDismiss) {
        Text(
            "切换账号",
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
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
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = spec.rowHeightDouble.dp)
                            .catPressable(onClick = { if (!active) onSwitch(acc) }, enabled = !active)
                            .padding(horizontal = spec.rowPadding.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(acc.username, fontSize = 17.sp, color = p.text, maxLines = 1)
                            Text(
                                buildString {
                                    append("${acc.serverUrl.trimEnd('/')}/${acc.urlPrefix}")
                                    append(" · ${if (acc.role == "admin") "管理员" else "下载用户"}")
                                    if (acc.token.isEmpty()) append(" · 需重新登录")
                                },
                                fontSize = 14.sp,
                                color = p.text2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (active) {
                            Text("当前", fontSize = 13.sp, color = p.primary)
                        } else {
                            CatTextAction("删除", danger = true, onClick = { pendingRemove = acc })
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
                    .catPressable(onClick = onAdd),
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
