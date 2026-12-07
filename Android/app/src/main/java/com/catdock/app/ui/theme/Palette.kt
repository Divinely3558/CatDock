package com.catdock.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * 国风雅致三色：米杏底 + 白分组块 + 藏蓝强调。
 * 只做亮色；所有色值集中在这里，页面不写死颜色。
 * 设计依据：docs/android-ui-wechat-redesign.md 第 3.1 节。
 */

/** 六位色值直取（0xRRGGBB），补不透明 alpha */
private fun C(rgb: Int) = Color(rgb or 0xFF000000.toInt())

/**
 * 语义色板。
 *  · 结构层 bg / surface / hairline
 *  · 文字层 text / text2 / text3
 *  · 语义色 primary / accent / danger / warning
 *  · 聊天 bubbleSelf / bubbleOther
 *  · 浮层 scrim / toastBg
 */
data class CatPalette(
    /** 页面背景：米杏 */
    val bg: Color,
    /** 分组块、导航栏、标签栏：白 */
    val surface: Color,
    /** 组内行分隔、栏位边线 */
    val hairline: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    /** 藏蓝：主按钮、开关、选中态、进度、关键数字 */
    val primary: Color,
    /** 天青：聊天气泡等大面积辅助，不承载浅底小字 */
    val accent: Color,
    /** 酒莓：失败、删除、退出登录 */
    val danger: Color,
    /** 熔岩橙：只做 6dp 状态点，不承载文字 */
    val warning: Color,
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
    /** 播放器错误文字色，取酒莓 */
    val red: Color,
    /** 播放器进度条渐变；本期为单色藏蓝 */
    val primaryGradient: List<Color>,
)

private val WeChatLight = CatPalette(
    bg = C(0xEDEDED),
    surface = C(0xFFFFFF),
    hairline = C(0xE0E0E0),
    text = C(0x191919),
    text2 = C(0x7F7F7F),
    text3 = C(0xB2B2B2),
    primary = C(0x1F4561),
    accent = C(0x5B7C99),
    danger = C(0xA82F4F),
    warning = C(0xFF5A1F),
    bubbleSelf = C(0x1F4561),
    bubbleOther = C(0xFFFFFF),
    scrim = Color(0x99000000),
    toastBg = Color(0xEB1A1A1A),
    onPrimary = C(0xFFFFFF),
    red = C(0xA82F4F),
    primaryGradient = listOf(C(0x1F4561), C(0x1F4561)),
)

/** 单主题：亮色 */
fun paletteOf(): CatPalette = WeChatLight
