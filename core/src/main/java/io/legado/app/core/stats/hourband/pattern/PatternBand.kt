package io.legado.app.core.stats.hourband.pattern

import io.legado.app.core.stats.hourband.slot.HourSlot

/**
 * 一天六档阅读时段：夜间 / 清晨 / 上午 / 午间 / 下午 / 黄昏。
 *
 * 边界含等号：[fromHour] 与 [toHour] 都算在本档内；夜间跨零点（23 点与 0..4 点同档），
 * 由 [wrapsMidnight] 标记。六档首尾相接覆盖 0..23，不漏格、不重叠。
 *
 * 档位边界是产品口径，后续要调时段只改本枚举常数，折分与读法件不动。
 *
 * @property label 时段短名，供句式与展示复用
 * @property fromHour 起始整点（含）
 * @property toHour 结束整点（含）
 * @property wrapsMidnight true = 跨零点段（fromHour > toHour）
 */
enum class PatternBand(
    val label: String,
    val fromHour: Int,
    val toHour: Int,
    val wrapsMidnight: Boolean,
) {

    /** 夜间：23, 0, 1, 2, 3, 4（跨零点）。 */
    NIGHT("夜间", 23, 4, true),

    /** 清晨：5, 6, 7。 */
    DAWN("清晨", 5, 7, false),

    /** 上午：8, 9, 10, 11。 */
    FORENOON("上午", 8, 11, false),

    /** 午间：12, 13。 */
    NOON("午间", 12, 13, false),

    /** 下午：14, 15, 16, 17。 */
    AFTERNOON("下午", 14, 17, false),

    /** 黄昏：18, 19, 20, 21, 22。 */
    DUSK("黄昏", 18, 22, false);

    /** 小时是否落在本档；非法小时不算任何档。 */
    fun contains(hour: Int): Boolean = when {
        !HourSlot.isValid(hour) -> false
        wrapsMidnight -> hour >= fromHour || hour <= toHour
        else -> hour in fromHour..toHour
    }

    companion object {

        /**
         * 小时归档；0..23 必落唯一一档。
         *
         * 越界的小时先按 [HourSlot.clamp] 钳到端点再归档——统计口径本身就是「近 0 点」与
         * 「近 23 点」，钳制比抛异常更符合展示层需要，也避免上层脏小时把整屏统计打崩。
         */
        fun bandOf(hour: Int): PatternBand {
            val safe = HourSlot.clamp(hour).hour
            return values().first { it.contains(safe) }
        }
    }
}
