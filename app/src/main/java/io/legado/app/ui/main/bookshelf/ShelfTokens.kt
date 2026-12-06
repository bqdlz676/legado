package io.legado.app.ui.main.bookshelf

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.ui.components.ComponentPalette

/**
 * 落文 · U4 书架页视觉 token（ui/main/bookshelf 独占）。
 *
 * 卡片 / 粒子 / 按钮一律从这里取色，组件内禁止另造 hex。
 * 缓动与时长收口自切片-15《全局动效铁律》与切片-03 四层框架，值不可在组件内放宽。
 *
 * 单源收口（D23）：12 色语义 token、可对齐的缓动曲线与共享时长的唯一真值源是
 * io.legado.app.ui.components.ComponentPalette；本对象只做 Compose 类型转换
 * （Long → [Color]、FloatArray → [CubicBezierEasing]、Int → [Long]），
 * 可对齐项不再持有独立字面量副本。书架域专属时长 / 几何 / 字体 / 微粒参数保留本地副本。
 */
object ShelfTokens {

    // —— 12 色语义 Token（契约 §1.3，值不可变）——
    /** --bg-page 绢帛底 */
    val bgPage: Color = Color(ComponentPalette.BG_PAGE)
    /** --bg-surface 卡片面 */
    val bgSurface: Color = Color(ComponentPalette.BG_SURFACE)
    /** --bg-overlay 茶玻遮罩 rgba(26,20,16,.45)，0x73 ≈ .451 */
    val bgOverlay: Color = Color(ComponentPalette.BG_OVERLAY)
    /** --text-primary 墨色 */
    val textPrimary: Color = Color(ComponentPalette.TEXT_PRIMARY)
    /** --text-secondary 副文 */
    val textSecondary: Color = Color(ComponentPalette.TEXT_SECONDARY)
    /** --text-tertiary 辅助 / 占位 */
    val textTertiary: Color = Color(ComponentPalette.TEXT_TERTIARY)
    /** --text-accent 朱砂 */
    val textAccent: Color = Color(ComponentPalette.TEXT_ACCENT)
    /** --brand-gold 暖金 */
    val brandGold: Color = Color(ComponentPalette.BRAND_GOLD)
    /** --brand-copper 古铜 */
    val brandCopper: Color = Color(ComponentPalette.BRAND_COPPER)
    /** --color-link 链接（同朱砂） */
    val colorLink: Color = Color(ComponentPalette.COLOR_LINK)
    /** --color-divider 墨色细线 rgba(26,20,16,.08)，0x14 ≈ .078 */
    val colorDivider: Color = Color(ComponentPalette.COLOR_DIVIDER)
    /** --color-glow 暖金微光 rgba(212,165,74,.3)，0x4D ≈ .302 */
    val colorGlow: Color = Color(ComponentPalette.COLOR_GLOW)

    /** 朱砂按下泛色：0 → 8%（切片-04 InkButton 基类），120ms 回落。
     *  与源端 [ComponentPalette.PRESS_HOVER_ACCENT_ALPHA] 同口径；按 A8 收口口径
     *  墨触覆盖透明度本批保留本地副本，不在本单委托。 */
    const val PRESS_ALPHA: Float = 0.08f

    // —— 时长（切片-15，ms，值不可变）——
    /** 点触反馈回落 120ms */
    val MICRO_MS: Long = ComponentPalette.DURATION_MICRO.toLong()
    /** 卡片逐个浮入 350ms each（源端未单列浮入时长档位，350 与页面转场同档；本地保留副本） */
    const val CARD_REVEAL_MS: Long = 350L
    /** 遮罩淡入淡出 200ms */
    val SCRIM_MS: Long = ComponentPalette.DURATION_MASK.toLong()
    /** 卡片飞满屏 / 页面转场 350ms */
    val PAGE_MS: Long = ComponentPalette.DURATION_PAGE.toLong()
    /** 碎墨消散 480ms（源端未收录，本地保留） */
    const val SHATTER_MS: Long = 480L
    /** 卡片浮入顺位错开间隔（源端未收录，本地保留） */
    const val STAGGER_MS: Long = 45L

