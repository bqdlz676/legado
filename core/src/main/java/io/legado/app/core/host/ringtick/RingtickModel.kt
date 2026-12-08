package io.legado.app.core.host.ringtick

/**
 * 环上刻度分布模型：纯 JVM 纯数据，本包独立声明记录、快照、事件与四态，
 * 不引用其他 host 包（siblingFree）。角位一律整数度，刻度间距走整数除法。
 */

/**
 * 刻度输入规格。
 *
 * @property chapterCount 章数；<=0 视为目录缺失，落 Empty。
 * @property perimeterPx 环周长（整数像素）；<=0 时角位仍可给，像素间距退化为 0，落 Degraded。
 */
data class TickSpec(
    val chapterCount: Int,
    val perimeterPx: Int,
)

/**
 * 单个刻度槽位。
 *
 * @property index 章下标（从 0 起）。
 * @property angleDeg 角位（度，整数，归一化到 [0, 359]）。
 * @property major 是否主刻度（每 majorEvery 章一根主刻度，其余为次刻度）。
 */
data class TickSlot(
    val index: Int,
    val angleDeg: Int,
    val major: Boolean,
)

/**
 * 刻度分布快照。
 *
 * @property slots 全部刻度槽位，按章下标升序。
 * @property spacingDegrees 相邻刻度角距（度，整数向下取整）。
 * @property spacingPx 相邻刻度像素距（整数；周长缺失时为 0）。
 * @property majorEvery 主刻度间隔（章数）。
 */
data class TickState(
    val slots: List<TickSlot>,
    val spacingDegrees: Int,
    val spacingPx: Int,
    val majorEvery: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [RingtickHost]。 */
sealed interface RingtickEvent {

    /** 给出章数与环周长。 */
    data class SetSpec(val chapterCount: Int, val perimeterPx: Int) : RingtickEvent

    /** 复位：清空刻度分布（累计统计不清零）。 */
    data object Reset : RingtickEvent

    /** 数据源报缺 / 报错，携带原因；落 Failed。 */
    data class DataMissing(val reason: String) : RingtickEvent
}

/**
 * 本包内收口标记：
 * [PLAIN] 常规；[CLAMPED] 输入越界被夹紧；[INVALID] 非法输入被拒；
 * [DEGRADED_PERIMETER] 周长缺失，像素间距退化。
 */
enum class RingtickMark {
    PLAIN,
    CLAMPED,
    INVALID,
    DEGRADED_PERIMETER,
}

/**
 * 宿主显式四态：
 * [Ready] 常规可绘；[Degraded] 周长缺失；[Empty] 章数缺失或未给规格；
 * [Failed] 数据源报错，携带原因。
 */
sealed interface RingtickStage {

    data object Ready : RingtickStage

    data object Degraded : RingtickStage

    data object Empty : RingtickStage

    data object Failed : RingtickStage
}
