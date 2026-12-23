package io.legado.app.ui.map.globe.replay.marker

/**
 * 地名分级（附录 F · 三级城池）：
 * - [CAPITAL] 都城：任何缩放级别可见，金光柱 + 印签；
 * - [NORMAL] 郡邑：放大后才浮出，铜光柱 + 静止光点；
 * - [PASS_FERRY] 关隘 / 渡口：不打柱，只画暖金脉冲圆点。
 *
 * 与沙箱侧 [io.legado.app.ui.map.sandbox.CityTier] 三级口径对齐；此处不引用沙箱类型，
 * 避免 globe/replay 与 sandbox 双向耦合。
 */
enum class PlaceTier {
    /** 都城。 */
    CAPITAL,

    /** 郡邑（对应沙箱 COUNTY）。 */
    NORMAL,

    /** 关隘 / 渡口。 */
    PASS_FERRY,
}

/**
 * 分级展示规则纯函数：是否打光柱、是否需要放大才浮出。
 * 渲染层按本表取行为，不在画面里另写分级判断。
 */
object PlaceTierRule {

    /** 该级是否打光柱：关隘渡口不打柱。 */
    fun hasPillar(tier: PlaceTier): Boolean = tier != PlaceTier.PASS_FERRY

    /** 该级是否只在放大后浮出：郡邑 / 关隘渡口近景才显示，都城全局可见。 */
    fun onlyVisibleWhenZoomed(tier: PlaceTier): Boolean = tier != PlaceTier.CAPITAL
}
