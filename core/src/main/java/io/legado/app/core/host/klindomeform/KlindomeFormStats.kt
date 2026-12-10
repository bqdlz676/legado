package io.legado.app.core.host.klindomeform

// 统计层：只读 data class，snapshot() 回传自身，companion 给 Empty 默认件。
// 为什么禁手写 copy/equals/hashCode：data class 已按值生成，手写容易漏字段且破坏幂等。

/**
 * 窑体几何派生量快照。
 * 所有数值字段在失败路径也有确定默认（0.0），分级字段取兜底档，比例说明串默认空串，
 * 杜绝 null 穿透到 UI 层。
 */
data class KlindomeFormStats(
    /** 判定码：对应 Model 里的 KlindomeFormCode，Empty 路径默认 EMPTY。 */
    val code: KlindomeFormCode = KlindomeFormCode.EMPTY,

    /** 原始长（入参原样回传，便于对账）。 */
    val length: Double = 0.0,

    /** 原始宽。 */
    val width: Double = 0.0,

    /** 原始拱高。 */
    val arch: Double = 0.0,

    /** 直墙段估算高度：按半宽取，适用条件是传统圆窑/方窑直墙与拱跨同量级。 */
    val wallHeight: Double = 0.0,

    /** 窑室总净高：直墙加拱高，供排布层数对照。 */
    val chamberHeight: Double = 0.0,

    /** 窑底占地面积：长乘宽。 */
    val footprint: Double = 0.0,

    /** 拱顶横截面积：半椭圆拱，半轴取半宽与拱高。 */
    val archArea: Double = 0.0,

    /** 窑室有效容积（容坯量）：直墙长方体加拱顶截面乘以长。 */
    val chamberVolume: Double = 0.0,

    /** 火道扣减比例后可装坯的净容积。 */
    val netCapacity: Double = 0.0,

    /** 折算可装坯件基准数：净容积除以单件基准占位，无量纲。 */
    val capacityUnits: Double = 0.0,

    /** 估算可排布层数：总净高除以单件层厚基准，向下取整口径。 */
    val rackLayers: Double = 0.0,

    /** 形状系数：容积除以底面积，等效平均高度。 */
    val shapeFactor: Double = 0.0,

    /** 长宽比：长除以宽，宽为零时记 0，不除零。 */
    val aspectRatio: Double = 0.0,

    /** 拱跨比：拱高除以宽，反映拱的陡缓。 */
    val riseSpanRatio: Double = 0.0,

    /** 墙跨比：直墙高度除以宽，恒为半宽口径下的 0.5，留作对照。 */
    val wallSpanRatio: Double = 0.0,

    /** 窑体内壁与拱顶内表面积估算，用于核算耐火泥用量。 */
    val innerSurfaceArea: Double = 0.0,

    /** 拱顶弧线长度近似：半椭圆周长的简化估算。 */
    val archCurveLength: Double = 0.0,

    /** 拱脚水平推力分量近似：按跨方比八倍拱高的简支拱口径估算。 */
    val thrustFoot: Double = 0.0,

    /** 升温均匀度评分 0..100：越接近 100 表示长宽与拱深越均衡。 */
    val uniformity: Double = 0.0,

    /** 均匀度分级：均衡 / 一般 / 失衡。 */
    val uniformityTier: KlindomeUniformityTier = KlindomeUniformityTier.FAIR,

    /** 拱顶应力指数：按跨方比拱高的推力线近似，越低越稳。 */
    val stressIndex: Double = 0.0,

    /** 应力安全余量：1 减去归一化应力，负值说明越过观察线。 */
    val stressMargin: Double = 0.0,

    /** 应力分级：安全 / 观察 / 偏险。 */
    val stressTier: KlindomeStressTier = KlindomeStressTier.WATCH,

    /** 容坯量分级：宽裕 / 适中 / 局促。 */
    val capacityTier: KlindomeCapacityTier = KlindomeCapacityTier.ADEQUATE,

    /** 窑底周长：2·(长+宽)，供窑壁砌筑放线对照。 */
    val perimeter: Double = 0.0,

    /** 可垛位估算：底面积除单件底占位基准，排垛时的粗口径。 */
    val rackStands: Double = 0.0,

    /** 拱高适配评语：按拱跨比记陡拱 / 缓拱 / 浅拱。 */
    val archFit: String = "",

    /** 高跨比：窑室总净高除以宽，反映窑型高瘦还是扁宽。 */
    val heightSpanRatio: Double = 0.0,

    /** 单垛基准坯数：容坯基准数除以估算垛位，每垛平均装多少件。 */
    val capacityPerStand: Double = 0.0,

    /** 拱顶截面占底面积比：拱顶相对直墙的体量占比。 */
    val draftRatio: Double = 0.0,

    /** 窑型分级：高瘦 / 方整 / 扁宽。 */
    val shapeTier: KlindomeShapeTier = KlindomeShapeTier.SQUARE,

    /** 沿长方向可排垛位列数估算。 */
    val standsPerRow: Double = 0.0,

    /** 沿宽方向可排垛位排数估算。 */
    val rowCount: Double = 0.0,

    /** 比例失衡说明：正常为空串，降级时写明失衡项。 */
    val ratioNote: String = ""
) {

    /** 只读快照：自身即不可变，直接回传保证两次调用得到同值对象。 */
    fun snapshot(): KlindomeFormStats = this

    companion object {
        /** 空态默认件：全零字段，供 Failed/Empty 路径回传，杜绝 null。 */
        val Empty: KlindomeFormStats = KlindomeFormStats()
    }
}
