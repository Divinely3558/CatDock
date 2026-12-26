package com.catdock.app.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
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
 * 「关于」卡片：展示双平台项目地址，并同时检查 Gitee / GitHub Release 更新。
 * 发现新版本后可在两个下载源之间切换，「下载 APK」通过系统浏览器打开安装包直链；
 * 不在应用内下载安装，故无需「安装未知应用」权限。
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
    var copiedUrl by remember { mutableStateOf<String?>(null) }
    // 选中的下载源平台名；结果返回后默认取排序第一（同版本 Gitee 优先）
    var selectedPlatform by remember { mutableStateOf<String?>(null) }

    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    fun copyUrl(url: String) {
        clipboard.setText(AnnotatedString(url))
        copiedUrl = url
    }

    fun check() {
        checking = true
        scope.launch {
            result = checker.check()
            selectedPlatform = null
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

            // 双平台项目地址
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(spec.groupRadius.dp))
                    .background(p.bg)
                    .padding(14.dp),
            ) {
                Text("项目地址（Gitee / GitHub 同步）", fontSize = 12.sp, color = p.text3)
                Spacer(Modifier.height(8.dp))
                ProjectAddressRow(
                    label = "Gitee",
                    url = UpdateChecker.GITEE_URL,
                    copied = copiedUrl == UpdateChecker.GITEE_URL,
                    onCopy = { copyUrl(UpdateChecker.GITEE_URL) },
                    onOpen = { openUrl(UpdateChecker.GITEE_URL) },
                )
                Spacer(Modifier.height(8.dp))
                ProjectAddressRow(
                    label = "GitHub",
                    url = UpdateChecker.GITHUB_URL,
                    copied = copiedUrl == UpdateChecker.GITHUB_URL,
                    onCopy = { copyUrl(UpdateChecker.GITHUB_URL) },
                    onOpen = { openUrl(UpdateChecker.GITHUB_URL) },
                )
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
                    Text("正在检查 Gitee / GitHub 更新…", fontSize = 14.sp, color = p.text2)
                }

                result is UpdateResult.Available -> {
                    val sources = (result as UpdateResult.Available).sources
                    val selected = sources.firstOrNull { it.platform == selectedPlatform }
                        ?: sources.first()
                    Column(Modifier.fillMaxWidth()) {
                        Text(
                            "发现新版本 ${selected.tagName.removePrefix("v")}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.primary,
                        )
                        Spacer(Modifier.height(10.dp))
                        // 下载源切换：两个平台都有时才显示
                        if (sources.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                sources.forEach { source ->
                                    SourceChip(
                                        label = source.platform,
                                        selected = source.platform == selected.platform,
                                        onClick = { selectedPlatform = source.platform },
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        if (selected.body.isNotBlank()) {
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
                                    selected.body,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    color = p.text2,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        CatPrimaryButton(
                            text = "下载 APK（${selected.platform}）",
                            onClick = { openUrl(selected.apkUrl ?: selected.pageUrl) },
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "将通过浏览器下载安装包，完成后点击安装；首次安装需允许「未知应用」",
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = p.text3,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CatTextAction(
                                text = "打开发行页（${selected.platform}）",
                                onClick = { openUrl(selected.pageUrl) },
                            )
                        }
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

/** 项目地址行：平台名 + 可选中复制的链接 + 复制/打开操作。 */
@Composable
private fun ProjectAddressRow(
    label: String,
    url: String,
    copied: Boolean,
    onCopy: () -> Unit,
    onOpen: () -> Unit,
) {
    val p = LocalPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            fontSize = 12.sp,
            color = p.text3,
            modifier = Modifier.width(44.dp),
        )
        SelectionContainer(Modifier.weight(1f)) {
            Text(
                url,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = p.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        CatTextAction(text = if (copied) "已复制" else "复制", onClick = onCopy)
        Spacer(Modifier.width(4.dp))
        CatTextAction(text = "打开", onClick = onOpen)
    }
}

/** 下载源切换小胶囊。 */
@Composable
private fun SourceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val p = LocalPalette.current
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) p.primary else p.bg)
            .then(
                if (selected) Modifier
                else Modifier.border(1.dp, p.hairline, RoundedCornerShape(999.dp)),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            fontSize = 12.sp,
            color = if (selected) p.onPrimary else p.text2,
        )
    }
}
