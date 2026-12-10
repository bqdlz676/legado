package io.legado.app.core.host.shearedgeblank

/**
 * shearedgeblank 六种兜底：空纸样、零折叠次数、负层厚、参数全 NaN、
 * 极巨（超上限）、极微（低于下限）六类输入各返回确定对象。
 * 本文件只承载兜底类别与数据契约，判定在 Host，批次统计在 Stats。
 * 铁律：兜底路径禁止返回 null，禁止抛异常；所有哨兵值固定可复现。
 */

/** 兜底口径常量：中性纸幅与中性层数，供各类兜底回填同一套安全哨兵。 */
object BlankSpec {
    // 兜底中性幅宽，毫米；取常见窗花尺寸，保证下游渲染有确定纸面。
    const val NEUTRAL_WIDTH_MM: Double = 100.0
    // 兜底中性幅长，毫米；与宽配套成方形中性纸样。
    const val NEUTRAL_LENGTH_MM: Double = 100.0
    // 兜底中性折叠次数；零折最稳妥，不产生叠层厚度。
    const val NEUTRAL_FOLD: Int = 0
    // 兜底中性单层厚度，毫米；取常见宣纸厚度。
    const val NEUTRAL_THICK_MM: Double = 0.1
    // 极巨判定上限：与形制包口径一致，超过视为录入单位错位。
    const val MAX_DIM_MM: Double = 10_000.0
    // 极微判定下限：低于此值视为细碎录入或占位脏值。
    const val MIN_DIM_MM: Double = 0.5
}

/** 兜底类别：code 留档，zh 为工艺注记中文名；另设 OK 表示入参本身合法。 */
enum class FallbackKind(val code: Int, val zh: String) {
    // 空纸样：幅宽幅长均为零，无纸面可剪。
    EMPTY_SAMPLE(1, "空纸样"),
    // 零折叠次数：未对折，单层展开。
    ZERO_FOLD(2, "零折叠"),
    // 负层厚：厚度方向录反。
    NEGATIVE_THICKNESS(3, "负层厚"),
    // 参数全 NaN：浮点缺失，无法读数。
    ALL_NAN(4, "全NaN"),
    // 极巨：幅面或厚度超出上限。
    EXTREME_HUGE(5, "极巨"),
    // 极微：幅面低于下限。
    EXTREME_TINY(6, "极微"),
    // 非兜底：入参合法，正常出参。
    OK(0, "正常")
}

/** 兜底入参：与形制包同四值，是否触发兜底由 Host 判定。 */
data class BlankInput(
    // 纸幅宽度，毫米。
    val widthMm: Double,
    // 纸幅长度，毫米。
    val lengthMm: Double,
    // 折叠次数，整数。
    val foldCount: Int,
    // 单层厚度，毫米。
    val layerThicknessMm: Double
)

/** 兜底出参：触发类别、固定哨兵值与说明；对象永远非 null，字段全部确定可复现。 */
data class BlankFallback(
    // 触发的兜底类别；合法入参为 OK。
    val kind: FallbackKind,
    // 类别编号留档，与枚举 code 一致。
    val code: Int,
    // 兜底回填宽度，毫米；非法入参不沿用脏值，统一回中性幅宽。
    val fallbackWidthMm: Double,
    // 兜底回填长度，毫米；口径同宽度。
    val fallbackLengthMm: Double,
    // 兜底回填折叠次数；非法折次回中性零折。
    val fallbackFold: Int,
    // 兜底回填单层厚度；负厚度回中性纸厚。
    val fallbackThicknessMm: Double,
    // 是否为确定性兜底：本包所有出参恒为 true，供自检核对无随机量。
    val deterministic: Boolean,
    // 人可读说明，注明触发类别与回填口径。
    val message: String
)
