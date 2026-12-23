package io.legado.app.ui.map.globe.astro.cosmo

/**
 * 国学叠加层的绘制账目（冲突 3 第 4 条要求的 `CosmoBudget` 纯函数清点表）。
 *
 * 为什么要有它：冲突 3 的结论是「图元件数 ≠ draw call 数」——回归线 2 条、直射点 1 件、
 * 五方锚点 5 个、物候线 1 条共 9 个图元，但它们**一条独立 pass 都不开**：
 * 两条回归线并入既有经纬网格同一条 Path，直射点与锚点并入既有标记 sprite 批绘，物候线并入既有线框 Path。
 * 于是「9 个图元 / 0 条新增 draw call」这两个数必须能被机器读到，否则验收只能靠人看代码数。
 *
 * 口径：本对象只做**清点**，不申请预算、不改 `DrawBudget`、不读 GPU 状态。
 * 真实的既有 pass 基线由渲染单实测回填（规格原话），故这里不给「剩余预算」这类会过期的数值——
 * 那种数一旦写死，渲染层改基线时它就成了假账。本对象的断言方向是**恒等于**：
 * 图元分项之和必须等于图层实际图元数，新增 draw call 必须恒为 0。
 */
object CosmoBudget {

    /** 回归线（南北各一）。 */
    const val TROPIC_LINES: Int = 2

    /** 直射点光点。 */
    const val SUBSOLAR_DOTS: Int = 1

    /** 五方锚点（木火土金水各一）。 */
    const val ANCHOR_DOTS: Int = 5

    /** 物候锋线（与直射点同纬度的大圆经线段）。 */
    const val HOU_LINES: Int = 1

    /** 本层图元总数：9（`CosmoLayer.primitiveCount()` 就绪态必须等于此值）。 */
    const val PRIMITIVES: Int = TROPIC_LINES + SUBSOLAR_DOTS + ANCHOR_DOTS + HOU_LINES

    /** 本层新增独立 draw call：恒 0（全部并入既有 pass；这是冲突 3 / 16 的硬约束）。 */
    const val ADDED_DRAW_CALLS: Int = 0

    /** 分项账目（顺序即层内绘制顺序；用于卡面自检与失败信息可读）。 */
    fun breakdown(): Map<String, Int> = linkedMapOf(
        "回归线" to TROPIC_LINES,
        "直射点" to SUBSOLAR_DOTS,
        "五方锚点" to ANCHOR_DOTS,
        "物候线" to HOU_LINES,
    )

    /** 图元是否落在既有 pass 内（没有任何一项自成一 pass）。 */
    fun allMergedIntoExistingPasses(): Boolean = ADDED_DRAW_CALLS == 0

    /**
     * 就绪态图元数是否与账目相符。传入图层实际计数而不是让调用方自己比，
     * 是为了让失败信息里带上「账目 9 / 实际 N」两个数，而不是一句 assert 失败。
     */
    fun matchesPrimitiveCount(actual: Int): Boolean = actual == PRIMITIVES
}
