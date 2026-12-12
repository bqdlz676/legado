package io.legado.app.ui.map.globe.astro.cosmo

/**
 * 国学叠加层的**视觉取值桥**：把 `CosmoParams` 里的 alpha / 倍率，按「当令 / 未当令」「有无交互」翻成宿主能直接用的数。
 *
 * 为什么需要这一层：`CosmoLayer` 只吐数据图元（`GlobeDot.active: Boolean`），不带 alpha；
 * 宿主画点时就自己写了个 0.55f 的中庸值（见 H8），于是「当令 0.92 / 未当令 0.35」这两条规格口径
 * **一次都没生效**，而常量断言全绿——常量写了、测了，却没人取。桥的意义是把「取哪个常量」这件事
 * 收成一处纯函数，宿主一行调用即可，不必再自己判 active 后手写数字。
 *
 * 口径：
 * - 只做映射，不持有状态、不读时钟、不碰 UI；
 * - 任何非法输入（NaN 等）回落到常量本值，不参与计算（本对象不做插值，插值是 UI 动画的事）；
 * - 与 `CosmoParams` 同源：这里出现的每个数字都必须能在 `CosmoParams` 里指到。
 */
object CosmoVisual {

    /** 五方锚点的 alpha：当令取 [CosmoParams.ANCHOR_ALPHA_ACTIVE]，未当令取 [CosmoParams.ANCHOR_ALPHA_DORMANT]。 */
    fun anchorAlpha(active: Boolean): Float =
        if (active) CosmoParams.ANCHOR_ALPHA_ACTIVE else CosmoParams.ANCHOR_ALPHA_DORMANT

    /**
     * 物候锋线 alpha：恒 [CosmoParams.HOU_LINE_ALPHA]（0.20）。
     * 为什么不随当令变化：物候线是「一条锋线」不是「一组可当令的锚点」，规格只给了它一个透明度；
     * 若将来需要强弱，应先改规格再改这里，不在实现里自造第二档。
     */
    fun houLineAlpha(): Float = CosmoParams.HOU_LINE_ALPHA

    /**
     * 雪线白的 alpha：[CosmoParams.SNOW_WHITE_ALPHA]（0.85，§4.3 第 7 条「雪线白用 `bgPage` alpha 0.85」）。
     * 为什么只给 alpha 不给颜色：颜色必须是 `bgPage` token 本值（规格硬禁自造白），
     * 本层若把 `0xFFF7F1E6` 写进来就成了第二个色源；宿主取 token 再乘这个 alpha 即可。
     * 雪线本身不画线，走既有积雪阈值着色（冲突 16），所以这里只有透明度一个出口。
     */
    fun snowWhiteAlpha(): Float = CosmoParams.SNOW_WHITE_ALPHA

    /** 直射点光点直径（dp）：[CosmoParams.SUBSOLAR_DOT_DIAMETER_DP]，与锚点同径、靠 alpha 分主次。 */
    fun subsolarDotDiameterDp(): Float = CosmoParams.SUBSOLAR_DOT_DIAMETER_DP

    /** 五方锚点直径（dp）：[CosmoParams.ANCHOR_DOT_DIAMETER_DP]，与直射点同径（规格明确不靠缩径分主次）。 */
    fun anchorDotDiameterDp(): Float = CosmoParams.ANCHOR_DOT_DIAMETER_DP

    /**
     * 悬停放大倍率：[CosmoParams.HOVER_SCALE]（1.3，C-13 的「外扩 1.3×」）。
     * 注意与 `HOVER_GLOW_SCALE`（1.08，辉光半径）**不是一个语义**：一个是控件热区 / 图形放大，一个是辉光底盘。
     */
    fun hoverScale(): Float = CosmoParams.HOVER_SCALE

    /** 按下放大倍率：[CosmoParams.PRESS_SCALE]（1.6，C-14 第一阶段）、时长 [CosmoParams.PRESS_DURATION_MS]。 */
    fun pressScale(): Float = CosmoParams.PRESS_SCALE

    /** 按压放大之后回到呼吸的时长（毫秒）：[CosmoParams.PRESS_DURATION_MS]。 */
    fun pressDurationMs(): Long = CosmoParams.PRESS_DURATION_MS

    /** 悬停过渡时长（毫秒）：[CosmoParams.HOVER_DURATION_MS]。 */
    fun hoverDurationMs(): Long = CosmoParams.HOVER_DURATION_MS

    /** 呼吸周期（毫秒）：[CosmoParams.PULSE_PERIOD_MS]。 */
    fun pulsePeriodMs(): Long = CosmoParams.PULSE_PERIOD_MS
}
