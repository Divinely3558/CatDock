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
 * 启动自动更新的更新说明弹窗：只展示本次版本更新内容，限高滚动，避免弹窗被长说明撑高。
 *
 * 底部「下载更新」进入下载弹窗；左按钮在启动流程里是「忽略该版本」（记住该版本不再自动弹），
 * 「我的 → 版本」里只读说明，[onDownload] 传 null，左按钮为「关闭」。
 *
 * @param dismissLabel 左按钮文案，启动流程传「忽略该版本」
 */
@Composable
fun ReleaseNotesDialog(
    sources: List<ReleaseSource>,
    onDismiss: () -> Unit,
    onDownload: (() -> Unit)? = null,
    dismissLabel: String = "关闭",
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val context = LocalContext.current
    val version = sources.firstOrNull()?.tagName?.let { UpdateChecker.normalizeTag(it) } ?: ""
    val body = sources.firstOrNull()?.body.orEmpty()
    val pageUrl = sources.firstOrNull()?.pageUrl
    val maxContentHeight = (LocalConfiguration.current.screenHeightDp * 0.6f).dp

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
                if (pageUrl != null) {
                    CatTextAction(
                        text = "发行页",
                        onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(pageUrl))) }
                        },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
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
        if (onDownload != null) {
            CatDialogActions(
                confirmText = "下载更新",
                onConfirm = onDownload,
                dismissText = dismissLabel,
                onDismiss = onDismiss,
            )
        } else {
            CatDialogActions(
                confirmText = "关闭",
                onConfirm = onDismiss,
                dismissText = null,
                secondaryConfirm = true,
            )
        }
    }
}

/**
 * 下载安装弹窗：只放下载面板（双源切换 / 进度 / SHA256 校验 / 唤起安装器），
 * 不含更新说明长文，弹窗保持紧凑。
 */
@Composable
fun UpdateDownloadDialog(
    sources: List<ReleaseSource>,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    val version = sources.firstOrNull()?.tagName?.let { UpdateChecker.normalizeTag(it) } ?: ""
    val maxContentHeight = (LocalConfiguration.current.screenHeightDp * 0.8f).dp

    CatDialog(onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = maxContentHeight)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
        ) {
            Text(
                "下载更新 v$version",
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = p.text,
            )
            Spacer(Modifier.height(12.dp))
            UpdateDownloadPanel(sources = sources, showNotes = false)
        }
        CatDialogActions(
            confirmText = "关闭",
            onConfirm = onDismiss,
            dismissText = null,
            secondaryConfirm = true,
        )
    }
}
