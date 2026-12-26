package com.catdock.app.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.data.ReleaseSource
import com.catdock.app.data.UpdateChecker
import com.catdock.app.ui.components.CatDialog
import com.catdock.app.ui.components.CatDialogActions
import com.catdock.app.ui.components.CatTextAction
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec

/**
 * 更新弹窗：版本更新说明 + 就地下载。
 *
 * 点「下载更新」不再弹第二个窗口，直接在同一个弹窗里切换成下载面板
 * （双源切换 / 进度 / SHA256 校验 / 授权 / 重试），完成后唤起系统安装器。
 *
 * @param dismissLabel 左按钮文案；启动流程传「忽略该版本」（记住该版本不再自动弹），
 *   手动检查时用默认「关闭」
 */
@Composable
fun ReleaseNotesDialog(
    sources: List<ReleaseSource>,
    onDismiss: () -> Unit,
    dismissLabel: String? = null,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val context = LocalContext.current
    val version = sources.firstOrNull()?.tagName?.let { UpdateChecker.normalizeTag(it) } ?: ""
    val body = sources.firstOrNull()?.body.orEmpty()
    val pageUrl = sources.firstOrNull()?.pageUrl
    val maxContentHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp
    // 开始下载后就地展示进度，不再开新弹窗
    var downloading by remember { mutableStateOf(false) }

    CatDialog(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "版本更新 v$version",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    color = p.text,
                    modifier = Modifier.weight(1f),
                )
                if (pageUrl != null && !downloading) {
                    CatTextAction(
                        text = "发行页",
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl))) }
                        },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            if (downloading) {
                UpdateDownloadPanel(sources = sources, showNotes = false, autoStart = true)
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxContentHeight)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(spec.controlRadius.dp))
                        .background(p.bg)
                        .padding(12.dp),
                ) {
                    Text(
                        body.ifBlank { "本次更新暂无说明，可直接下载安装包体验新版本。" },
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = p.text2,
                    )
                }
            }
        }
        if (downloading) {
            CatDialogActions(
                confirmText = "关闭",
                onConfirm = onDismiss,
                dismissText = null,
                secondaryConfirm = true,
            )
        } else {
            CatDialogActions(
                confirmText = "下载更新",
                onConfirm = { downloading = true },
                dismissText = dismissLabel ?: "关闭",
                onDismiss = onDismiss,
            )
        }
    }
}
