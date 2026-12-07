package io.legado.app.core.host.dotfield

/**
 * 点阵版心模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：横点数 = 版心宽 ÷ 点距（整数截断），纵点数 = 版心高 ÷ 点距，
 * 总点数用 Long 相乘防溢出；点距为 0 或版心为 0 属空态，负参与非法拒收。
 */

/** 判定类别：正常 / 空版心 / 不足一点 / 非法。 */
enum class FieldKind {
    None,
    Empty,
    Narrow,
    Invalid,
}

/**
 * 版心点阵只读快照。
 *
 * @property pageWidth 入参原始版心宽。
 * @property pageHeight 入参原始版心高。
 * @property pitch 入参原始点距。
 * @property cols 横点数（宽 ÷ 点距，整数截断）。
 * @property rows 纵点数（高 ÷ 点距，整数截断）。
 * @property totalDots 总点数（横×纵，Long 防溢出）。
 * @property leftoverX 横向余量（宽 − 横点数×点距）。
 * @property leftoverY 纵向余量（高 − 纵点数×点距）。
 * @property narrow 任一方向不足一点。
 * @property kind 命中类别。
 * @property copyKey 文案键；正常时为空串。
 * @property suggestion 处置建议；正常时为空串。
 * @property reason 拦截原因；正常通过为空串。
 */
data class FieldState(
    val pageWidth: Int,
    val pageHeight: Int,
    val pitch: Int,
    val cols: Int,
    val rows: Int,
    val totalDots: Long,
    val leftoverX: Int,
    val leftoverY: Int,
    val narrow: Boolean,
    val kind: FieldKind,
    val copyKey: String,
    val suggestion: String,
    val reason: String,
)

/** 处置标记：OK 就绪；EMPTY 版心或点距缺失；NARROW 不足一点；INVALID 参数非法。 */
enum class FieldMark {
    OK,
    EMPTY,
    NARROW,
    INVALID,
}

/**
 * 判定状态机输入事件封闭集合。
 *
 * 视觉层只把「待检版心落定 / 复位」翻译成这些事件；文案键与建议口径全部收口在
 * [DotfieldHost]，外部不得就地拼文案。
 */
sealed interface FieldEvent {

    /** 检查一组版心；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Gauge(
        val pageWidth: Int,
        val pageHeight: Int,
        val pitch: Int,
        val nowMs: Long,
    ) : FieldEvent

    /** 复位：回到无判定初始态；累计统计不清零。 */
    data object Reset : FieldEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class FieldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
