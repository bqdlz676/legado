package io.legado.app.core.world

/**
 * 通行规则侧只读查询：由同一份 [WorldSnapshot] 判地表 / 水面可否通行（MAP-STATE-01 消费者之一）。
 *
 * 同源口径：可通行布尔不在这里独立判季节 / 天气，而是取 [SurfaceState.derive] 的结果——
 * 与冰面渲染材质键出自同一推导对象，杜绝「画成冰面却仍挡人」或反之的分叉。
 *
 * 规则口径（MAP-STATE-01）：冬季 / 降雪时水面结冰，冰面可通行；其余水面开放不可通行；
 * 陆地恒可通行。本件只给规则布尔，不做寻路、不记路径。
 */
class PassageRuleQuery(
    private val snapshot: WorldSnapshot,
) {
    /** 任意地表类别可否通行；类别缺省按水面判。 */
    fun passable(kind: SurfaceState.Kind = SurfaceState.Kind.WATER): Boolean =
        SurfaceState.derive(snapshot, kind).passable

    /** 当前水面是否可通行（结冰可过，开放水面不可过）。 */
    fun waterPassable(): Boolean = passable(SurfaceState.Kind.WATER)

    /** 当前水面是否已结冰；与渲染侧 [SurfaceState.frozen] 同源同值。 */
    fun waterFrozen(): Boolean = SurfaceState.derive(snapshot).frozen
}
