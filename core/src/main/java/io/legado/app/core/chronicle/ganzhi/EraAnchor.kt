package io.legado.app.core.chronicle.ganzhi

/**
 * 年号 / 纪年名 → 公元年锚点表。
 *
 * 史料只记「甲子年」时，公历落点要靠确定的年号锚年推（如「开元元年 → 713」）；锚点表由上层
 * 注入，本件不内置全量朝代年表，也不据干支周期反推年号在位区间。查不到锚点返 null，不就近猜。
 *
 * 年份编码与 [GanzhiConverter] 同口径：公元年用整数，公元前为负整数。
 */
class EraAnchor private constructor(private val anchors: Map<String, Int>) {

    /** 查锚年；名不在表内返 null，不按干支循环就近估一个在位年。 */
    fun anchorOf(eraName: String): Int? = anchors[eraName.trim()]

    /** 表内锚点只读副本，供上层核对覆盖范围；返回副本，外部改动不回写本件。 */
    fun entries(): Map<String, Int> = anchors.toMap()

    companion object {
        /** 装配入口：测试 / 生产注入同一份表，换算口径不分叉。 */
        fun of(map: Map<String, Int>): EraAnchor = EraAnchor(map.toMap())

        /**
         * 内置少量通行锚点作缺表兜底；考订冲突时以上层注入表为准，本件不与注入表合并覆盖。
         * 取值依据：贞观元年 627、开元元年 713、洪武元年 1368。
         */
        val defaults: Map<String, Int> = mapOf(
            "贞观元年" to 627,
            "开元元年" to 713,
            "洪武元年" to 1368,
        )

        /** 用内置兜底表装配；上层有考订表时走 [of] 覆盖。 */
        fun withDefaults(): EraAnchor = EraAnchor(defaults)
    }
}
