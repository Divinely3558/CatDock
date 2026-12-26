package com.catdock.app.ui.login

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.BuildConfig
import com.catdock.app.R
import com.catdock.app.data.ApiException
import com.catdock.app.data.AppRepository
import com.catdock.app.data.Session
import com.catdock.app.data.SessionStore
import com.catdock.app.ui.components.CatCard
import com.catdock.app.ui.components.CatDivider
import com.catdock.app.ui.components.CatFormCell
import com.catdock.app.ui.components.CatPrimaryButton
import com.catdock.app.ui.components.CatSwitch
import com.catdock.app.ui.components.catPressable
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlinx.coroutines.launch

/**
 * 登录页：服务器完整链接（含 URL 前缀）+ AUTH_KEY + 用户名/密码，
 * 与服务器两层认证（key → user/password）一一对应。
 * [blankForm] 为「新用户登录 / 添加新账号」：空表单，不带入已记录账号。
 */
@Composable
fun LoginScreen(
    repository: AppRepository,
    sessionStore: SessionStore,
    blankForm: Boolean = false,
    showBack: Boolean = false,
    onBack: () -> Unit = {},
    onLoggedIn: () -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val saved by sessionStore.session.collectAsState(initial = Session())

    var server by remember(saved.accountKey, blankForm) {
        mutableStateOf(
            when {
                blankForm || saved.serverUrl.isEmpty() -> ""
                else -> saved.serverUrl.trimEnd('/') + "/" + saved.urlPrefix
            },
        )
    }
    var key by remember(saved.accountKey, blankForm) { mutableStateOf("") }
    var user by remember(saved.accountKey, blankForm) { mutableStateOf(if (blankForm) "" else saved.username) }
    var password by remember(saved.accountKey, blankForm) { mutableStateOf("") }
    var trustAll by remember(saved.accountKey, blankForm) {
        mutableStateOf(!blankForm && saved.trustAllCerts)
    }
    var showPwd by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // 回填本地加密保存的 AUTH_KEY / 密码（令牌过期只需点一次登录，无需重输）
    LaunchedEffect(saved.accountKey, blankForm) {
        if (blankForm || saved.accountKey.isEmpty()) return@LaunchedEffect
        val cred = sessionStore.credentialsFor(saved.accountKey) ?: return@LaunchedEffect
        if (key.isBlank()) key = cred.first
        if (password.isBlank()) password = cred.second
    }

    fun submit() {
        if (loading) return
        error = null
        if (server.isBlank() || key.isBlank() || user.isBlank() || password.isBlank()) {
            error = "请填写完整登录信息"
            return
        }
        // 解析完整链接：{scheme}://{host:port}/{prefix}
        var url = server.trim().trimEnd('/').substringBefore('?').substringBefore('#')
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "http://$url"
        val schemeEnd = url.indexOf("://") + 3
        val pathStart = url.indexOf('/', schemeEnd)
        val host = if (pathStart == -1) url else url.substring(0, pathStart)
        // 允许直接粘贴网页地址：只识别 login.html / user.html / admin.html 并截掉该段
        var prefix = if (pathStart == -1) "" else url.substring(pathStart + 1).trim('/')
        val lastSegment = prefix.substringAfterLast('/').lowercase()
        if (lastSegment in PAGE_NAMES) {
            prefix = prefix.substringBeforeLast('/', "").trim('/')
        } else if (lastSegment.endsWith(".html")) {
            error = "请填写服务器前缀地址，或登录页地址（login.html / user.html / admin.html）"
            return
        }
        if (host.isBlank()) {
            error = "请输入有效的服务器地址"
            return
        }
        loading = true
        scope.launch {
            try {
                repository.login(host, prefix, key.trim(), user.trim(), password, trustAll)
                onLoggedIn()
            } catch (e: ApiException) {
                error = e.message
            } catch (e: Exception) {
                error = "无法连接服务器：${e.message ?: "网络错误"}"
            } finally {
                loading = false
            }
        }
    }

    Column(Modifier.fillMaxSize().background(p.bg)) {
        if (showBack) {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().height(spec.minTouch.dp).padding(start = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(spec.minTouch.dp).catPressable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "返回",
                        modifier = Modifier.size(spec.iconSize.dp),
                        tint = p.text,
                    )
                }
            }
        } else {
            Spacer(Modifier.statusBarsPadding())
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spec.screenPadding.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(28.dp))
            // 品牌 logo 置于主色柔和圆底中
            Box(
                Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(p.primarySoft),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(
                        if (blankForm) R.drawable.ic_add_account_logo else R.drawable.ic_login_logo,
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(52.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text("CatDock", fontSize = 22.sp, color = p.text, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text("猫抓 m3u8 下载 · 服务器伴侣", fontSize = 13.sp, color = p.text2)

            Spacer(Modifier.height(28.dp))
            CatCard {
                CatFormCell(
                    label = "服务器",
                    value = server,
                    onValueChange = { server = it },
                    placeholder = "http://主机:端口/前缀（可粘贴登录页地址）",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                CatDivider()
                CatFormCell(
                    label = "AUTH_KEY",
                    value = key,
                    onValueChange = { key = it },
                    placeholder = "访问密钥",
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                CatDivider()
                CatFormCell(
                    label = "用户名",
                    value = user,
                    onValueChange = { user = it },
                    placeholder = "用户名",
                )
                CatDivider()
                CatFormCell(
                    label = "密码",
                    value = password,
                    onValueChange = { password = it },
                    placeholder = "密码",
                    visualTransformation = if (showPwd) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailing = {
                        Box(
                            Modifier
                                .size(spec.minTouch.dp)
                                .catPressable(onClick = { showPwd = !showPwd }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (showPwd) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPwd) "隐藏密码" else "显示密码",
                                modifier = Modifier.size(20.dp),
                                tint = p.text3,
                            )
                        }
                    },
                )
            }

            Spacer(Modifier.height(spec.groupGap.dp))
            CatCard {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = spec.rowHeight.dp)
                        .catPressable(onClick = { trustAll = !trustAll })
                        .padding(horizontal = spec.rowPadding.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("信任自签名证书", fontSize = 16.sp, color = p.text)
                        Text("HTTPS 自签名服务器使用", fontSize = 13.sp, color = p.text2)
                    }
                    CatSwitch(checked = trustAll, onCheckedChange = { trustAll = it })
                }
            }

            error?.let {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .clip(RoundedCornerShape(spec.controlRadius.dp))
                        .background(p.dangerSoft)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Text(
                        it,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = p.danger,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            CatPrimaryButton(
                text = "连接并登录",
                loading = loading,
                onClick = { submit() },
            )

            Spacer(Modifier.height(16.dp))
            Text("登录过的账号会自动记住密码", fontSize = 13.sp, color = p.text3, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            Text("v${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = p.text3, textAlign = TextAlign.Center)
        }
    }
}

/** 允许直接粘贴的网页入口文件名，粘贴后自动截断到前缀地址 */
private val PAGE_NAMES = setOf("login.html", "user.html", "admin.html")
