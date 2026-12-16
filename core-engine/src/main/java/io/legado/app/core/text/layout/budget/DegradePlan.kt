package io.legado.app.core.text.layout.budget

/**
 * 档位对应的附加层开关集合。
 *
 * 〔不可变〕六枚布尔各自闸住一类附加成本，构造后只读；裁决出档位后由接线层逐位取用，
 * 不在开关集合里再算档位。正文直出不在开关内——任何档位都保留正文。
 *
 * @property prefetch 预取窗口：翻页前预排相邻页。
 * @property motion 浮层与翻页动效：逐帧位移 / 辉光 / 粒子类附加动画。
 * @property qualityCheck 质检：成页后的错字、叠字、断行复检。
 * @property properNameLine 专名线：人名 / 地名 / 书名名号线绘制。
 * @property noteArea 注区：夹注、眉批等随文注层排版。
 * @property figurePlate 图版：插图、表框、图注一块成版。
 */
data class Switches(
    val prefetch: Boolean,
    val motion: Boolean,
    val qualityCheck: Boolean,
    val properNameLine: Boolean,
    val noteArea: Boolean,
    val figurePlate: Boolean,
) {

    companion object {
        /** 满档：六类附加层全开。 */
        val FULL = Switches(prefetch = true, motion = true, qualityCheck = true, properNameLine = true, noteArea = true, figurePlate = true)

        /** 仅关预取。 */
        val NO_PREFETCH = Switches(prefetch = false, motion = true, qualityCheck = true, properNameLine = true, noteArea = true, figurePlate = true)

        /** 关预取与动效。 */
        val NO_MOTION = Switches(prefetch = false, motion = false, qualityCheck = true, properNameLine = true, noteArea = true, figurePlate = true)

        /** 简排版：再关质检与专名线，注区、图版仍挂。 */
        val MINIMAL = Switches(prefetch = false, motion = false, qualityCheck = false, properNameLine = false, noteArea = true, figurePlate = true)

        /** 单页直出：六类全关，只留正文。 */
        val PAGE_ONLY = Switches(prefetch = false, motion = false, qualityCheck = false, properNameLine = false, noteArea = false, figurePlate = false)
    }
}

/**
 * 档位到开关集合的固定映射。
 *
 * 为什么映射收口在一处：削减顺序（预取 → 动效 → 质检 / 专名线 → 注区 / 图版）是性能与排版
 * 观感的权衡结论，散到各消费方会出现同档不同开关的漂移；这里只出不可变快照，不改运行状态。
 */
object DegradePlan {

    /** 取某档对应的开关集合。 */
    fun switchesFor(tier: Tier): Switches = when (tier) {
        Tier.FULL -> Switches.FULL
        Tier.NO_PREFETCH -> Switches.NO_PREFETCH
        Tier.NO_MOTION -> Switches.NO_MOTION
        Tier.MINIMAL -> Switches.MINIMAL
        Tier.PAGE_ONLY -> Switches.PAGE_ONLY
    }
}
