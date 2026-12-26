package com.catdock.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.catdock.app.data.ThemeMode

/**
 * 语义色板（唯一颜色来源）。
 *
 *  · 结构层 bg / surface / hairline
 *  · 文字层 text / text2 / text3
 *  · 语义色 primary / accent / danger / warning
 *  · 导航 tabInactive（未选中）
 *  · 聊天 bubbleSelf / bubbleOther
 *  · 浮层 scrim / toastBg
 *  · [isDark] 供组件做明暗相关的透明度微调
 *
 * 亮色：米杏底 + 白分组块 + 主蓝 #2B85C8。
 * 暗色：深蓝灰底 + 抬升一档的深色分组块，主色保持品牌蓝。
 * 所有页面/组件只允许取这里的令牌，不允许写死色值。
 */
data class CatPalette(
    /** 是否为暗色模式（组件需要区分透明度时使用） */
    val isDark: Boolean,
    /** 页面背景 */
    val bg: Color,
    /** 分组块、导航栏、输入栏：卡片/容器底色 */
    val surface: Color,
    /** 组内行分隔、栏位边线 */
    val hairline: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    /** 主蓝：主按钮、开关、选中态、进度、弹线、关键数字 */
    val primary: Color,
    /** 辅助色：聊天气泡等大面积辅助，不承载浅底小字 */
    val accent: Color,
    /** 危险色：失败、删除、退出登录 */
    val danger: Color,
    /** 警告色：只做小面积状态点，不承载文字 */
    val warning: Color,
    /** 主色柔和底：徽章/头部卡背景 */
    val primarySoft: Color,
    /** 主色徽章文字（在 primarySoft 上保证对比度） */
    val badgePrimary: Color,
    /** 危险色柔和底 */
    val dangerSoft: Color,
    /** 警告色柔和底 */
    val warningSoft: Color,
    /** 警告徽章文字（深橙，保证在 warningSoft 上可读） */
    val warningStrong: Color,
    /** 成功色 */
    val success: Color,
    /** 成功色柔和底 */
    val successSoft: Color,
    /** 卡片投影色（深色模式为透明，改用描边分层） */
    val cardShadow: Color,
    /** 底部导航选中项药丸高亮底色 */
    val tabPill: Color,
    /** 底部导航未选中文字/图标（亮色 #888888，暗色略提亮以保证对比度） */
    val tabInactive: Color,
    /** 自己发出的聊天气泡 */
    val bubbleSelf: Color,
    /** 他人聊天气泡 */
    val bubbleOther: Color,
    /** 弹窗 / 面板遮罩 50% 黑 */
    val scrim: Color,
    /** 居中提示条 92% 黑 */
    val toastBg: Color,
    /** 主按钮文字 */
    val onPrimary: Color,
    // ---- 播放页兼容字段（PlayerScreen.kt 不改）----
    /** 播放器错误文字色，取危险色 */
    val red: Color,
    /** 播放器进度条渐变；本期为单色主色 */
    val primaryGradient: List<Color>,
)

/** 六位色值直取（0xRRGGBB），补不透明 alpha */
private fun C(rgb: Int) = Color(rgb or 0xFF000000.toInt())

/** 亮色色板：现代卡片风——冷灰底 + 白卡片 + 主蓝 */
private val LightPalette = CatPalette(
    isDark = false,
    bg = C(0xF2F4F7),
    surface = C(0xFFFFFF),
    hairline = C(0xE3E7EC),
    text = C(0x161A1F),
    text2 = C(0x646B76),
    text3 = C(0xA6ADB8),
    primary = C(0x2B85C8),
    accent = C(0x5B7C99),
    danger = C(0xC0395B),
    warning = C(0xE8740C),
    tabInactive = C(0x8A9099),
    primarySoft = C(0xE4F1FB),
    badgePrimary = C(0x1B6FA8),
    dangerSoft = C(0xFBE9EE),
    warningSoft = C(0xFDF0E0),
    warningStrong = C(0xB5530A),
    success = C(0x1F8A4C),
    successSoft = C(0xE6F5EC),
    cardShadow = Color(0x140B1B2B),
    tabPill = C(0xEDEFF2),
    bubbleSelf = C(0x2B85C8),
    bubbleOther = C(0xFFFFFF),
    scrim = Color(0x99000000),
    toastBg = Color(0xEB1A1A1A),
    onPrimary = C(0xFFFFFF),
    red = C(0xC0395B),
    primaryGradient = listOf(C(0x2B85C8), C(0x2B85C8)),
)

/** 暗色色板：深蓝灰底 + 抬升卡片（描边分层），语义色适度提亮 */
private val DarkPalette = CatPalette(
    isDark = true,
    bg = C(0x0F1216),
    surface = C(0x1A1F26),
    hairline = C(0x2B323B),
    text = C(0xE8ECF1),
    text2 = C(0xA6AEB9),
    text3 = C(0x6E7682),
    primary = C(0x2B85C8),
    accent = C(0x8FB8D6),
    danger = C(0xE06A86),
    warning = C(0xFF9A4D),
    tabInactive = C(0x8B919A),
    primarySoft = C(0x163247),
    badgePrimary = C(0x7CC0EC),
    dangerSoft = C(0x3A2029),
    warningSoft = C(0x3A2A18),
    warningStrong = C(0xFFB066),
    success = C(0x5CC486),
    successSoft = C(0x1C3326),
    cardShadow = Color(0x00000000),
    tabPill = C(0x2A313B),
    bubbleSelf = C(0x2B85C8),
    bubbleOther = C(0x232932),
    scrim = Color(0x99000000),
    toastBg = Color(0xEB1A1A1A),
    onPrimary = C(0xFFFFFF),
    red = C(0xE06A86),
    primaryGradient = listOf(C(0x2B85C8), C(0x2B85C8)),
)

/**
 * 按主题模式与系统深浅色返回色板。
 * [mode] 为「跟随系统」时以 [systemDark] 为准。
 */
fun paletteFor(mode: ThemeMode, systemDark: Boolean): CatPalette = when (mode) {
    ThemeMode.LIGHT -> LightPalette
    ThemeMode.DARK -> DarkPalette
    ThemeMode.SYSTEM -> if (systemDark) DarkPalette else LightPalette
}

/** 预览 / CompositionLocal 默认值使用的亮色色板 */
fun paletteOf(): CatPalette = LightPalette
