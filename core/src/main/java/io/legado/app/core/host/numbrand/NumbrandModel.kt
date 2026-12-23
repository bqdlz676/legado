package io.legado.app.core.host.numbrand

/**
 * 藏书编号烫印排版模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：编号位数与字号换算成文字总宽与版心内起始 x；总宽超出版心时按版心宽度
 * 反推可容纳字号并降级缩印，不臆造位数，不读系统时钟。
 */

/**
 * 烫印排版只读快照。
 *
 * @property rawDigits 入参原始位数，未校验。
 * @property rawSize 入参原始字号，未校验。
 * @property digits 参与排版的位数；非法输入时保留原值供回查。
 * @property size 实际落版字号；超版心时为缩印后的建议字号。
 * @property digitWidth 单字advance宽度（整数单位）。
 * @property totalWidth 编号文字总宽。
 * @property startX 版心内起始 x，右对齐，下限钳到 0。
 * @property overPanel 原始字号下是否超出版心。
 * @property suggestedSize 超版心时给出的缩印建议字号；未超则等于原始字号。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class BrandState(
    val rawDigits: Int,
    val rawSize: Int,
    val digits: Int,
    val size: Int,
    val digitWidth: Int,
    val totalWidth: Int,
    val startX: Int,
    val overPanel: Boolean,
    val suggestedSize: Int,
    val reason: String,
)

/** 处置标记：OK 直出；SHRUNK 超版心缩印；EMPTY 位数为空；INVALID 字号非法。 */
enum class BrandMark {

    OK,
    SHRUNK,
    EMPTY,
    INVALID,
}

/**
 * 排版状态机输入事件封闭集合。
 *
 * 视觉层只把「位数落定 / 复位」翻译成这些事件；宽度与起始 x 公式全部收口在
 * [NumbrandHost]，外部不得就地换算。
 */
sealed interface BrandEvent {

    /** 按位数与字号排版；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Layout(
        val digitCount: Int,
        val fontSize: Int,
        val nowMs: Long,
    ) : BrandEvent

    /** 复位：回到无排版初始态；累计统计不清零。 */
    data object Reset : BrandEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class BrandStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
