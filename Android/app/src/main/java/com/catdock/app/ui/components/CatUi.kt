package com.catdock.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.tooling.preview.Preview
import com.catdock.app.data.ThemeMode
import com.catdock.app.ui.theme.CatdockTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import com.catdock.app.ui.theme.catDialogShape
import kotlinx.coroutines.delay

/**
 * 控件层：按压反馈 / 按钮 / 开关 / 进度 / 表单行 / 弹窗 / 提示条 / 空态 / 骨架。
 * 全部走 LocalPalette + LocalSpec；无渐变、无阴影、无模糊、无描边卡片。
 */

// ---------- 按压反馈 ----------

/** 行或小控件按压：底色 100ms 变浅灰，不缩放；可同时挂长按 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.catPressable(
    onClick: (() -> Unit)?,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
): Modifier {
    if (onClick == null && onLongClick == null) return this
    val p = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by animateColorAsState(
        if (enabled && pressed) p.hairline else Color.Transparent,
        tween(100),
        label = "catPress",
    )
    return this
        .background(bg)
        .combinedClickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onLongClick = onLongClick,
            onClick = { onClick?.invoke() },
        )
}

// ---------- 状态 ----------

/** 6dp 状态点：只做点缀，不承载文字 */
@Composable
fun CatDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(6.dp).background(color, CircleShape))
}

/** 状态文字 13sp；需要时前置 6dp 圆点 */
@Composable
fun CatStatusText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = LocalPalette.current.text2,
    dot: Color? = null,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (dot != null) CatDot(dot)
        Text(text, fontSize = 13.sp, color = color, maxLines = 1)
    }
}

/** 顶栏健康点：检测中=灰 / 正常=藏蓝 / 异常=酒莓 */
@Composable
fun HealthDot(state: HealthState, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val color = when (state) {
        HealthState.CHECKING -> p.text3
        HealthState.OK -> p.primary
        HealthState.BAD -> p.danger
        HealthState.NEW_MESSAGE -> p.danger
    }
    Box(modifier.size(8.dp).background(color, CircleShape))
}

enum class HealthState { CHECKING, OK, BAD, NEW_MESSAGE }

/**
 * 数字用等宽字形（tabular-nums）：进度、排队位轮询刷新时字宽不等会让整行左右跳。
 */
@Composable
fun catNumeric(size: Int, color: Color, weight: FontWeight = FontWeight.Normal): TextStyle =
    TextStyle(
        fontSize = size.sp,
        color = color,
        fontWeight = weight,
        fontFeatureSettings = "tnum",
    )

// ---------- 进度 ----------

/** 2dp 纯色进度线：轨道发丝灰、进度藏蓝，无圆角端点、无流光 */
@Composable
fun CatProgress(fraction: Float, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val target = if (fraction.isNaN()) 0f else fraction.coerceIn(0f, 1f)
    val width by animateFloatAsState(target, tween(300), label = "progress")
    val track = RoundedCornerShape(2.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(track)
            .background(p.hairline),
    ) {
        Box(
            Modifier
                .fillMaxWidth(width)
                .height(4.dp)
                .clip(track)
                .background(p.primary),
        )
    }
}

// ---------- 按钮 ----------

/** 主按钮：通栏 48dp、8dp 圆角、墨蓝底白字；禁用态灰底灰字 */
@Composable
fun CatPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val active = enabled && !loading
    val bg = if (active) p.primary else p.hairline
    val fg = if (active) p.onPrimary else p.text3
    // 胶囊按钮：两端完整半圆
    val shape = CircleShape
    // 按压叠色：亮色用黑、暗色用白，保证两种主题下都有可见反馈
    val pressTint = if (p.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f)
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = spec.buttonHeight.dp)
            .clip(shape)
            .background(bg)
            .then(
                if (pressed && active) Modifier.background(pressTint, shape)
                else Modifier,
            )
            .clickable(interactionSource = interaction, indication = null, enabled = active, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = fg)
            }
            Text(text, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1)
        }
    }
}

