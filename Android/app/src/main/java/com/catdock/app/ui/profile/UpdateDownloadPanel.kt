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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.data.ApkInstaller
import com.catdock.app.data.ReleaseSource
import com.catdock.app.ui.components.CatPrimaryButton
import com.catdock.app.ui.components.CatTextAction
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/** 关于弹窗内的下载安装 UI 状态。 */
private sealed interface DownloadUiState {
    data object Idle : DownloadUiState
    data class Running(val progress: ApkInstaller.Progress) : DownloadUiState
    data object Done : DownloadUiState
    data class NeedPermission(val settingsIntent: Intent) : DownloadUiState
    data class Failed(val message: String) : DownloadUiState
}

/**
 * 更新下载面板：双源切换 + 更新说明 + 应用内下载（SHA256 校验）+ 唤起安装。
 * 「关于」弹窗手动检查与启动时自动更新弹窗共用本组件。
 */
@Composable
fun UpdateDownloadPanel(
    sources: List<ReleaseSource>,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installer = remember { ApkInstaller(context.applicationContext) }

    var selectedPlatform by remember { mutableStateOf<String?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var pendingApk by remember { mutableStateOf<File?>(null) }
    var downloadState by remember { mutableStateOf<DownloadUiState>(DownloadUiState.Idle) }

    val selected = sources.firstOrNull { it.platform == selectedPlatform } ?: sources.first()
    val running = downloadState is DownloadUiState.Running

    fun openUrl(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

    fun startDownload(source: ReleaseSource) {
        downloadJob?.cancel()
        downloadState = DownloadUiState.Running(ApkInstaller.Progress(0, -1))
        downloadJob = scope.launch {
            val outcome = installer.downloadAndInstall(source) { progress ->
                downloadState = DownloadUiState.Running(progress)
            }
            when (outcome) {
                is ApkInstaller.Outcome.InstallerOpened -> {
                    pendingApk = outcome.file
                    downloadState = DownloadUiState.Done
                }

                is ApkInstaller.Outcome.NeedPermission -> {
                    pendingApk = outcome.file
                    downloadState = DownloadUiState.NeedPermission(outcome.settingsIntent)
                }

                is ApkInstaller.Outcome.Failed -> downloadState = DownloadUiState.Failed(outcome.message)
            }
        }
    }

    fun continueInstall() {
        val file = pendingApk ?: return
        when (val outcome = installer.continueInstall(file)) {
            is ApkInstaller.Outcome.InstallerOpened -> downloadState = DownloadUiState.Done
            is ApkInstaller.Outcome.NeedPermission ->
                downloadState = DownloadUiState.NeedPermission(outcome.settingsIntent)
            is ApkInstaller.Outcome.Failed -> downloadState = DownloadUiState.Failed(outcome.message)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        // 下载源切换：两个平台都有时才显示
        if (sources.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sources.forEach { source ->
                    SourceChip(
                        label = source.platform,
                        selected = source.platform == selected.platform,
                        enabled = !running,
                        onClick = { if (!running) selectedPlatform = source.platform },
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

        when (val dl = downloadState) {
            is DownloadUiState.Running -> Column(Modifier.fillMaxWidth()) {
                val fraction = if (dl.progress.total > 0) {
                    (dl.progress.downloaded.toFloat() / dl.progress.total).coerceIn(0f, 1f)
                } else {
                    null
                }
                if (fraction != null) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = p.primary,
                        trackColor = p.primarySoft,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = p.primary,
                        trackColor = p.primarySoft,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val label = if (dl.progress.total > 0) {
                        val percent =
                            (dl.progress.downloaded * 100 / dl.progress.total).coerceIn(0L, 100L)
                        "$percent% · ${formatMb(dl.progress.downloaded)} / ${formatMb(dl.progress.total)}"
                    } else {
                        "下载中… ${formatMb(dl.progress.downloaded)}"
                    }
                    Text(label, fontSize = 12.sp, color = p.text2)
                    Spacer(Modifier.weight(1f))
                    CatTextAction(
                        text = "取消",
                        onClick = {
                            downloadJob?.cancel()
                            downloadState = DownloadUiState.Idle
                        },
                    )
                }
            }

            is DownloadUiState.NeedPermission -> Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "需要先允许 CatDock 安装未知应用，授权后返回点击「继续安装」",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = p.warning,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CatPrimaryButton(
                        text = "前往授权",
                        modifier = Modifier.weight(1f),
                        onClick = { context.startActivity(dl.settingsIntent) },
                    )
                    CatPrimaryButton(
                        text = "继续安装",
                        modifier = Modifier.weight(1f),
                        onClick = { continueInstall() },
                    )
                }
            }

            is DownloadUiState.Failed -> Column(Modifier.fillMaxWidth()) {
                Text(dl.message, fontSize = 12.sp, lineHeight = 17.sp, color = p.danger)
                Spacer(Modifier.height(10.dp))
                CatPrimaryButton(text = "重试下载", onClick = { startDownload(selected) })
            }

            is DownloadUiState.Done -> Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = p.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        "安装包校验通过，已打开系统安装器，请在手机上确认安装",
                        fontSize = 12.sp,
                        color = p.text2,
                    )
                }
                Spacer(Modifier.height(8.dp))
                CatTextAction(text = "重新下载", onClick = { startDownload(selected) })
            }

            DownloadUiState.Idle -> {
                CatPrimaryButton(
                    text = "立即更新（${selected.platform}）",
                    onClick = { startDownload(selected) },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "应用内下载并自动校验 SHA256，完成后唤起安装器；首次安装需在系统弹窗授权",
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = p.text3,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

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

/** 字节数格式化为 MB，保留一位小数。 */
private fun formatMb(bytes: Long): String = "%.1f MB".format(bytes / 1024.0 / 1024.0)

/** 下载源切换小胶囊。 */
@Composable
private fun SourceChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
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
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            fontSize = 12.sp,
            color = when {
                selected -> p.onPrimary
                enabled -> p.text2
                else -> p.text3
            },
        )
    }
}
