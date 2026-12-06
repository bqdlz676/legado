package io.legado.app.core.stats.hourband.slot

/**
 * 一天 24 个整点格之一：hour 取值 0..23。
 *
 * 为什么越界走 null 而不是默认格：脏小时（-1、24、空值）落进默认格会把分布画歪，
 * 工厂返 null 让上层显式兜底；需要钳制口径时另走 [clamp]，两条语义不混。
 *
 * @property hour 整点 0..23；构造由 [of] 把关，直接构造需自证合法
 */
data class HourSlot(val hour: Int) {

    init {
        require(hour in 0 until SIZE) { "小时越界：$hour（应为 0..23）" }
    }

    companion object {

        /** 一日格数。 */
        const val SIZE: Int = 24

        /** 小时是否落在 0..23；纯判定，不构造对象。 */
        fun isValid(hour: Int): Boolean = hour in 0 until SIZE

        /** 合法小时入格；越界返回 null（不抛异常给脏数据流）。 */
        fun of(hour: Int): HourSlot? = if (isValid(hour)) HourSlot(hour) else null

        /** 越界钳到最近端点：<0 钳 0，>23 钳 23；合法值原样返回。 */
        fun clamp(hour: Int): HourSlot = HourSlot(hour.coerceIn(0, SIZE - 1))
    }
}