/** 行内文字动作：藏蓝 / 酒莓，无底无边，热区 44dp */
@Composable
fun CatTextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
) {
    val p = LocalPalette.current
    val color = when {
        !enabled -> p.text3
        danger -> p.danger
        else -> p.primary
    }
    Box(
        modifier
            .heightIn(min = 44.dp)
            .catPressable(onClick = onClick, enabled = enabled)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 16.sp, color = color, maxLines = 1)
    }
}

// ---------- 开关 ----------

/** 微信式开关：51×31 胶囊，关闭发丝灰、开启藏蓝，滑块 27dp 白，无阴影 */
@Composable
fun CatSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val shift by animateFloatAsState(if (checked) 20f else 0f, tween(200), label = "knob")
    val track by animateColorAsState(if (checked) p.primary else p.hairline, tween(150), label = "track")
    Box(
        modifier
            .heightIn(min = spec.minTouch.dp)
            .widthIn(min = spec.minTouch.dp)
            .catPressable(onClick = { onCheckedChange(!checked) })
            .padding(horizontal = 2.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .size(width = 51.dp, height = 31.dp)
                .clip(CircleShape)
                .background(track)
                .padding(2.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .size(27.dp)
                    .offset(x = shift.dp)
                    .clip(CircleShape)
                    // 滑块两主题均为白色，避免暗色下深色滑块融进轨道
                    .background(p.onPrimary),
            )
        }
    }
}

// ---------- 表单行 ----------

/** 表单行：标签在左（固定 88dp），输入在右，无独立输入框描边；聚焦时行底 1dp 藏蓝 */
@Composable
fun CatFormCell(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    readOnly: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
    labelWidth: Dp = 88.dp,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = spec.rowHeight.dp)
            .drawBehind {
                if (focused) {
                    val y = size.height - 0.5.dp.toPx()
                    drawLine(p.primary, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
            }
            .padding(horizontal = spec.rowPadding.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spec.rowGap.dp),
    ) {
        Text(
            label,
            fontSize = 16.sp,
            color = if (enabled) p.text else p.text3,
            maxLines = 1,
            modifier = Modifier.width(labelWidth),
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            readOnly = readOnly,
            singleLine = true,
            textStyle = TextStyle(fontSize = 16.sp, color = if (enabled) p.text else p.text2),
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            cursorBrush = SolidColor(p.primary),
            interactionSource = interaction,
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(placeholder, fontSize = 14.sp, color = p.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            },
        )
        trailing?.invoke()
    }
}

/** 多行输入：独占一组，标签在上，高度自适应（最小 96dp） */
@Composable
fun CatFormArea(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    minHeight: Dp = 96.dp,
    enabled: Boolean = true,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val interaction = remember { MutableInteractionSource() }
    Column(modifier.fillMaxWidth().padding(horizontal = spec.rowPadding.dp, vertical = 12.dp)) {
        Text(label, fontSize = 13.sp, color = p.text2)
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            textStyle = TextStyle(fontSize = 16.sp, color = p.text, lineHeight = 22.sp),
            cursorBrush = SolidColor(p.primary),
            interactionSource = interaction,
            modifier = Modifier.fillMaxWidth().heightIn(min = minHeight),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty()) Text(placeholder, fontSize = 14.sp, color = p.text3)
                    inner()
                }
            },
        )
    }
}

// ---------- 弹窗 ----------

/** 居中弹窗外框：最大 296dp、主题底色、dialogRadius 圆角、发丝描边，无关闭叉号 */
@Composable
fun CatDialog(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val shape = catDialogShape()
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .widthIn(max = spec.dialogMaxWidth.dp)
                    .fillMaxWidth()
                    .then(
                        if (p.isDark) Modifier
                        else Modifier.shadow(20.dp, shape, ambientColor = p.cardShadow, spotColor = p.cardShadow),
                    )
                    .clip(shape)
                    .background(p.surface)
                    // 浅色/深色统一走发丝描边，与卡片分层方式一致
                    .border(1.dp, p.hairline, shape),
                content = content,
            )
        }
    }
}

