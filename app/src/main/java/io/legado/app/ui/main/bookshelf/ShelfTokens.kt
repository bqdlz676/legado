package io.legado.app.ui.main.bookshelf

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.Color
import io.legado.app.ui.components.ComponentPalette
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * 落文 · U4 书架页视觉 token（ui/main/bookshelf 独占）。
 *
 * 颜色只允许取契约 §1 的 12 色语义 token；本文件是书架域内唯一允许出现十六进制色值的地方，
 * 卡片 / 粒子 / 按钮一律从这里取色，组件内禁止另写 hex。
 * 缓动与时长收口自切片-15《全局动效铁律》与切片-03 四层框架，值不可在组件内放宽。
 *
 * TODO(D23 收口)：12 色真值源为 io.legado.app.ui.components.ComponentPalette；本文件是书架域副本，
 * 本轮只留值不改引用，后续改为转发到单源后删除本副本。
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

    /**
     * 可读三级文字色 #6E6555（WCAG 实测：绢帛底 #F7F1E6 上 5.11:1、卡面 #EFE8D8 上 4.71:1）。
     * 为什么另立一档：共享 token 的三级灰在绢帛底只有 2.63:1、卡面 2.42:1，用作 10–13sp
     * 正文级小字（提示、计数、元信息）时低视力与阳光下都读不清；但那档是装饰线 / 禁用态的
     * 正确颜色，不能一律改深（改了共享层还会波及别域），所以本域分两档：装饰照旧，承字用本档。
     */
    val textTertiaryReadable: Color = Color(0xFF6E6555)  // 本域 WCAG 裁定指定值（palette 无同值成员，非副本漂移；见上 KDoc 实测对比度）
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

    /** 朱砂按下泛色：0 → 8%（切片-04 InkButton 基类），120ms 回落 */
    const val PRESS_ALPHA: Float = 0.08f

    // —— 时长（切片-15，ms，值不可变）——
    /** 点触反馈回落 120ms */
    const val MICRO_MS: Long = 120L
    /** 卡片逐个浮入 350ms each */
    const val CARD_REVEAL_MS: Long = 350L
    /** 遮罩淡入淡出 200ms */
    const val SCRIM_MS: Long = 200L
    /** 卡片飞满屏 / 页面转场 350ms */
    const val PAGE_MS: Long = 350L
    /** 碎墨消散 480ms */
    const val SHATTER_MS: Long = 480L
    /** 卡片浮入顺位错开间隔 */
    const val STAGGER_MS: Long = 45L

    // —— 缓动曲线（切片-15，值不可变）——
    /** 卡片浮入 cubic-bezier(.22,.61,.36,1) 减速入、稳落 */
    val cardReveal: CubicBezierEasing = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1f)
    /** 遮罩 cubic-bezier(.4,0,.6,1) 对称不抢 */
    val scrim: CubicBezierEasing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)
    /** 回弹 spring 口径 cubic-bezier(.34,1.56,.64,1) overshoot */
    val overshoot: CubicBezierEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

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
     *  2026-11-26 裁决同步为 2.0；本常量仍是书架域渲染直读副本（D23 转发单源计划见文件头 TODO）。 */
    const val VLINE_WIDTH_DP: Float = 2f
    /** 底部细线进度高 2dp */
    const val BOTTOM_LINE_HEIGHT_DP: Float = 2f
    /** 云灰 1px 分隔线 */
    const val DIVIDER_HEIGHT_DP: Float = 1f

    /**
     * 竖排书名的可用高度预算（dp）。
     *
     * 为什么取 72：卡片内竖排书名与右缘朱砂进度竖线等高（`ShelfBookCard` 竖线 `height(72.dp)`），
     * 两者并排成一栏；预算取同高可保证「字列不会比进度线更长」这一视觉契约。
     * 用途：字体放大（无障碍 200%）时由 [ShelfTitleFit.maxVerticalLines] 按此预算算能放几行，
     * 放不下就在末位换省略号，而不是被卡片边缘硬裁（N-070）。
     */
    const val TITLE_COLUMN_MAX_DP: Float = 72f

    // —— 金色微粒（切片-10：卡片下方悬浮 15-20 粒极淡金色微粒）——
    const val PARTICLE_MIN: Int = 15
    const val PARTICLE_MAX: Int = 20
    // 为什么派生：默认粒数不再自由写死 18，改由区间上下限中点（四舍五入向上）派生：
    // (15+20+1)/2=18；区间日后调整时默认值自动跟随，不会与 15-20 冻结区间脱节。
    // 用整数除法是因为 const val 只允许编译期常量表达式，不能调 roundToInt()。
    const val PARTICLE_DEFAULT: Int = (PARTICLE_MIN + PARTICLE_MAX + 1) / 2

    /** 新增判定窗口：7 天内入库视为新书 */
    const val NEW_BOOK_WINDOW_MS: Long = 7L * 24 * 60 * 60 * 1000

    /**
     * 书架书名最大保留字数（U4 兜底）：40 字。
     * 为什么截：卡片竖排只显示前 5 字 + 省略号，但书名同时进无障碍读屏与进度文案拼接，
     * 网络上抓来的书名偶有整段简介误填（数百字），不截会把 Semantics 与日志一起撑爆；
     * 40 字足够覆盖「資治通鑑綱目卷之一」这类长书名全称，截断只发生在数据侧一次，渲染侧不再判。
     */
    const val TITLE_MAX_CHARS: Int = 40

    // —— S-10 滚动速度驱动 3D 前倾（六-B3 补条款；与按下 5° 前倾是两档：本档由滚动惯性带动）——
    /** 速度顶满时的最大前倾角度（度）：比按下 [TILT_DEG] 更轻，只做「微微前倾」，不产生翻页感。 */
    const val SCROLL_TILT_MAX_DEG: Float = 3.5f
    /** 速度归一参考：单采样间隔滚动 px 达到该值即顶满前倾；超出按满档夹回，不继续加大倾角。 */
    const val SCROLL_TILT_REF_PX: Float = 24f
    /** 速度一阶平滑权重：低权重惰性跟踪，抑制单帧抖动把倾角抖到卡片上。 */
    const val SCROLL_TILT_SMOOTH_ALPHA: Float = 0.18f
    /** 停滚后保持惯性倾角的延迟 ms：松手 / 停滚短暂保持再由弹簧拉回正中。 */
    const val SCROLL_TILT_RESET_DELAY_MS: Long = 120L
    /** 偏航（rotationY）相对俯仰（rotationX）的比例：左右歪头比前后前倾更弱，避免卡片发飘。 */
    const val SCROLL_TILT_YAW_RATIO: Float = 0.5f
    /** 前倾轮询间隔 ms：与屏幕帧率匹配；静止态空轮询不做平滑换算。 */
    internal const val SCROLL_TILT_POLL_MS: Long = 16L

    // —— S-10 墨粉微粒背景层（池化对象复用；数量按设备档位分上限，验收：低≤40 / 中≤120 / 高≤240）——
    /** 低端档墨粉粒数上限。 */
    const val DUST_LOW_MAX: Int = 40
    /** 中端档墨粉粒数上限。 */
    const val DUST_MID_MAX: Int = 120
    /** 高端档墨粉粒数上限。 */
    const val DUST_HIGH_MAX: Int = 240
    /** 墨粉半径下限 dp。 */
    const val DUST_RADIUS_MIN_DP: Float = 0.8f
    /** 墨粉半径上限 dp。 */
    const val DUST_RADIUS_MAX_DP: Float = 2.2f
    /** 墨粉基础透明度：墨色极淡一层，不抢卡片与金色微粒的视觉层级。 */
    const val DUST_ALPHA: Float = 0.10f
    /** 墨粉上浮循环周期 ms：缓慢随机飘动，与金色微粒 16s 同量级，不做快闪。 */
    const val DUST_LOOP_MS: Long = 18_000L
}