    // —— 缓动曲线（切片-15，值不可变）——
    /** 卡片浮入 cubic-bezier(.22,.61,.36,1) 减速入、稳落 */
    val cardReveal: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.CARD_ENTER_EASING[0],
        ComponentPalette.CARD_ENTER_EASING[1],
        ComponentPalette.CARD_ENTER_EASING[2],
        ComponentPalette.CARD_ENTER_EASING[3],
    )
    /** 遮罩 cubic-bezier(.4,0,.6,1) 对称不抢 */
    val scrim: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.MASK_EASING[0],
        ComponentPalette.MASK_EASING[1],
        ComponentPalette.MASK_EASING[2],
        ComponentPalette.MASK_EASING[3],
    )
    /** 回弹 spring 口径 cubic-bezier(.34,1.56,.64,1) overshoot */
    val overshoot: CubicBezierEasing = CubicBezierEasing(
        ComponentPalette.BUBBLE_EASING[0],
        ComponentPalette.BUBBLE_EASING[1],
        ComponentPalette.BUBBLE_EASING[2],
        ComponentPalette.BUBBLE_EASING[3],
    )

    // —— 字体（契约第 0 层；字体资源上提由 U9 收口，此处平台衬线兜底）——
    val serifBody: FontFamily = FontFamily.Serif
    val serifTitle: FontFamily = FontFamily.Serif
    val titleWeight: FontWeight = FontWeight.SemiBold

    // —— 卡片几何（切片-10 原文尺寸，dp/sp）——
    /** 竖排书名 22sp 墨色加粗 */
    const val TITLE_SP: Float = 22f
    /** 作者 / 注疏 云灰 11sp */
    const val AUTHOR_SP: Float = 11f
    /** 章节小字 10sp */
    const val CHAPTER_SP: Float = 10f
    /** 卡片圆角 16dp（切片-25:13 通用卡片 Token「圆角 16dp」；变体不得自行改圆角）。 */
    const val CARD_RADIUS_DP: Float = 16f
    /** 暖金微光溢出半径 12px（0 0 12px rgba(212,165,74,.3)） */
    const val GLOW_RADIUS_DP: Float = 12f
    /** 卡片底部暖金微光溢出 4dp */
    const val GLOW_OVERFLOW_DP: Float = 4f
    /** 按下 3D 前倾 5° */
    const val TILT_DEG: Float = 5f
    /** 书架域口径 2dp，出处 docs/切片-25 第 19 行；阅读页 1dp 属正文细线，不同域不复用。
     *  为什么：切片-10:22 只写「书名右侧一道朱砂竖线，线长 = 阅读进度比例」，未给线宽；
     *  卡片规格切片-25:19 明写「右侧朱砂进度竖线 2dp」；切片-09:7 的 1dp 是阅读页右缘正文细线，
     *  属阅读域，书架卡片不复用。components 层 `ShelfParams.PROGRESS_LINE_WIDTH_DP` 已于
     *  2026-11-26 裁决同步为 2.0；本常量是书架域几何参数，不在 D23 色 / 曲线 / 时长收口范围内，本地保留。 */
    const val VLINE_WIDTH_DP: Float = 2f
    /** 底部细线进度高 2dp */
    const val BOTTOM_LINE_HEIGHT_DP: Float = 2f
    /** 云灰 1px 分隔线 */
    const val DIVIDER_HEIGHT_DP: Float = 1f

    // —— 金色微粒（切片-10：卡片下方悬浮 15-20 粒极淡金色微粒）——
    const val PARTICLE_MIN: Int = 15
    const val PARTICLE_MAX: Int = 20
    // 为什么派生：默认粒数不再自由写死 18，改由区间上下限中点（四舍五入向上）派生：
    // (15+20+1)/2=18；区间日后调整时默认值自动跟随，不会与 15-20 冻结区间脱节。
    // 用整数除法是因为 const val 只允许编译期常量表达式，不能调 roundToInt()。
    const val PARTICLE_DEFAULT: Int = (PARTICLE_MIN + PARTICLE_MAX + 1) / 2

    /** 新增判定窗口：7 天内入库视为新书 */
    const val NEW_BOOK_WINDOW_MS: Long = 7L * 24 * 60 * 60 * 1000
}
