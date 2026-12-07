package io.legado.app.core.host.vatscoopstep

/**
 * 捣浆分阶模型：按叩解度把纸料切生料 / 粗捣 / 中捣 / 细捣 / 烂浆五阶，纯 JVM 纯整数。
 *
 * 为什么按叩解度分阶：叩解度随捣打时长单调上升，阶序即工艺进度；四档边界 10 / 25 / 40 / 55，
 * 临界值归属在 Host 写死为归高阶，判定表集中在模型层便于单测对照。
 */

/** 分阶归因：READY 正常落阶；OUT_OF_RANGE 超出有效量程；INVALID 负值入参。 */
enum class StepReason {
    READY,
    OUT_OF_RANGE,
    INVALID,
}

/** 五阶：RAW 生料；COARSE 粗捣；MEDIUM 中捣；FINE 细捣；PULPED 烂浆。 */
enum class BeatStage {
    RAW,
    COARSE,
    MEDIUM,
    FINE,
    PULPED,
}

/**
 * 分阶结论（全部整数，禁 null 兜底）。
 *
 * @property reason 归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 下一阶处置建议键。
 * @property resolved 是否落入有效工艺阶。
 * @property degree 叩解度（入参原值）。
 * @property stage 命中阶。
 * @property stageLabel 阶名（生料 / 粗捣 / 中捣 / 细捣 / 烂浆）。
 * @property lowerBound 本阶下界（含）。
 * @property upperBound 本阶上界（不含；烂浆阶上界取量程顶）。
 * @property nextAdvice 下一阶建议文案键。
 * @property beatTurn 已捣打轮次折算（暂作占位计数，由壳层追加）。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val degree: Int,
    val stage: BeatStage,
    val stageLabel: String,
    val lowerBound: Int,
    val upperBound: Int,
    val nextAdvice: String,
    val beatTurn: Int,
)

/** 事件封闭集合：壳层发动作，分阶规则收口在 [VatscoopstepHost]。 */
sealed interface StepEvent {

    /** 按叩解度落阶；负值落 Failed，超量程落 OutOfRange，其余按边界表判阶。 */
    data class Inspect(
        val degree: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空分阶结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：与归因一一对应，便于观测打点。 */
enum class StepMark {
    READY,
    OUT_OF_RANGE,
    INVALID,
}

/** 宿主显式四态：Ready 在制阶；Degraded 烂浆过捣；Empty 未投料；Failed 非法或超量程。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}

/**
 * 边界视图：一档一条，下界含、上界不含，供壳层画阶位刻度与对照判定表。
 *
 * @property lower 本阶下界（含）。
 * @property upper 本阶上界（不含；烂浆阶取量程顶）。
 * @property stage 对应阶。
 * @property label 阶名。
 */
data class StepBoundary(
    val lower: Int,
    val upper: Int,
    val stage: BeatStage,
    val label: String,
)

/** 阶位边界静态表：与 Host 的 bandOf 同口径，改边界必须两处一起改。 */
object StepBoundaryTable {

    /** 五阶边界序列，按叩解度升序排列。 */
    val list: List<StepBoundary> = listOf(
        StepBoundary(0, 10, BeatStage.RAW, "生料"),
        StepBoundary(10, 25, BeatStage.COARSE, "粗捣"),
        StepBoundary(25, 40, BeatStage.MEDIUM, "中捣"),
        StepBoundary(40, 55, BeatStage.FINE, "细捣"),
        StepBoundary(55, 100, BeatStage.PULPED, "烂浆"),
    )
}
