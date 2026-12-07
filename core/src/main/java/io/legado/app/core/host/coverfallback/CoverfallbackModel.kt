package io.legado.app.core.host.coverfallback

/**
 * 无封面降级模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 事件与状态枚举，不引用其他 host 包）。
 *
 * 解决什么：真实封面缺失时，按书名首字的码位散列出稳定色相与字形档位，派生占位封面的
 * 背景色 / 前景色 / 字号 / 首字参数；本件只做纯数据裁决，不加载位图、不读网络与时钟。
 *
 * 口径（对齐派单判据）：
 * - 首字取书名 trim 后的第一个字符；书名空白判 Empty（判据①）；
 * - 色相 = 首字码位 mod 360，恒落在 [0, 359]（判据②）；
 * - 调色板按码位 mod 8 选一对底色 / 纸面色，色值由 RGB 三元组打包为整数（判据③）；
 * - 字形分档：CJK / 拉丁 / 数字 / 符号，供占位排版选择字重（判据④）；
 * - 字号钳位到 [MIN_SIZE, MAX_SIZE]；书名超长时字号折一成九，记 LONG 降级（判据⑤）；
 * - 四态收口：Ready / Degraded(超长折字) / Empty(空白书名) / Failed(字号非法)（判据⑥）。
 */

/** 字形档位：占位封面按档位选择字重与排版基线。 */
enum class GlyphShape {
    Cjk,
    Latin,
    Digit,
    Symbol,
}

/**
 * 一次降级占位查询：基准字号为整数点；时间由 nowMs 入参携带，Host 不取系统时钟。
 */
data class FallbackQuery(
    val title: String,
    val baseSize: Int,
    val nowMs: Long,
)

/**
 * 占位封面参数（不可变，外部只读）。
 *
 * @property firstChar 占位首字，恒为单字符。
 * @property shape 首字字形档位。
 * @property hue 首字散列色相，[0, 359]。
 * @property bgColor 打包底色整数（高字节固定 0xFF）。
 * @property fgColor 打包纸面色整数（高字节固定 0xFF）。
 * @property fontSize 占位字号，已钳位并按超长折字。
 */
data class PlaceholderResult(
    val firstChar: String,
    val shape: GlyphShape,
    val hue: Int,
    val bgColor: Int,
    val fgColor: Int,
    val fontSize: Int,
)

/** 宿主快照（不可变，外部只读）。 */
data class FallbackState(
    val result: PlaceholderResult?,
    val nowMs: Long,
) {
    companion object {
        /** 空快照：尚无任何一次降级裁决。 */
        val Empty: FallbackState = FallbackState(null, 0L)
    }
}

/** 事件封闭集合：渲染占位 / 复位，输入收口在 [CoverfallbackHost]。 */
sealed interface CoverfallbackEvent {

    /** 按书名与基准字号裁决一次占位参数。 */
    data class Render(val query: FallbackQuery) : CoverfallbackEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : CoverfallbackEvent
}

/** 处置标记：PLAIN 常规；LONG 超长折字；EMPTY 空白书名；INVALID 字号非法。 */
enum class CoverfallbackMark {
    PLAIN,
    LONG,
    EMPTY,
    INVALID,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class CoverfallbackStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 调色板条目：底色与纸面色的 RGB 三元组，打包口径见 Host。 */
data class PalettePair(val bgR: Int, val bgG: Int, val bgB: Int, val fgR: Int, val fgG: Int, val fgB: Int)

/** 字号下限：整数点。 */
const val MIN_SIZE: Int = 1

/** 字号上限：防御性钳位。 */
const val MAX_SIZE: Int = 240

/** 超长书名阈值：trim 后字符数超过此值即折字降级。 */
const val LONG_TITLE: Int = 12

/** 折字系数：超长时字号 = 基准字号 × 9 / 10。 */
const val LONG_TITLE_SCALE: Int = 9
