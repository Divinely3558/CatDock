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
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.catdock.app.data.ThemeMode
import com.catdock.app.ui.theme.CatdockTheme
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
 * 分组块。
 * · [plain] = true（页面级）：现代卡片——左右 16dp 边距、[BentoSpec.cardRadius] 圆角、
 *   柔和投影（深色用 1dp 描边分层）；
 * · 默认（弹窗 / 底部面板内）：[BentoSpec.groupRadius] 圆角内层块，无外边距与投影。
 */
@Composable
fun CatGroup(
    modifier: Modifier = Modifier,
    plain: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    if (plain) {
        val shape = RoundedCornerShape(spec.cardRadius.dp)
        Column(
            modifier
                .fillMaxWidth()
                .padding(horizontal = spec.screenPadding.dp)
                .shadow(
                    spec.cardElevation.dp,
                    shape,
                    ambientColor = p.cardShadow,
                    spotColor = p.cardShadow,
                )
                .clip(shape)
                .background(p.surface)
                .then(
                    if (p.isDark) Modifier.border(1.dp, p.hairline, shape) else Modifier,
                ),
            content = content,
        )
    } else {
        Column(
            modifier
                .fillMaxWidth()
                .clip(catGroupShape())
                .background(p.surface),
            content = content,
        )
    }
}

/**
 * 现代卡片：圆角 surface + 柔和投影（深色描边），可选整卡点击。
 * 按压时轻微下沉（scale 0.985）并抬升投影，形成「浮起」反馈。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CatCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val shape = RoundedCornerShape(spec.cardRadius.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val elevation by animateDpAsState(
        targetValue = if (pressed && onClick != null) spec.cardElevationPressed.dp else spec.cardElevation.dp,
        animationSpec = tween(160),
        label = "cardElevation",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = tween(160),
        label = "cardScale",
    )
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation,
                shape,
                ambientColor = p.cardShadow,
                spotColor = p.cardShadow,
            )
            .clip(shape)
            .background(p.surface)
            .then(if (p.isDark) Modifier.border(1.dp, p.hairline, shape) else Modifier)
            .then(
                if (onClick != null || onLongClick != null) {
                    Modifier.combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onClick?.invoke() },
                        onLongClick = onLongClick,
                    )
                } else {
                    Modifier
                },
            ),
        content = content,
    )
}

/** 状态徽章配色类别 */
enum class BadgeKind { PRIMARY, SUCCESS, WARNING, DANGER, NEUTRAL }

/**
 * 胶囊状态徽章：语义色柔和底 + 同色深字，可选前置圆点。
 * 用于任务状态、运维状态等，替代旧的纯文字 / 彩色描边胶囊。
 */
