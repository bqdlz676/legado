package io.legado.app.core.host.azaleastep

/**
 * 杜鹃纹花期分期模型：开花进度 0–1 等分五期（蕾 / 初绽 / 半开 / 盛 / 残），边界等值归属写死归后一期。
 * 纯 JVM；本包独立声明状态与事件，不引用其他 host 包。
 *
 * 为什么进度用 Double：分期边界是等分比例，0.2 / 0.4 这类小数边界必须可精确落期；
 * 非法值（NaN、负、超 1）在 Host 内先行拒收，不进入等分计算。
 */

/** 花期归因：READY 落期正常；PROGRESS_NAN 进度非数；PROGRESS_BELOW 进度小于 0；PROGRESS_ABOVE 进度大于 1；INVALID 其他非法。 */
enum class StepReason {
    READY,
    PROGRESS_NAN,
    PROGRESS_BELOW,
    PROGRESS_ABOVE,
    INVALID,
}

/**
 * 五期枚举；顺序即落期下标，文案键供壳层取提示。
 *
 * @property index 落期下标 0–4。
 * @property labelKey 期名文案键。
 */
enum class FlowerPhase(
    val index: Int,
    val labelKey: String,
) {
    BUD(0, "azalea.phase.bud"),
    EARLY(1, "azalea.phase.early"),
    HALF(2, "azalea.phase.half"),
    FULL(3, "azalea.phase.full"),
    WILT(4, "azalea.phase.wilt"),
    ;

    companion object {
        /** 按下标取期；越界回落 WILT，保证枚举查询不返回 null。 */
        fun of(index: Int): FlowerPhase = values().firstOrNull { it.index == index } ?: WILT
    }
}

/**
 * 分期结论（全部非空，禁 null 兜底）。
 *
 * @property reason 落期归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property resolved 是否正常落期。
 * @property progress 入参原值（NaN 时原样透传便于打点）。
 * @property phaseIndex 落期下标 0–4。
 * @property phase 落期枚举。
 * @property lowerBound 本期下界（含），等分比例。
 * @property upperBound 本期上界（不含，末期含 1.0）。
 * @property phaseCount 分期总数（常量 5）。
 * @property boundaryRule 边界归属规则键：等值归后一期。
 * @property errorCode 错误码；正常态为 0。
 * @property nowMs 调用方注入的时间戳，本包不读系统时钟。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val resolved: Boolean,
    val progress: Double,
    val phaseIndex: Int,
    val phase: FlowerPhase,
    val lowerBound: Double,
    val upperBound: Double,
    val phaseCount: Int,
    val boundaryRule: String,
    val errorCode: Int,
    val nowMs: Long,
)

/** 事件封闭集合：壳层发动作，分期规则收口在 [AzaleastepHost]。 */
sealed interface StepEvent {

    /** 按开花进度落期；NaN / 越界落 Failed。 */
    data class Analyze(
        val progress: Double,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空分期结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记，与归因一一对应，供观测打点。 */
enum class StepMark {
    READY,
    PROGRESS_NAN,
    PROGRESS_BELOW,
    PROGRESS_ABOVE,
    INVALID,
}

/** 宿主显式四态：Ready 正常落期；Empty 预留；Degraded 预留；Failed 入参非法。 */
sealed interface StepStage {
    data object Ready : StepStage
    data object Degraded : StepStage
    data object Empty : StepStage
    data object Failed : StepStage
}