/** 弹窗按钮：胶囊底、主题色，主次分明 */
@Composable
private fun DialogActionPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bg: Color,
    fg: Color,
    borderColor: Color? = null,
    enabled: Boolean = true,
) {
    val p = LocalPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = CircleShape
    val pressTint = if (p.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
    Box(
        modifier
            .height(44.dp)
            .clip(shape)
            .background(bg)
            .then(if (borderColor != null) Modifier.border(1.dp, borderColor, shape) else Modifier)
            .then(if (pressed && enabled) Modifier.background(pressTint, shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1)
    }
}

/** 弹窗按钮区：左右两枚胶囊按钮，主按钮主题色、次按钮描边，与页面按钮同语言 */
@Composable
fun CatDialogActions(
    confirmText: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    dismissText: String? = "取消",
    onDismiss: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
    danger: Boolean = false,
    /** 单按钮弹窗（如「关闭」）用次按钮样式，避免和弹窗内的主操作按钮撞色 */
    secondaryConfirm: Boolean = false,
) {
    val p = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dismissText != null && onDismiss != null) {
            DialogActionPill(
                text = dismissText,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                bg = p.bg,
                fg = p.text,
                borderColor = p.hairline,
            )
        }
        DialogActionPill(
            text = confirmText,
            onClick = onConfirm,
            modifier = Modifier.weight(1f),
            bg = when {
                !confirmEnabled -> p.hairline
                danger -> p.danger
                secondaryConfirm -> p.bg
                else -> p.primary
            },
            fg = when {
                !confirmEnabled -> p.text3
                secondaryConfirm && !danger -> p.text
                else -> p.onPrimary
            },
            borderColor = if (secondaryConfirm && confirmEnabled) p.hairline else null,
            enabled = confirmEnabled,
        )
    }
}

/** 微信式确认弹窗：标题 + 一句说明 + 左右两个胶囊按钮 */
@Composable
fun CatAlertDialog(
    title: String,
    message: String? = null,
    confirmText: String = "确定",
    dismissText: String = "取消",
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    CatDialog(onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = p.text, textAlign = TextAlign.Center)
            if (message != null) {
                Spacer(Modifier.height(8.dp))
                Text(message, fontSize = 14.sp, lineHeight = 20.sp, color = p.text2, textAlign = TextAlign.Center)
            }
        }
        CatDialogActions(
            confirmText = confirmText,
            onConfirm = onConfirm,
            dismissText = dismissText,
            onDismiss = onDismiss,
            danger = danger,
        )
    }
}

// ---------- 提示条 ----------

/** 一条提示：error 时文字前加「失败：」，外观不变 */
data class CatToast(val text: String, val error: Boolean = false)

class CatToastState {
    var message by mutableStateOf<CatToast?>(null)
        private set
    var nonce by mutableStateOf(0L)
        private set

    fun show(toast: CatToast) {
        message = toast
        nonce = System.nanoTime()
    }

    fun dismiss() {
        message = null
    }
}

@Composable
fun rememberCatToastState(): CatToastState = remember { CatToastState() }

/** 居中深色短提示：2 秒消失，不占布局 */
@Composable
fun CatToastHost(state: CatToastState, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val current = state.message
    val nonce = state.nonce
    var last by remember { mutableStateOf(CatToast("", false)) }
    if (current != null) last = current

    LaunchedEffect(nonce) {
        if (current != null) {
            delay(2000L)
            if (state.nonce == nonce) state.dismiss()
        }
    }

    Box(modifier.fillMaxSize().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = current != null,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(p.toastBg)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            ) {
                Text(
                    (if (last.error) "失败：" else "") + last.text,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                )
            }
        }
    }
}

// ---------- 空态与骨架 ----------

