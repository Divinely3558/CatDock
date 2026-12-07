package com.catdock.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.catdock.app.ui.theme.LocalPalette
import com.catdock.app.ui.theme.LocalSpec
import com.catdock.app.ui.theme.catGroupShape
import kotlin.math.roundToInt

/**
 * 布局基元：分组块 / 行 / 发丝线 / 组标题 / 导航栏 / 标签栏 / 底部面板。
 * 容器纪律：页面底色 + 最多一层白色分组块，行内不再套圆角容器。
 */

// ---------- 分组 ----------

/**
 * 白色分组块。
 * [plain] = true 跟随微信列表：通栏白块、无圆角（页面用）；
 * 否则为 8dp 圆角卡片（弹窗 / 底部面板内用）。
 */
@Composable
fun CatGroup(
    modifier: Modifier = Modifier,
    plain: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    val shape = if (plain) RectangleShape else catGroupShape()
    Column(modifier.fillMaxWidth().clip(shape).background(p.surface), content = content)
}

/** 组内发丝线：0.5dp、左缩 16dp */
@Composable
fun CatDivider(modifier: Modifier = Modifier, indent: Dp = 16.dp) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = indent)
            .height(spec.hairline.dp)
            .background(p.hairline),
    )
}

/** 组标题：14sp 次要色，左 16dp，上 16dp、下 6dp */
@Composable
fun CatSectionHeader(text: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    Text(
        text,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = spec.rowPadding.dp,
                end = spec.rowPadding.dp,
                top = 16.dp,
                bottom = 6.dp,
            ),
        fontSize = 14.sp,
        color = p.text2,
    )
}

/** 组脚注：13sp 次要色，左 16dp，上 6dp */
@Composable
fun CatGroupFooter(text: String, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    Text(
        text,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = spec.rowPadding.dp,
                end = spec.rowPadding.dp,
                top = 6.dp,
                bottom = 4.dp,
            ),
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = p.text2,
    )
}

// ---------- 行 ----------

/** 标准行：单行 56dp / 双行 72dp，整行可点，右侧最多一个动作 */
@Composable
fun CatCell(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color? = null,
    icon: ImageVector? = null,
    chevron: Boolean = false,
    danger: Boolean = false,
    enabled: Boolean = true,
    showDivider: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (subtitle != null) spec.rowHeightDouble.dp else spec.rowHeight.dp)
                .catPressable(onClick = onClick, enabled = enabled, onLongClick = onLongClick)
                .padding(horizontal = spec.rowPadding.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spec.rowGap.dp),
        ) {
            icon?.let {
                Icon(it, contentDescription = null, modifier = Modifier.size(spec.iconSize.dp), tint = p.primary)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontSize = if (subtitle != null) 16.sp else 17.sp,
                    color = when {
                        danger -> p.danger
                        enabled -> p.text
                        else -> p.text3
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, fontSize = 14.sp, color = p.text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            value?.let {
                Text(
                    it,
                    fontSize = 14.sp,
                    color = valueColor ?: p.text2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            trailing?.invoke()
            if (chevron) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    modifier = Modifier.size(spec.chevronSize.dp),
                    tint = p.text3,
                )
            }
        }
        if (showDivider) CatDivider()
    }
}

// ---------- 导航栏 ----------

/**
 * 通栏白底导航栏：左返回 / 中标题 / 右最多一个操作，底部 0.5dp 发丝线。
 * [center] = true 时标题居中（二级页），否则左对齐（一级页）。
 */
@Composable
fun CatNavBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    center: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    Column(modifier.fillMaxWidth().background(p.surface).statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(spec.navHeight.dp)) {
            Row(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = if (onBack != null) 4.dp else spec.rowPadding.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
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
                } else {
                    leading?.invoke()
                }
                if (!center) {
                    Spacer(Modifier.width(8.dp))
                    Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium, color = p.text, maxLines = 1)
                }
            }
            if (center) {
                Text(
                    title,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = p.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = { actions?.invoke(this) },
            )
        }
        Box(Modifier.fillMaxWidth().height(spec.hairline.dp).background(p.hairline))
    }
}

/** 导航栏右侧图标动作：24dp 图标 + 44dp 热区 */
@Composable
fun CatNavAction(
    icon: ImageVector,
    onClick: () -> Unit,
    contentDescription: String? = null,
    tint: Color = LocalPalette.current.text,
) {
    val spec = LocalSpec.current
    Box(
        Modifier.size(spec.minTouch.dp).catPressable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(spec.iconSize.dp), tint = tint)
    }
}

