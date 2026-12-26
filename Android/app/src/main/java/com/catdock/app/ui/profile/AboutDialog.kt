package com.catdock.app.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.BuildConfig
import com.catdock.app.R
import com.catdock.app.data.AppSettings
import com.catdock.app.data.ReleaseSource
import com.catdock.app.data.SessionStore
import com.catdock.app.data.UpdateChecker
import com.catdock.app.data.UpdateResult
import com.catdock.app.ui.components.CatDialog
import com.catdock.app.ui.components.CatDialogActions
import com.catdock.app.ui.components.CatSwitch
import com.catdock.app.ui.components.CatTextAction
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlinx.coroutines.launch

/**
 * 「关于」卡片：版本号 + 项目地址一行链接 + 更新检查卡片 + 自动更新提示开关。
 * 更新说明点「查看更新内容」单独成窗；下载安装见 [UpdateDownloadPanel]。
 */
@Composable
fun AboutDialog(
    sessionStore: SessionStore,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val checker = remember { UpdateChecker() }

    var checking by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<UpdateResult?>(null) }
    // 更新说明单独成窗：卡片里只留一行入口，避免长说明把弹窗撑高
    var notesSources by remember { mutableStateOf<List<ReleaseSource>?>(null) }
    val settings by sessionStore.settings.collectAsState(initial = AppSettings())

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

    val maxContentHeight = (LocalConfiguration.current.screenHeightDp * 0.7f).dp

    CatDialog(onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = maxContentHeight)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.ic_login_logo),
                contentDescription = null,
                modifier = Modifier.size(44.dp),
            )
            Spacer(Modifier.height(8.dp))
            Text("CatDock", fontSize = 19.sp, fontWeight = FontWeight.Medium, color = p.text)
            Spacer(Modifier.height(2.dp))
            Text("当前版本 v${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = p.text2)

            // 项目地址压成一行文字链接，不再单独占卡
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CatTextAction(
                    text = "Gitee",
                    onClick = { openUrl(UpdateChecker.GITEE_URL) },
                )
                CatTextAction(
                    text = "GitHub",
                    onClick = { openUrl(UpdateChecker.GITHUB_URL) },
                )
            }

            Spacer(Modifier.height(12.dp))

            // 更新检查卡片：标题行右侧放「重新检查」，结果与下载面板在卡片内
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(spec.groupRadius.dp))
                    .background(p.bg)
                    .padding(14.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "版本更新",
                        fontSize = 12.sp,
                        color = p.text3,
                        modifier = Modifier.weight(1f),
                    )
                    if (!checking) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = p.text3,
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.size(4.dp))
                            CatTextAction(text = "重新检查", onClick = { check() })
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))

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
                        Text("正在检查 Gitee / GitHub 更新…", fontSize = 14.sp, color = p.text2)
                    }

                    result is UpdateResult.Available -> {
                        val sources = (result as UpdateResult.Available).sources
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            // 只显示版本号，与右侧「查看更新内容」保持同一行
                            Text(
                                "v${sources.first().tagName.removePrefix("v")}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = p.primary,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Start,
                            )
                            CatTextAction(
                                text = "查看更新内容",
                                onClick = { notesSources = sources },
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        UpdateDownloadPanel(sources = sources, showNotes = false)
                    }

                    result is UpdateResult.Latest -> Row(
                        Modifier.fillMaxWidth().heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = p.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "Gitee / GitHub 均为最新" +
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
                            "两个平台暂无正式发行版，可前往 Releases 查看",
                            fontSize = 13.sp,
                            color = p.text2,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            CatTextAction(text = "Gitee", onClick = { openUrl(UpdateChecker.GITEE_URL) })
                            CatTextAction(text = "GitHub", onClick = { openUrl(UpdateChecker.GITHUB_URL) })
                        }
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
                        CatTextAction(text = "重试", onClick = { check() })
                    }

                    else -> Unit
                }
            }

            // 自动更新提示开关：全局忽略后，也可在此（版本弹窗）恢复
            Spacer(Modifier.height(14.dp))
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(spec.hairline.dp)
                    .background(p.hairline),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("自动更新提示", fontSize = 13.sp, color = p.text)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "启动时自动弹窗，关闭后仍可手动检查",
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = p.text3,
                    )
                }
                CatSwitch(
                    checked = settings.updatePromptEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            sessionStore.setUpdatePromptEnabled(enabled)
                            // 重新打开提示时清掉「忽略该版本」，否则该版本仍会被跳过
                            if (enabled) sessionStore.setIgnoredUpdateVersion(null)
                        }
                    },
                )
            }
        }
        CatDialogActions(
            confirmText = "关闭",
            onConfirm = onDismiss,
            dismissText = null,
            secondaryConfirm = true,
        )
    }

    // 更新说明独立弹窗：只读内容，下载仍在版本卡片里
    notesSources?.let { sources ->
        ReleaseNotesDialog(
            sources = sources,
            onDismiss = { notesSources = null },
        )
    }
}
