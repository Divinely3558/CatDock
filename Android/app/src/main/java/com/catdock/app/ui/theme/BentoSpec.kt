package com.catdock.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 尺寸配置表：边距、行高、圆角、发丝线集中在这里。
 * 页面只读语义字段，不写死数字。
 * 设计依据：docs/android-ui-wechat-redesign.md 第 3.3 节。
 */
data class BentoSpec(
    /** 页面左右边距 */
    val screenPadding: Float = 16f,
    /** 分组块之间留白 */
    val groupGap: Float = 8f,
    /** 单行行高 */
    val rowHeight: Float = 56f,
    /** 双行行高 */
    val rowHeightDouble: Float = 72f,
    /** 行内左右内边距 */
    val rowPadding: Float = 16f,
    /** 行内元素间距 */
    val rowGap: Float = 12f,
    /** 分组块圆角（弹窗/面板内） */
    val groupRadius: Float = 12f,
    /** 页面卡片圆角（现代卡片风） */
    val cardRadius: Float = 16f,
    /** 卡片投影高度（dp） */
    val cardElevation: Float = 2f,
    /** 卡片按压浮起高度（dp） */
    val cardElevationPressed: Float = 6f,
    /** 卡片之间的纵向间距 */
    val cardGap: Float = 10f,
    /** 控件圆角 */
    val controlRadius: Float = 10f,
    /** 底部面板顶部圆角 */
    val sheetRadius: Float = 20f,
    /** 弹窗圆角 */
    val dialogRadius: Float = 20f,
    /** 发丝线宽度 */
    val hairline: Float = 0.5f,
    /** 行首图标 */
    val iconSize: Float = 24f,
    /** 行尾 chevron */
    val chevronSize: Float = 16f,
    /** 最小触控热区 */
    val minTouch: Float = 44f,
    /** 主按钮高度 */
    val buttonHeight: Float = 48f,
    /** 主按钮圆角 */
    val buttonRadius: Float = 8f,
    /** 导航栏内容高度 */
    val navHeight: Float = 48f,
    /** 底部导航胶囊容器高度（不含系统安全区） */
    val tabHeight: Float = 64f,
    /** 底部导航胶囊左右外边距 */
    val tabOuterMargin: Float = 16f,
    /** 底部导航胶囊两端圆角（= 高度一半，全圆角胶囊） */
    val tabCornerRadius: Float = 32f,
    /** 选中药丸高亮相对 Tab 的内缩（左右/上下） */
    val tabPillInset: Float = 6f,
    /** 导航图标尺寸 */
    val tabIconSize: Float = 24f,
    /** 导航文字字号（sp） */
    val tabLabelSize: Float = 12f,
    /** Tab 按下缩放 */
    val tabPressScale: Float = 1.03f,
    /** 选中药丸滑动动画时长（ms） */
    val tabAnimMs: Int = 300,
    /** 弹窗最大宽度 */
    val dialogMaxWidth: Float = 296f,
)

private val Spec = BentoSpec()

fun specOf(): BentoSpec = Spec

val LocalPalette: ProvidableCompositionLocal<CatPalette> = compositionLocalOf { paletteOf() }
val LocalSpec: ProvidableCompositionLocal<BentoSpec> = compositionLocalOf { specOf() }

@Composable
fun bentoSpec(): BentoSpec = LocalSpec.current

/** 分组块 8dp 圆角 */
@Composable
fun catGroupShape(): Shape = RoundedCornerShape(LocalSpec.current.groupRadius.dp)

@Composable
fun catControlShape(): Shape = RoundedCornerShape(LocalSpec.current.controlRadius.dp)

/** 弹窗 / 底部面板 12dp 圆角 */
@Composable
fun catSheetShape(): Shape = RoundedCornerShape(LocalSpec.current.sheetRadius.dp)

@Composable
fun catDialogShape(): Shape = RoundedCornerShape(LocalSpec.current.dialogRadius.dp)

@Composable
fun bentoScreenPadding(): Dp = LocalSpec.current.screenPadding.dp