// ---------- 标签栏 ----------

data class CatTab(val label: String, val icon: ImageVector)

/** 通栏白底标签栏：顶部发丝线，图标 24dp + 文字 10sp，选中只变色 */
@Composable
fun CatTabBar(
    tabs: List<CatTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    dotIndices: Set<Int> = emptySet(),
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    Column(Modifier.fillMaxWidth().background(p.surface).navigationBarsPadding()) {
        Box(Modifier.fillMaxWidth().height(spec.hairline.dp).background(p.hairline))
        Row(Modifier.fillMaxWidth().height(spec.tabHeight.dp)) {
            tabs.forEachIndexed { index, tab ->
                val on = index == selected
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .catPressable(onClick = { onSelect(index) }),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                ) {
                    Box {
                        Icon(
                            tab.icon,
                            contentDescription = tab.label,
                            modifier = Modifier.size(spec.iconSize.dp),
                            tint = if (on) p.primary else p.text2,
                        )
                        if (index in dotIndices) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 1.dp)
                                    .size(8.dp)
                                    .background(p.danger, RoundedCornerShape(50)),
                            )
                        }
                    }
                    Text(
                        tab.label,
                        fontSize = 10.sp,
                        color = if (on) p.primary else p.text2,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// ---------- 底部面板 ----------

/**
 * 通用底部面板：底色 bg、顶部 12dp 圆角、遮罩 50%、上滑 240ms。
 * [heightFraction] < 1 时固定占屏幕高度比例（新建任务这类表单面板）。
 * [scrollable] = true 时整列可滚动（动作面板）；表单面板自行管理内部滚动。
 */
@Composable
fun CatBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    heightFraction: Float = 1f,
    scrollable: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    // 部分 ROM 会把对话框内容限制在系统栏以内，窗口最底部会空出一条缝，
    // 缝里露出被遮罩压暗的页面（看上去就是面板下方的黑色阴影）。用窗口背景补成面板底色。
    val bottomFill = remember { BottomFillDrawable() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        // Dialog 自己的 WindowInsets 在部分机型/系统版本上会返回 0，
        // 导致面板贴到屏幕物理底部、最后一行按钮被系统导航栏盖住。
        // 这里统一从 Activity 窗口读真实导航栏高度，并强制面板窗口铺满全屏。
        val view = LocalView.current
        val navBottom = rememberWindowNavigationBarBottom()
        SideEffect {
            // Compose 新版里 view.parent 不再是 DialogWindowProvider，转换会静默失败，
            // 所以直接从 Context 链里找 Dialog，拿到它真正的窗口
            val dialogWindow = view.context.findDialogWindow()
                ?: (view.parent as? DialogWindowProvider)?.window
            dialogWindow?.apply {
                // 对话框窗口默认按系统栏内缩（实测 [0,107][1080,2352]），面板底部就会
                // 在标签栏上方留一条被压暗的缝。这里让它不参考任何系统栏 inset 并铺满整屏。
                WindowCompat.setDecorFitsSystemWindows(this, false)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    attributes = attributes.apply { fitInsetsTypes = 0 }
                }
                addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
                addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
                setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
                setGravity(Gravity.BOTTOM)
                setBackgroundDrawable(bottomFill)
            }
        }
        var shown by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { shown = true }
        // 面板窗口已在上面强制铺满整屏，容器高度就是屏幕高度：
        // 面板按它的比例定高、贴底摆放，底部再让出系统导航栏的高度即可。
        var containerHeightPx by remember { mutableIntStateOf(0) }
        val density = LocalDensity.current
        SideEffect {
            if (view.height > 0 && view.height != containerHeightPx) containerHeightPx = view.height
            bottomFill.contentView = view
            bottomFill.fillColor = p.bg.toArgb()
        }
        val sheetMax = with(density) {
            (containerHeightPx * heightFraction.coerceIn(0.1f, 1f)).toDp()
        }
        val heightModifier = when {
            containerHeightPx <= 0 -> Modifier
            heightFraction < 1f -> Modifier.height(sheetMax)
            else -> Modifier.heightIn(max = sheetMax)
        }
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(p.scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            AnimatedVisibility(
                visible = shown,
                enter = slideInVertically(tween(240)) { it } + fadeIn(tween(240)),
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            ) {
                Column(
                    modifier
                        .fillMaxWidth()
                        .then(heightModifier)
                        .clip(RoundedCornerShape(topStart = spec.sheetRadius.dp, topEnd = spec.sheetRadius.dp))
                        .background(p.bg)
                        .padding(bottom = navBottom)
                        .imePadding(),
                ) {
                    if (scrollable) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false)
                                .verticalScroll(rememberScrollState()),
                            content = content,
                        )
                    } else {
                        content()
                    }
                }
            }
        }
    }
}