/** 空态：纯文字 + 单色图标，不套卡片、不配插画 */
@Composable
fun CatEmptyState(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    val p = LocalPalette.current
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = p.text3)
        Spacer(Modifier.height(4.dp))
        Text(text, fontSize = 15.sp, color = p.text2, textAlign = TextAlign.Center)
        hint?.let { Text(it, fontSize = 13.sp, color = p.text3, textAlign = TextAlign.Center) }
    }
}

/**
 * 错误占位：单色图标 + 错误文案 + 重试按钮。
 * 仅用于首次加载失败；轮询中的瞬时失败仍走 Toast，不打断已有列表。
 */
@Composable
fun CatErrorState(
    icon: ImageVector,
    text: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    retryText: String = "重试",
) {
    val p = LocalPalette.current
    Column(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(48.dp), tint = p.text3)
        Spacer(Modifier.height(4.dp))
        Text(text, fontSize = 15.sp, color = p.text2, textAlign = TextAlign.Center)
        hint?.let { Text(it, fontSize = 13.sp, color = p.text3, textAlign = TextAlign.Center) }
        Spacer(Modifier.height(10.dp))
        CatPrimaryButton(
            text = retryText,
            onClick = onRetry,
            modifier = Modifier.width(128.dp),
        )
    }
}

/** 加载骨架：白分组块内灰条呼吸，1.1s */
@Composable
fun CatSkeleton(rows: Int = 5, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val transition = rememberInfiniteTransition(label = "skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(tween(1100), repeatMode = RepeatMode.Reverse),
        label = "pulse",
    )
    Column(modifier.fillMaxWidth().background(p.surface)) {
        repeat(rows) { i ->
            Column(
                Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.55f)
                        .height(15.dp)
                        .background(p.hairline.copy(alpha = pulse), RoundedCornerShape(4.dp)),
                )
                Box(
                    Modifier
                        .fillMaxWidth(0.85f)
                        .height(13.dp)
                        .background(p.hairline.copy(alpha = pulse), RoundedCornerShape(4.dp)),
                )
            }
            if (i != rows - 1) CatDivider()
        }
    }
}

/** 头像：方形 6dp 圆角，墨蓝淡底 + 墨蓝首字母 */
@Composable
fun CatAvatar(name: String, size: Dp, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Box(
        modifier.size(size).clip(RoundedCornerShape(6.dp)).background(p.primary.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1).uppercase(),
            fontSize = (size.value * 0.38f).sp,
            fontWeight = FontWeight.Medium,
            color = p.primary,
        )
    }
}

// ---------- 公共组件预览（浅色 / 深色） ----------

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun CatUiLightPreview() {
    CatdockTheme(themeMode = ThemeMode.LIGHT) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CatPrimaryButton(text = "主按钮", onClick = {})
            CatPrimaryButton(text = "提交中…", onClick = {}, loading = true)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CatSwitch(checked = true, onCheckedChange = {})
                CatSwitch(checked = false, onCheckedChange = {})
            }
            CatEmptyState(icon = Icons.Filled.Download, text = "暂无任务", hint = "点右下角按钮新建下载任务")
            CatErrorState(icon = Icons.Filled.Warning, text = "加载失败", onRetry = {})
        }
    }
}

@Preview(showBackground = true, widthDp = 360)
@Composable
private fun CatUiDarkPreview() {
    CatdockTheme(themeMode = ThemeMode.DARK) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CatPrimaryButton(text = "主按钮", onClick = {})
            CatPrimaryButton(text = "提交中…", onClick = {}, loading = true)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CatSwitch(checked = true, onCheckedChange = {})
                CatSwitch(checked = false, onCheckedChange = {})
            }
            CatEmptyState(icon = Icons.Filled.Download, text = "暂无任务", hint = "点右下角按钮新建下载任务")
            CatErrorState(icon = Icons.Filled.Warning, text = "加载失败", onRetry = {})
        }
    }
}
