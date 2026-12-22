package io.legado.app.ui.map.hud

/**
 * MAP-HUD-01 · 地图 HUD 独立层模型（纯 JVM，平台无关）。
 *
 * 〔分层口径〕罗盘 / 比例尺 / 图例 / 图层开关 / 缩放条是独立于 3D 渲染的 HUD 层：
 * HUD 的显隐、读数、布局不参与 3D 帧预算，关闭 3D 层后 HUD 仍可独立显示；
 * 渲染层只把当前读数（方位、比例尺、缩放档）喂给本模型，不反过来决定 HUD 存亡。
 *
 * 〔kill switch〕HUD 装配失败（[loadFailed]）只隐藏 HUD 自身，不遮地图、不挡 3D 画面；
 * 与规格「HUD 加载失败隐藏 HUD 不遮地图」对齐。
 */
data class LegendEntry(
    val label: String,
    /** 色块 / 图元键，由渲染层映射到具体配色；HUD 层不写死 hex。 */
    val swatchKey: String,
)

/**
 * 比例尺读数。
 * @param metersPerPixel 当前投影下每像素代表的地面米数
 * @param screenWidthPx 画布宽度（px），用于把比例尺长度收进合理区间
 */
data class ScaleBar(
    val metersPerPixel: Double,
    val screenWidthPx: Int,
) {
    init {
        require(metersPerPixel > 0) { "比例尺米/像素必须为正" }
        require(screenWidthPx > 0) { "画布宽度必须为正" }
    }

    /** 目标比例尺段长度（px）：约占画布宽度 1/4，下限 72px。 */
    private val targetBarPx: Int
        get() = (screenWidthPx / 4).coerceAtLeast(72)

    /**
     * 取「好看」的比例尺代表值：1 / 2 / 5 × 10^n 米，使该值对应的像素长度尽量贴近目标段长。
     * 返回 Pair(代表地面距离米, 该距离对应的像素长度)。
     */
    fun niceSegment(): Pair<Double, Int> {
        val targetMeters = targetBarPx * metersPerPixel
        val exponent = Math.floor(Math.log10(targetMeters)).toInt()
        val base = Math.pow(10.0, exponent.toDouble())
        for (factor in doubleArrayOf(1.0, 2.0, 5.0, 10.0)) {
            val meters = factor * base
            val px = (meters / metersPerPixel).toInt()
            if (px >= targetBarPx) return meters to px
        }
        val meters = 10.0 * base
        return meters to (meters / metersPerPixel).toInt()
    }

    /** 比例尺文案：≥1000 米折公里，保留一位小数。 */
    fun label(): String {
        val (meters, _) = niceSegment()
        return if (meters >= 1000.0) {
            val km = meters / 1000.0
            "${String.format("%.1f", km)} km"
        } else {
            "${meters.toInt()} m"
        }
    }
}

/**
 * HUD 整层只读模型。
 *
 * @param bearingDeg 罗盘方位角（度，正北 0，顺时针）
 * @param scale 比例尺读数；null 表示当前视图无地面尺度（如纯星空），比例尺件隐藏
 * @param legend 图例条目；空表隐藏图例件
 * @param zoom 当前缩放标量
 * @param zoomMin / zoomMax 缩放条上下界
 * @param hudEnabled 用户 / 开关层是否允许 HUD 出现
 * @param loadFailed HUD 装配是否失败（kill switch：失败只隐藏自身）
 */
data class MapHudModel(
    val bearingDeg: Float,
    val scale: ScaleBar?,
    val legend: List<LegendEntry>,
    val zoom: Float,
    val zoomMin: Float,
    val zoomMax: Float,
    val hudEnabled: Boolean = true,
    val loadFailed: Boolean = false,
) {
    /** HUD 整层是否可见：允许且未装配失败；与 3D 帧是否在渲刷新解耦。 */
    fun visible(): Boolean = hudEnabled && !loadFailed

    /** 罗盘是否可见。 */
    fun compassVisible(): Boolean = visible()

    /** 比例尺是否可见：层可见且有尺度读数。 */
    fun scaleVisible(): Boolean = visible() && scale != null

    /** 图例是否可见：层可见且有条目。 */
    fun legendVisible(): Boolean = visible() && legend.isNotEmpty()

    /** 缩放条是否可见。 */
    fun zoomBarVisible(): Boolean = visible()

    /** 缩放值夹紧到上下界；缩放条拖动不越界。 */
    fun clampedZoom(): Float = zoom.coerceIn(zoomMin, zoomMax)

    init {
        require(zoomMax >= zoomMin) { "缩放上界不得小于下界" }
    }
}
