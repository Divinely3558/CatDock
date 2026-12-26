package com.catdock.app.ui.profile

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catdock.app.data.ReleaseSource
import com.catdock.app.data.UpdateChecker
import com.catdock.app.ui.components.CatDialog
import com.catdock.app.ui.components.CatDialogActions
import com.catdock.app.ui.theme.LocalPalette

/**
 * 启动时发现新版本的自动弹窗：内嵌完整下载面板，底部提供全局「忽略更新」勾选。
 *
 * 勾选后由 [onIgnoreChange] 持久化关闭自动更新提示（对所有新版本生效），
 * 之后启动不再主动弹窗；用户仍可在「我的 → 关于」里手动检查更新，
 * 也可在「外观」设置里重新打开自动更新提示。
 *
 * @param onIgnoreChange 勾选状态变化：true=已忽略（关闭自动提示），false=恢复提示
 * @param onLater 关闭弹窗（未勾选忽略时下次启动仍会弹）
 */
@Composable
fun AutoUpdateDialog(
    sources: List<ReleaseSource>,
    onIgnoreChange: (ignored: Boolean) -> Unit,
    onLater: () -> Unit,
) {
    val p = LocalPalette.current
    val version = sources.firstOrNull()?.tagName?.let { UpdateChecker.normalizeTag(it) } ?: ""
    var ignored by remember { mutableStateOf(false) }

    CatDialog(onDismiss = onLater) {
        androidx.compose.foundation.layout.Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 18.dp),
        ) {
            Text(
                "发现新版本 v$version",
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                color = p.text,
            )
            Spacer(Modifier.height(12.dp))
            UpdateDownloadPanel(sources = sources)
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = ignored,
                    onCheckedChange = { checked ->
                        ignored = checked
                        onIgnoreChange(checked)
                    },
                    colors = CheckboxDefaults.colors(
                        checkedColor = p.primary,
                        uncheckedColor = p.text3,
                        checkmarkColor = p.onPrimary,
                    ),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    "忽略更新，不再自动提示新版本",
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 12.sp,
                    color = p.text2,
                )
            }
        }
        CatDialogActions(
            confirmText = "稍后",
            onConfirm = onLater,
            dismissText = null,
        )
    }
}