@Composable
fun CatStatusBadge(
    text: String,
    kind: BadgeKind,
    modifier: Modifier = Modifier,
    dot: Boolean = false,
) {
    val p = LocalPalette.current
    val (bg, fg, dotColor) = when (kind) {
        BadgeKind.PRIMARY -> Triple(p.primarySoft, p.badgePrimary, p.primary)
        BadgeKind.SUCCESS -> Triple(p.successSoft, p.success, p.success)
        BadgeKind.WARNING -> Triple(p.warningSoft, p.warningStrong, p.warning)
        BadgeKind.DANGER -> Triple(p.dangerSoft, p.danger, p.danger)
        BadgeKind.NEUTRAL -> Triple(p.hairline, p.text2, p.text2)
    }
    Row(
        modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (dot) CatDot(dotColor)
        Text(
            text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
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
                // 图标置于主色柔和圆角底中，形成现代设置行
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(p.primarySoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        it,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = p.badgePrimary,
                    )
                }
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
    // 现代卡片风：顶栏与页面同底、无发丝线，让卡片浮在统一背景上
    Column(modifier.fillMaxWidth().background(p.bg).statusBarsPadding()) {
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

// ---------- 标签栏（迅雷式悬浮胶囊 + 选中药丸滑动高亮） ----------

data class CatTab(val label: String, val icon: ImageVector)

/**
 * 底部悬浮胶囊导航栏（参考迅雷）。
 *
 * 结构：外层底部仅留系统安全区；内层是高 [BentoSpec.tabHeight]、两端全圆角的白色
 * 悬浮胶囊（高不透明底 + 发丝描边近似磨砂）。选中项不是弹线，而是一块 [Palette.tabPill]
 * 柔和药丸高亮，包裹图标与文字，随 Tab 切换在各格之间平滑滑动。
 *
 * 动画规则：
 *  · 药丸左缘由单个 [Animatable] 驱动，[BentoSpec.tabAnimMs]、FastOutSlowInEasing；
 *    连续点击时新 animateTo 自动取消旧动画，不堆积、不抖动（防抖）；
 *  · 仅用户点击触发滑动；外部 selected 变化（切号、代码切换）直接吸附；
 *  · 导航动效按产品要求常开（[animationsEnabled] 保留参数，默认 true）；
 *  · Tab 按下整体轻微 scale 至 [BentoSpec.tabPressScale]，抬起回弹。
 */
@Composable
fun CatTabBar(
    tabs: List<CatTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    dotIndices: Set<Int> = emptySet(),
    animationsEnabled: Boolean = true,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val density = LocalDensity.current

    // 每个 Tab 在胶囊坐标系内的左缘 x 与宽度（px），首次布局完成后写入
    data class TabBounds(val left: Float, val width: Float)
    var bounds by remember { mutableStateOf<List<TabBounds>>(emptyList()) }
    // 药丸高亮左缘的唯一动画源（px）
    val pillX = remember { Animatable(0f) }
    // 最近一次由点击发起的选中项；用于区分「手动点击」与「外部代码切换」
    var manualTarget by remember { mutableStateOf<Int?>(null) }

    val insetPx = with(density) { spec.tabPillInset.dp.toPx() }

    // selected 变化的统一落点：仅当变化来自点击且开关开启时滑动，否则直接吸附。
    LaunchedEffect(selected, bounds, animationsEnabled) {
        val b = bounds.getOrNull(selected) ?: return@LaunchedEffect
        val target = b.left + insetPx
        val fromClick = manualTarget == selected
        manualTarget = null
        if (fromClick && animationsEnabled) {
            pillX.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = spec.tabAnimMs,
                    easing = FastOutSlowInEasing,
                ),
            )
        } else {
            pillX.snapTo(target)
        }
    }

    /** 点击入口：先登记为手动来源，再上报选中；selected 变化后由上面的 effect 驱动动画 */
    fun requestSelect(index: Int) {
        if (index == selected) return
        manualTarget = index
        onSelect(index)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = rememberSystemNavBarBottom()),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = spec.tabOuterMargin.dp)
                .height(spec.tabHeight.dp),
        ) {
            // 胶囊底色层：半透明 + 发丝描边，自身裁剪
            Box(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(spec.tabCornerRadius.dp))
                    // 高不透明半透明底模拟磨砂（真模糊为高耗持续渲染，按规范不做）
                    .background(p.surface.copy(alpha = if (p.isDark) 0.94f else 0.96f))
                    .border(
                        width = 1.dp,
                        color = p.hairline,
                        shape = RoundedCornerShape(spec.tabCornerRadius.dp),
                    ),
            )
            // 滑动的选中药丸（宽度取当前 Tab 格宽，动画期间各格等宽故无需变宽）
            val currentBounds = bounds.getOrNull(selected)
            if (bounds.size == tabs.size && currentBounds != null) {
                Box(
                    Modifier
                        .offset { IntOffset(pillX.value.roundToInt(), 0) }
                        .width(with(density) { (currentBounds.width - insetPx * 2f).toDp() })
                        .fillMaxHeight()
                        .padding(vertical = spec.tabPillInset.dp)
                        .clip(CircleShape)
                        .background(p.tabPill),
                )
            }
            Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { index, tab ->
                    TabItem(
                        tab = tab,
                        selected = index == selected,
                        badge = index in dotIndices,
                        onPress = { requestSelect(index) },
                        onMeasured = { left, width ->
                            bounds = bounds.toMutableList().also { list ->
                                if (list.size <= index) repeat(index + 1 - list.size) { list.add(TabBounds(0f, 0f)) }
                                list[index] = TabBounds(left, width)
                            }
                        },
                    )
                }
            }
        }
    }
}

/**
 * 单个 Tab：图标 + 文字整体按压缩放；颜色过渡与选中态同步。
 * 语义上标记为 Tab 并合并子节点描述，保证屏幕阅读器可识别选中状态。
 */
@Composable
private fun RowScope.TabItem(
    tab: CatTab,
    selected: Boolean,
    badge: Boolean,
    onPress: () -> Unit,
    onMeasured: (left: Float, width: Float) -> Unit,
) {
    val p = LocalPalette.current
    val spec = LocalSpec.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) spec.tabPressScale else 1f,
        animationSpec = tween(120),
        label = "tabPressScale",
    )
    // 迅雷式：选中主色，未选中接近正文黑（暗色为浅灰），靠药丸底 + 颜色双重区分
    val tint by animateColorAsState(
        targetValue = if (selected) p.primary else p.text,
        animationSpec = tween(200),
        label = "tabTint",
    )
    Column(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .onGloballyPositioned { coords ->
                // 相对胶囊 Row 的左缘 x 与宽度
                onMeasured(coords.positionInParent().x, coords.size.width.toFloat())
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClickLabel = tab.label,
                onClick = onPress,
            )
            .semantics { this.selected = selected },
        horizontalAlignment = Alignment.CenterHorizontally,
        // 图标与文字紧凑排列，在 64dp 胶囊内居中
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Box {
            Icon(
                tab.icon,
                contentDescription = tab.label,
                modifier = Modifier.size(spec.tabIconSize.dp),
                tint = tint,
            )
            if (badge) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 1.dp)
                        .size(8.dp)
                        .background(p.danger, CircleShape),
                )
            }
        }
        Text(
            tab.label,
            fontSize = spec.tabLabelSize.sp,
            lineHeight = spec.tabLabelSize.sp,
            color = tint,
            maxLines = 1,
        )
    }
}

