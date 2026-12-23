package io.legado.app.core.host.creasefade

/** 折痕消退包：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包；时间一律由入参传入。 */

/**
 * 消退取样结果（全部整数，禁 null）。
 *
 * @property visibility 当前可见度 0–1000。
 * @property gone 是否已完全消失。
 * @property nextCheckMs 下次复检毫秒数；已消失为 0，未消失不低于最小复检间隔。
 * @property sampledAtMs 取样时刻（由壳层传入的 nowMs，宿主不读系统钟）。
 */
data class FadeResult(
    val visibility: Int,
    val gone: Boolean,
    val nextCheckMs: Long,
    val sampledAtMs: Long,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CreasefadeHost]。 */
sealed interface FadeEvent {
    /** 按进度与折痕年龄取样；progress 0–1000、ageMs ≥0，非法落 Failed。 */
    data class Sample(
        val progress: Int,
        val ageMs: Long,
        val nowMs: Long,
    ) : FadeEvent

    /** 复位：清空取样结果（累计统计不清零）。 */
    data object Reset : FadeEvent
}

/** 本包内收口标记：PLAIN 不可见；FRESH 仍可见；EXPIRED 年龄超期被夹紧到零；INVALID 参数非法。 */
enum class FadeMark {
    PLAIN,
    FRESH,
    EXPIRED,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 常规取样；[Degraded] 发生过超期夹紧；[Empty] 尚未取样；[Failed] 入参非法。
 */
sealed interface FadeStage {

    data object Ready : FadeStage

    data object Degraded : FadeStage

    data object Empty : FadeStage

    data object Failed : FadeStage
}
