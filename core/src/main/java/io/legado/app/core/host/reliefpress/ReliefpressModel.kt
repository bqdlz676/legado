package io.legado.app.core.host.reliefpress

/**
 * 凹版压印·压力模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的状态、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：压力 0–1000 配合纸性折算成型度 0–1000；压力超过 880 判过压；
 * 建议压力按目标成型度反推。压力越界与纸性越界按非法拒收，不用 null 兜底。
 */

/** 判定类别：正常 / 未施压 / 过压 / 非法。 */
enum class PressKind {
    None,
    NoPressure,
    Over,
    Invalid,
}

/**
 * 压力只读快照。
 *
 * @property pressure 入参原始压力。
 * @property paperKind 入参原始纸性：0 软纸 / 1 中纸 / 2 硬纸。
 * @property formability 成型度 0–1000。
 * @property overPressure 是否过压（压力 > 880）。
 * @property suggestedPressure 建议压力（目标成型度反推，夹在 0–1000）。
 * @property kind 命中类别。
 * @property copyKey 文案键；正常时为空串。
 * @property suggestion 处置建议；正常时为空串。
 * @property reason 拦截原因；正常通过为空串。
 */
data class PressState(
    val pressure: Int,
    val paperKind: Int,
    val formability: Int,
    val overPressure: Boolean,
    val suggestedPressure: Int,
    val kind: PressKind,
    val copyKey: String,
    val suggestion: String,
    val reason: String,
)

/** 处置标记：OK 就绪；NO_PRESSURE 未施压；OVER 过压；INVALID 参数非法。 */
enum class PressMark {
    OK,
    NO_PRESSURE,
    OVER,
    INVALID,
}

/**
 * 判定状态机输入事件封闭集合。
 *
 * 视觉层只把「待检压力落定 / 复位」翻译成这些事件；文案键与建议口径全部收口在
 * [ReliefpressHost]，外部不得就地拼文案。
 */
sealed interface PressEvent {

    /** 检查一次施压；nowMs 为注入的当前时间戳，不读系统钟。 */
    data class Gauge(
        val pressure: Int,
        val paperKind: Int,
        val nowMs: Long,
    ) : PressEvent

    /** 复位：回到无判定初始态；累计统计不清零。 */
    data object Reset : PressEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class PressStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
