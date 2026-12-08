package io.legado.app.core.host.cutstep

/**
 * 切口阶梯索引包：总页数与档数切成若干页段，纯 JVM 纯整数，本包独立声明，不引用其他 host 包。
 */

/**
 * 单档页段。
 *
 * @property seq 档序，从 1 起。
 * @property startPage 起始页（闭区间，页码从 1 起）。
 * @property endPage 结束页（闭区间）。
 * @property depth 本档页数。
 * @property shallow 档深是否小于最小档深 4。
 */
data class StepTier(
    val seq: Int,
    val startPage: Int,
    val endPage: Int,
    val depth: Int,
    val shallow: Boolean,
)

/**
 * 阶梯装配结果（全部整数，禁 null）。
 *
 * @property totalPages 总页数（入参原值）。
 * @property tierCount 档数。
 * @property tiers 各档页段序列，按档序排列。
 * @property shallowCount 档深小于 4 的档数。
 */
data class StepResult(
    val totalPages: Int,
    val tierCount: Int,
    val tiers: List<StepTier>,
    val shallowCount: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CutstepHost]。 */
sealed interface StepEvent {

    /** 按总页数与档数切档；非法入参落 Failed，页数或档数为 0 落 Empty。 */
    data class Layout(
        val totalPages: Int,
        val tierCount: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空切档结果（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 档深均达标；SHALLOW 存在浅档；PAGES_ZERO 页数为零；TIERS_ZERO 档数为零；INVALID 入参非法。 */
enum class StepMark {
    READY,
    SHALLOW,
    PAGES_ZERO,
    TIERS_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 切档正常；Degraded 存在浅档；Empty 页数或档数为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