data class CatSheetAction(val label: String, val danger: Boolean = false, val onClick: () -> Unit)

/** 微信式动作面板：标题 + 操作组 + 独立「取消」组 */
@Composable
fun CatActionSheet(
    onDismiss: () -> Unit,
    actions: List<CatSheetAction>,
    title: String? = null,
    subtitle: String? = null,
    onSubtitleClick: (() -> Unit)? = null,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    CatBottomSheet(onDismiss = onDismiss) {
        Spacer(Modifier.height(14.dp))
        if (title != null) {
            Text(
                title,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                fontSize = 13.sp,
                color = p.text2,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (subtitle != null) {
            Text(
                subtitle,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 4.dp)
                    .then(if (onSubtitleClick != null) Modifier.catPressable(onClick = onSubtitleClick) else Modifier)
                    .padding(vertical = 4.dp),
                fontSize = 12.sp,
                color = p.text3,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Column(Modifier.padding(horizontal = spec.screenPadding.dp)) {
            CatGroup {
                actions.forEachIndexed { index, action ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = spec.rowHeight.dp)
                            .catPressable(onClick = action.onClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            action.label,
                            fontSize = 17.sp,
                            color = if (action.danger) p.danger else p.text,
                            maxLines = 1,
                        )
                    }
                    if (index != actions.lastIndex) CatDivider(indent = 0.dp)
                }
            }
            Spacer(Modifier.height(8.dp))
            CatGroup {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = spec.rowHeight.dp)
                        .catPressable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("取消", fontSize = 17.sp, color = p.text)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * 从 Activity 窗口读取真实导航栏高度（px）。
 * Dialog 内部通过 CompositionLocal 取到的 insets 在部分 ROM 上为 0，不能用来避让底部按钮。
 */
@Composable
private fun rememberWindowNavigationBarBottom(): Dp {
    val view = LocalView.current
    var px by remember { mutableStateOf(0) }
    SideEffect {
        val decor = view.context.findActivity()?.window?.decorView ?: view.rootView
        val insets = ViewCompat.getRootWindowInsets(decor)
        px = insets?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: px
    }
    return with(LocalDensity.current) { px.toDp() }
}

private fun Context.findActivity(): Activity? {
    var ctx: Context = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/** 从 Context 链里找到承载当前内容的 Dialog，从而拿到它真正的窗口 */
private tailrec fun Context.findDialogWindow(): Window? = when (this) {
    is android.app.Dialog -> window
    is ContextWrapper -> baseContext.findDialogWindow()
    else -> null
}

/** 只把窗口最底部若干像素填成指定颜色（其余透明），用来补对话框内容被系统栏内缩留下的缝 */
private class BottomFillDrawable : Drawable() {
    private val paint = android.graphics.Paint()
    private val contentLoc = IntArray(2)
    private val decorLoc = IntArray(2)

    var contentView: View? = null
    var fillColor: Int = 0
        set(value) {
            if (field != value) {
                field = value
                invalidateSelf()
            }
        }

    override fun draw(canvas: Canvas) {
        // 绘制时实时算缝隙，避免组合/布局时序导致算到 0
        val view = contentView ?: return
        view.getLocationOnScreen(contentLoc)
        val decor = view.rootView
        decor.getLocationOnScreen(decorLoc)
        val gap = (decorLoc[1] + decor.height) - (contentLoc[1] + view.height)
        if (gap <= 0) return
        paint.color = fillColor
        canvas.drawRect(
            0f,
            (bounds.height() - gap).toFloat(),
            bounds.width().toFloat(),
            bounds.height().toFloat(),
            paint,
        )
    }

    override fun setAlpha(alpha: Int) = Unit

    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
