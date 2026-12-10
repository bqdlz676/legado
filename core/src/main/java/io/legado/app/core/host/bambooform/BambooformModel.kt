package io.legado.app.core.host.bambooform

/**
 * 竹族枝干骨架形态模型：输入节点坐标与直径，输出分叉数、枝干弯曲度与冠幅外包框。
 *
 * 为什么把骨架定为「节点 + 父节点下标」：枝干是有向树，坐标本身不含父子关系，
 * 必须由 parentIndex 显式挂接；父下标 -1 表示根节点，其余取值必须落在节点区间内。
 * 纯 JVM 纯数据，不碰平台类型、不做 IO，便于逐字段单测。
 */

/**
 * 形态归因：READY 骨架可成形；EMPTY 骨架为空；SINGLE_NODE 仅单节点；
 * INVALID 入参非法（负值直径、NaN 坐标、父下标越界或成环）。
 */
enum class FormReason {
    READY,
    EMPTY,
    SINGLE_NODE,
    INVALID,
}

/**
 * 枝干骨架节点。
 *
 * @property x 节点横坐标（坐标单位由壳层定，本层只做几何计算）。
 * @property y 节点纵坐标。
 * @property diameter 枝干直径（mm）；必须 ≥0，NaN 视为非法。
 * @property parentIndex 父节点下标；-1 表示根，其余必须 ∈ [0, nodeCount)。
 */
data class BranchNode(
    val x: Double,
    val y: Double,
    val diameter: Double,
    val parentIndex: Int,
)

/**
 * 形态描述结论（全部字段不可变，禁 null 兜底）。
 *
 * @property reason 形态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落形态描述。
 * @property nodeCount 骨架节点数（入参原值）。
 * @property forkCount 分叉数：拥有 ≥2 个子节点的父节点个数。
 * @property bendDegrees 枝干弯曲度：可成链的三段折角平均转角（度），无两段以上链时为 0。
 * @property minX 外包框左界；maxX 右界；minY 下界；maxY 上界。
 * @property crownWidth 冠幅宽 = maxX - minX；crownHeight 冠幅高 = maxY - minY。
 * @property validNodeCount 参与几何统计的有效节点数。
 */
data class FormReport(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val nodeCount: Int,
    val forkCount: Int,
    val bendDegrees: Double,
    val minX: Double,
    val maxX: Double,
    val minY: Double,
    val maxY: Double,
    val crownWidth: Double,
    val crownHeight: Double,
    val validNodeCount: Int,
)

/** 事件封闭集合：壳层发动作，形态规则收口在 [BambooformHost]。 */
sealed interface FormEvent {

    /** 按骨架节点计算形态；非法入参落 Failed，空/单节点落 Empty，其余按几何口径计算。 */
    data class Inspect(
        val nodes: List<BranchNode>,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空形态结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；EMPTY 骨架为空；SINGLE_NODE 单节点；INVALID 非法。 */
enum class FormMark {
    READY,
    EMPTY,
    SINGLE_NODE,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 单节点可出粗描；Empty 空骨架；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
