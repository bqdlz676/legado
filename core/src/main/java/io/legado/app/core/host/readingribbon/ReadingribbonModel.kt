package io.legado.app.core.host.readingribbon

/**
 * 丝带书签纯数据契约：书脊上垂下的丝带按进度落点决定带长与打结位置；本包独立声明标记与状态，
 * 不引用 host 其他兄弟包，Host 之外不持有任何 UI / 平台类型。
 */

/**
 * 丝带几何规格：[progress] ∈ [0,1] 为阅读进度落点；[lengthDp] 为垂带长度（dp）；
 * [knot] 为打结位置（相对书脊的归一位置）。
 */
data class RibbonSpec(
    val progress: Float,
    val lengthDp: Float,
    val knot: Float,
)

/**
 * 丝带状态快照：[spec] 为几何规格，[colorKind] 为丝带配色名；不可变，外部只读。
 */
data class RibbonState(
    val spec: RibbonSpec,
    val colorKind: String,
)

/** 事件封闭集合：阅读页发动作，几何归一收口在 [ReadingribbonHost]。 */
sealed interface RibbonEvent {
    /** 上报阅读进度；越界钳制、回退拒绝的规则见 Host。 */
    data class SetProgress(val progress: Float) : RibbonEvent

    /** 换丝带配色；非法配色回落「朱」。 */
    data class SetColor(val kind: String) : RibbonEvent

    /** 回到初始未挂带状态；累计统计不清零。 */
    data object Reset : RibbonEvent
}

/**
 * 本包内收口标记。
 * [PLAIN] 常规接受；[REJECTED] 进度回退被拒；[CLAMPED] 进度 / 带长 / 打结被钳在边界；
 * [INVALID] 配色非法回落兜底。
 */
enum class RibbonMark {
    PLAIN,
    REJECTED,
    CLAMPED,
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped/invalid）/ Empty（未设进度）/ Failed（非有限浮点）。 */
enum class RibbonStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