// ---------- 导航栏预览（浅 / 深各一份） ----------

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun CatTabBarLightPreview() {
    CatdockTheme(themeMode = ThemeMode.LIGHT) {
        Box(Modifier.fillMaxSize().background(LocalPalette.current.bg)) {
            CatTabBar(
                tabs = listOf(
                    CatTab("任务", Icons.Filled.Download),
                    CatTab("聊天", Icons.AutoMirrored.Filled.Chat),
                    CatTab("我的", Icons.Filled.Person),
                ),
                selected = 0,
                onSelect = {},
                dotIndices = setOf(1),
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390)
@Composable
private fun CatTabBarDarkPreview() {
    CatdockTheme(themeMode = ThemeMode.DARK) {
        Box(Modifier.fillMaxSize().background(LocalPalette.current.bg)) {
            CatTabBar(
                tabs = listOf(
                    CatTab("任务", Icons.Filled.Download),
                    CatTab("聊天", Icons.AutoMirrored.Filled.Chat),
                    CatTab("我的", Icons.Filled.Person),
                ),
                selected = 1,
                onSelect = {},
                dotIndices = setOf(1),
                modifier = Modifier.align(Alignment.BottomCenter),
            )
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
        val navBottom = rememberSystemNavBarBottom()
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
        // 面板窗口已在上面强制铺满整屏，容器高度就是屏幕高度：
        // 面板按它的比例定高、贴底摆放，底部再让出系统导航栏的高度即可。
        val density = LocalDensity.current
        // 首帧即用 WindowMetrics 屏幕高度，避免高度从 0 跳到目标值造成面板「先一半再弹上来」
        val initialHeightPx = remember(view.context) { screenHeightPx(view.context) }
        var containerHeightPx by remember { mutableIntStateOf(initialHeightPx) }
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
            // 首帧高度/inset 已同步就绪，直接淡入即可；上滑位移动画在高度未就绪时会表现为
            // 「先显示一半、再弹上来」，故不再使用 slideInVertically
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(180)),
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
                        // 内容自行管理滚动（新建任务表单：内部 weight(1f) 表单区 + 固定底部按钮）。
                        // 必须提供占满剩余高度的 ColumnScope：直接 content() 时根 Column 按内容
                        // 自然高度测量，weight(1f) 不生效，内容超出固定面板高度会把底部按钮裁掉。
                        Column(Modifier.fillMaxWidth().weight(1f), content = content)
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
 * 读取真实系统导航栏高度（Dp），悬浮导航栏与底部面板共用。
 *
 * 不能只在 SideEffect 里读 Activity decorView：Android 15+ / 部分 ColorOS 版本上
 * 首次组合时 decor 的 rootWindowInsets 尚未就绪或返回 0（实测 Android 17 机型会把
 * 「取消」按钮顶到物理屏幕底边被手势条盖住）。这里：
 *  1. 同时从 Dialog 自身视图与 Activity decorView 两个来源读取，取较大值；
 *  2. 用 OnGlobalLayoutListener 在 insets 派发 / 布局完成后持续更新。
 */
@Composable
fun rememberSystemNavBarBottom(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    // 首帧同步取系统导航栏高度，避免初始 0 导致面板「先显示一半、过一会再弹上来」
    var px by remember { mutableStateOf(navBarInsetPx(view.context)) }

    fun View.navBarBottomPx(): Int = runCatching {
        ViewCompat.getRootWindowInsets(this)
            ?.getInsets(WindowInsetsCompat.Type.navigationBars())
            ?.bottom ?: 0
    }.getOrDefault(0)

    DisposableEffect(view) {
        val observer = android.view.ViewTreeObserver.OnGlobalLayoutListener {
            val candidates = listOfNotNull(
                view,
                view.context.findActivity()?.window?.decorView,
            )
            val bottom = candidates.maxOfOrNull { it.navBarBottomPx() } ?: 0
            if (bottom > 0) px = maxOf(px, bottom)
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(observer)
        onDispose {
            runCatching { view.viewTreeObserver.removeOnGlobalLayoutListener(observer) }
        }
    }
    return with(density) { px.toDp() }
}

/**
 * 同步读取导航栏 inset（px）。Android 11+ 用 WindowManager.currentWindowMetrics，
 * 它在组合首帧即可用，不依赖 rootWindowInsets 异步派发；低版本回退 decorView。
 */
/** 同步取当前窗口指标的屏幕高度（px），作为面板高度首帧初值 */
private fun screenHeightPx(context: Context): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.currentWindowMetrics?.bounds?.height() ?: 0
        }.getOrDefault(0)
    } else {
        context.resources.displayMetrics.heightPixels
    }
}

private fun navBarInsetPx(context: Context): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            wm?.currentWindowMetrics?.windowInsets
                ?.getInsets(WindowInsets.Type.navigationBars())?.bottom ?: 0
        }.getOrDefault(0)
    } else {
        val decor = context.findActivity()?.window?.decorView
        decor?.let {
            ViewCompat.getRootWindowInsets(it)
                ?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom
        } ?: 0
    }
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
