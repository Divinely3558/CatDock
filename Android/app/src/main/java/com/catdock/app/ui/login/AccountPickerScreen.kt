package com.catdock.app.ui.login

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.R
import com.catdock.app.data.ApiException
import com.catdock.app.data.AppRepository
import com.catdock.app.data.SavedAccount
import com.catdock.app.data.Session
import com.catdock.app.data.SessionStore
import com.catdock.app.ui.components.BadgeKind
import com.catdock.app.ui.components.CatAvatar
import com.catdock.app.ui.components.CatDivider
import com.catdock.app.ui.components.CatDot
import com.catdock.app.ui.components.CatGroup
import com.catdock.app.ui.components.CatStatusBadge
import com.catdock.app.ui.components.catPressable
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlinx.coroutines.launch

/**
 * 账号选择页（启动页）：
 *  - 点已有账号：令牌有效直接进主界面，令牌失效用本地加密密码静默重登
 *  - 只记录账号、没有密码的条目，点它进登录页（服务器地址 / KEY / 用户名已预填）
 * 删除账号统一在「我的 → 切换账号」里，这里只负责进
 */
@Composable
fun AccountPickerScreen(
    repository: AppRepository,
    sessionStore: SessionStore,
    accounts: List<SavedAccount>,
    session: Session,
    onEnterApp: () -> Unit,
    onNeedPassword: () -> Unit,
    onNewLogin: () -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val scope = rememberCoroutineScope()

    // 没有令牌的账号是否还存着密码（决定点它时静默重登还是补密码）
    var pwdKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var busyKey by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(accounts) {
        pwdKeys = accounts
            .filter { it.token.isEmpty() }
            .filter { sessionStore.credentialsFor(it.key)?.second?.isNotBlank() == true }
            .map { it.key }
            .toSet()
    }

    fun pick(acc: SavedAccount) {
        if (busyKey.isNotEmpty()) return
        error = null
        if (acc.token.isNotEmpty()) {
            scope.launch {
                sessionStore.switchAccount(acc)
                onEnterApp()
            }
            return
        }
        busyKey = acc.key
        scope.launch {
            try {
                val cred = sessionStore.credentialsFor(acc.key)
                if (cred == null || cred.second.isBlank()) {
                    sessionStore.switchAccount(acc)
                    onNeedPassword()
                } else {
                    repository.login(
                        serverUrl = acc.serverUrl,
                        prefix = acc.urlPrefix,
                        key = cred.first,
                        user = acc.username,
                        password = cred.second,
                        trustAll = acc.trustAll,
                    )
                    onEnterApp()
                }
            } catch (e: ApiException) {
                // 服务端拒绝：只清密码保留 KEY，用户补密码即可
                sessionStore.forgetPassword(acc.key)
                pwdKeys = pwdKeys - acc.key
                error = "${acc.username}：${e.message}"
            } catch (e: Exception) {
                error = "无法连接服务器：${e.message ?: "网络错误"}"
            } finally {
                busyKey = ""
            }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(p.bg)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(top = 48.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(p.primarySoft),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_account_picker_logo),
                contentDescription = null,
                modifier = Modifier.size(46.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text("CatDock", fontSize = 22.sp, color = p.text, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text("选择账号继续", fontSize = 14.sp, color = p.text2)

        Spacer(Modifier.height(28.dp))
        CatGroup(plain = true) {
            accounts.forEachIndexed { index, acc ->
                key(acc.key) {
                    AccountRow(
                        acc = acc,
                        active = acc.key == session.accountKey,
                        hasPassword = acc.key in pwdKeys,
                        busy = busyKey == acc.key,
                        onClick = { pick(acc) },
                    )
                }
                if (index != accounts.lastIndex) CatDivider()
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = spec.rowHeight.dp)
                    .catPressable(onClick = onNewLogin),
                contentAlignment = Alignment.Center,
            ) {
                Text("使用其他账号", fontSize = 17.sp, color = p.primary)
            }
        }

        error?.let {
            Text(
                it,
                modifier = Modifier.fillMaxWidth().padding(horizontal = spec.screenPadding.dp).padding(top = 12.dp),
                fontSize = 14.sp,
                color = p.danger,
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "登录过的账号自动记住密码；要删除账号请到「我的 → 切换账号」",
            modifier = Modifier.padding(horizontal = spec.screenPadding.dp),
            fontSize = 13.sp,
            color = p.text3,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun AccountRow(
    acc: SavedAccount,
    active: Boolean,
    hasPassword: Boolean,
    busy: Boolean,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val ready = acc.token.isNotEmpty() || hasPassword
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = spec.rowHeightDouble.dp)
            .catPressable(onClick = onClick, enabled = !busy)
            .padding(horizontal = spec.rowPadding.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CatAvatar(acc.username, 48.dp)
        Column(Modifier.weight(1f)) {
            Text(
                acc.username,
                fontSize = 17.sp,
                color = p.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                buildString {
                    append("${acc.serverUrl.trimEnd('/')}/${acc.urlPrefix}")
                    append(" · ${if (acc.role == "admin") "管理员" else "下载用户"}")
                },
                fontSize = 13.sp,
                color = p.text2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            busy -> CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = p.primary,
            )

            active -> CatStatusBadge("当前", BadgeKind.PRIMARY)

            !ready -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CatDot(p.warning)
                Text("需密码", fontSize = 13.sp, color = p.text2)
            }

            acc.token.isEmpty() -> Text("已记忆", fontSize = 13.sp, color = p.text2)
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(spec.chevronSize.dp),
            tint = p.text3,
        )
    }
}
