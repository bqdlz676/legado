package io.legado.app.core.host.statusbatt

/**
 * 阅读页顶栏电量模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径约定：
 * - 电量读数 level 为 0–100 的整数；充电标志 charging 为布尔；
 * - 图标档位 0–4 按电量五段划分；低电提醒阈值由包内常量收口；
 * - 结果走封闭四态 [BattOutcome]，禁止用 null 兜底空态或失败态。
 */

/** 电量宿主显式四态：Ready / Degraded / Empty / Failed。 */
sealed interface BattOutcome {

    /** 常规：电量落在 [0,100]，档位、低电判定与文案键均可直接消费。 */
    data class Ready(
        val level: Int,
        val charging: Boolean,
        val iconTier: Int,
        val lowWarn: Boolean,
        val textKey: String,
    ) : BattOutcome

    /** 降级：电量越出可读区间上沿但可钳制到 100，note 供回查越界类型。 */
    data class Degraded(
        val level: Int,
        val charging: Boolean,
        val iconTier: Int,
        val textKey: String,
        val note: String,
    ) : BattOutcome

    /** 空态：电量读数未知，等待系统电量广播回填。 */
    data class Empty(
        val reasonKey: String,
        val suggestion: String,
    ) : BattOutcome

    /** 失败：电量读数落在不可修复区间，丢弃本次刷新。 */
    data class Failed(
        val errorKey: String,
        val suggestion: String,
    ) : BattOutcome
}

/** 电量包内固定常量：合法区间、档位宽度与低电阈值。 */
object BattConst {

    /** 电量读数下限。 */
    const val LEVEL_MIN: Int = 0

    /** 电量读数上限。 */
    const val LEVEL_MAX: Int = 100

    /** 可修复上沿：101 钳制到 100 走 Degraded；超过此值走 Failed。 */
    const val RECOVERABLE_MAX: Int = 101

    /** 未知读数哨兵：与合法区间不相交，命中走 Empty。 */
    const val UNKNOWN_SENTINEL: Int = -1

    /** 低电提醒阈值：电量 ≤ 该值即提醒。 */
    const val LOW_THRESHOLD: Int = 15

    /** 档位宽度：每 25 电量一档，共 0–4 五档。 */
    const val TIER_WIDTH: Int = 25
}
