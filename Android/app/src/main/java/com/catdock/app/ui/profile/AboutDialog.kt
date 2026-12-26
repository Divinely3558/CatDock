package com.catdock.app.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.BuildConfig
import com.catdock.app.R
import com.catdock.app.data.UpdateChecker
import com.catdock.app.data.UpdateResult
import com.catdock.app.ui.components.CatDialog
import com.catdock.app.ui.components.CatDialogActions
import com.catdock.app.ui.components.CatPrimaryButton
import com.catdock.app.ui.components.CatTextAction
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlinx.coroutines.launch

/**
 * 「关于」卡片：展示当前版本与 GitHub 地址，并检查 GitHub Release 更新。
 * 更新包通过 Releases 页面分发（浏览器打开），不在应用内下载安装 APK。
 */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val context = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val checker = remember { UpdateChecker() }

    var checking by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<UpdateResult?>(null) }
    var copied by remember { mutableStateOf(false) }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    fun check() {
        checking = true
        scope.launch {
            result = checker.check()
            checking = false
        }
    }

    // 打开卡片即自动检查一次；失败可在卡片内手动重试
    LaunchedEffect(Unit) { check() }

    CatDialog(onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.ic_login_logo),
                contentDescription = null,
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text("CatDock", fontSize = 20.sp, fontWeight = FontWeight.Medium, color = p.text)
            Spacer(Modifier.height(2.dp))
            Text("当前版本 v${BuildConfig.VERSION_NAME}", fontSize = 13.sp, color = p.text2)

            Spacer(Modifier.height(16.dp))

            // GitHub 地址小块
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(spec.groupRadius.dp))
                    .background(p.bg)
                    .padding(14.dp),
            ) {
                Text("GitHub 项目地址", fontSize = 12.sp, color = p.text3)
                Spacer(Modifier.height(4.dp))
                SelectionContainer {
                    Text(
                        UpdateChecker.REPO_URL,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = p.primary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CatTextAction(
                        text = if (copied) "已复制" else "复制地址",
                        onClick = {
                            clipboard.setText(AnnotatedString(UpdateChecker.REPO_URL))
                            copied = true
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    CatTextAction(text = "打开项目", onClick = { openUrl(UpdateChecker.REPO_URL) })
                }
            }

            Spacer(Modifier.height(14.dp))

            // 更新检查区
            when {
                checking -> Row(
                    Modifier.fillMaxWidth().heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = p.primary,
                    )
                    Spacer(Modifier.size(10.dp))
                    Text("正在检查更新…", fontSize = 14.sp, color = p.text2)
                }

                result is UpdateResult.Available -> {
                    val release = (result as UpdateResult.Available).release
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            "发现新版本 ${release.tagName.removePrefix("v")}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.primary,
                        )
                        if (release.body.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 150.dp)
                                    .verticalScroll(rememberScrollState())
                                    .clip(RoundedCornerShape(spec.controlRadius.dp))
                                    .background(p.bg)
                                    .padding(12.dp),
                            ) {
                                Text(
                                    release.body,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = p.text2,
                                )
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        CatPrimaryButton(
                            text = "前往下载",
                            onClick = { openUrl(release.htmlUrl) },
                        )
                    }
                }

                result is UpdateResult.Latest -> Row(
                    Modifier.fillMaxWidth().heightIn(min = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = p.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "已是最新版本" +
                            ((result as UpdateResult.Latest).version.takeIf { it.isNotBlank() }
                                ?.let { "（v$it）" } ?: ""),
                        fontSize = 14.sp,
                        color = p.text2,
                    )
                }

                result is UpdateResult.NoRelease -> Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "GitHub 上暂无正式发行版，可前往 Releases 查看",
                        fontSize = 13.sp,
                        color = p.text2,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    CatTextAction(text = "打开 Releases", onClick = { openUrl(UpdateChecker.RELEASES_URL) })
                }

                result is UpdateResult.Failed -> Column(
                    Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        (result as UpdateResult.Failed).message,
                        fontSize = 13.sp,
                        color = p.danger,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    CatTextAction(
                        text = "重试",
                        onClick = { check() },
                    )
                }

                else -> Unit
            }

            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, tint = p.text3, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                CatTextAction(text = "重新检查", onClick = { check() })
            }
        }
        CatDialogActions(confirmText = "关闭", onConfirm = onDismiss, dismissText = null)
    }
}
