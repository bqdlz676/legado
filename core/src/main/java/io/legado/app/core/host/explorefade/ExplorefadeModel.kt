package io.legado.app.core.host.explorefade

/**
 * D21 发现页手卷错开淡入模型：纯 JVM 纯整数，本包独立声明记录、事件、标记与四态，不引用其他 host 包。
 *
 * 口径：每卡延迟 = 卡片序号 × 60ms；淡入时长 300ms；进度落 0..1000 并夹紧；
 * 时刻只走 nowMs / arriveMs 入参，不取系统时钟；结论字段非空，禁 null 兜底。
 */

/** 淡入归因：READY 常规；BEFORE_START 未到起点；RUNNING 动画中；DONE 已收满；OVERFLOW 超出六卡槽位；INVALID 入参非法。 */
enum class FadeReason {
    READY,
    BEFORE_START,
    RUNNING,
    DONE,
    OVERFLOW,
    INVALID,
}

/**
 * 错开淡入帧结论（全部整数，禁 null 兜底）。
 *
 * @property reason 淡入归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 进度是否已收满 1000。
 * @property index 卡片序号（入参原值）。
 * @property arriveMs 数据到达时刻（入参原值）。
 * @property nowMs 当前时刻（入参原值，宿主不读系统钟）。
 * @property delayMs 错开延迟 = 序号 × 60。
 * @property startMs 淡入起点 = 到达时刻 + 延迟。
 * @property elapsedMs 已播毫秒 = 当前时刻 - 起点。
 * @property progress 淡入进度 0..1000。
 * @property stillPlaceholder 是否仍占骨架位（未收满即占位）。
 * @property phaseCode 阶段码：0 未到起点；1 动画中；2 已收满。
 * @property note 未通过时的原始原因（INVALID 分支用于人读描述，正常帧为 null）。
 */
data class FadeResolution(
    val reason: FadeReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val index: Int,
    val arriveMs: Long,
    val nowMs: Long,
    val delayMs: Long,
    val startMs: Long,
    val elapsedMs: Long,
    val progress: Int,
    val stillPlaceholder: Boolean,
    val phaseCode: Int,
    val note: FadeReason? = null,
)

/** 事件封闭集合：壳层发动作，淡入规则收口在 [ExplorefadeHost]。 */
sealed interface FadeEvent {

    /** 按当前时刻、卡片序号、到达时刻取样；序号/时刻非法落 Failed，超六卡槽位落 Degraded，未到起点落 Empty。 */
    data class Probe(
        val nowMs: Long,
        val index: Int,
        val arriveMs: Long,
    ) : FadeEvent

    /** 复位：清空淡入帧（累计统计不清零）。 */
    data object Reset : FadeEvent
}

/** 处置标记：READY 常规；BEFORE 未到起点；RUNNING 动画中；DONE 已收满；OVERFLOW 超槽位；INVALID 非法。 */
enum class FadeMark {
    READY,
    BEFORE,
    RUNNING,
    DONE,
    OVERFLOW,
    INVALID,
}

/** 宿主显式四态：Ready 动画中或收满；Degraded 超出六卡槽位；Empty 未到起点占位；Failed 入参非法。 */
sealed interface FadeStage {

    data object Ready : FadeStage

    data object Degraded : FadeStage

    data object Empty : FadeStage

    data object Failed : FadeStage
}
