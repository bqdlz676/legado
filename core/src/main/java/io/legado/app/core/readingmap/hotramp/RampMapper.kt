package io.legado.app.core.readingmap.hotramp

/**
 * 计数 → 色阶映射内核：强度落档取色；零值透明。
 *
 * 〔口径〕
 * 1. value ≤ 0 或非有限 → [RampArgb.TRANSPARENT]（零值透明，不占最低档实色）；
 * 2. 阈值等号归上一档：value == stop.minValue 入该档；低于首档落首档，高于末档封顶末档；
 * 3. stops 空表：正值也回 TRANSPARENT，避免无档可落时给错实色（上层须先备档表）；
 * 4. 纯函数、不可变；本件只做有序比较，浮点等值校验由测试侧走容差断言。
 */
object RampMapper {

    /**
     * 映射入口。
     *
     * 为什么收口在本入口：格内强度与档表只由上层注入，本入口不就地改写；落档取色只随
     * 本入口推进，同输入重复映射结论一致。
     *
     * @param value 格内强度
     * @param stops 升序色阶档表（[RampStop.minValue] 单调不减）
     */
    fun map(value: Double, stops: List<RampStop>): Long {
        if (!value.isFinite() || value <= 0.0) return RampArgb.TRANSPARENT
        if (stops.isEmpty()) return RampArgb.TRANSPARENT
        var picked = stops.first()
        for (stop in stops) {
            if (value < stop.minValue) break   // 已超出当前档下界，后续档更高，停在首条未达档
            picked = stop
        }
        return picked.argb
    }
}
