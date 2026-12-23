package io.legado.app.core.layers

import io.legado.app.core.globe.GlobeProjection
import io.legado.app.core.globe.GlobeTileContract
import io.legado.app.core.globe.GlobeVec3
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * 五方锚点（中原 / 东 / 西 / 南 / 北）几何与可见性裁决内核（纯 JVM 纯函数，零平台依赖）。
 * 归属：落点经纬、正面半球判定、球面到归一化屏幕坐标投影、标签避让偏移、互相间距与过密
 * 聚合结论，全是纯几何；绘制、密度换算、着色、动画归上层，本件不持画布、不读时钟 / 网络 / 文件。
 * 规格锚点：落点切片-27:211；中国区盒 18–45N / 73–135E 切片-27:212；直径 8dp = 标记点
 * 4dp 两倍、热区 48dp 切片-27:213,284；间距 / 标签距 8dp 切片-27:290,291；取色非当令
 * `textTertiary` alpha 0.35、当令 `brandGold` 切片-27:284,320。
 * 边界口径：相机 / 视口 / 缩放档 / 显式视场角非法、极区切线基退化 → [Rejected]；背面半球 /
 * 出屏 / 落出规格盒的锚点不进可见列表，保留在 excluded 清单附原因；避让与聚合确定性。
 */

/**
 * 五方枚举；落点经纬逐字对齐切片-27:211，顺序固定（避让破平与聚合分组按此序，禁重排）。
 * @param displayName 方位中文名；@param lat 纬度（度）；@param lng 经度（度）
 */
enum class Cardinal(
    val displayName: String,
    val lat: Double,
    val lng: Double,
) {
        /** 中原 (34.0, 112.0)，切片-27:211。 */
    CENTRAL("中原", 34.0, 112.0),
    /** 东 (34.0, 117.0)，切片-27:211。 */
    EAST("东", 34.0, 117.0),
    /** 西 (34.0, 107.0)，切片-27:211。 */
    WEST("西", 34.0, 107.0),
    /** 南 (30.0, 112.0)，切片-27:211。 */
    SOUTH("南", 30.0, 112.0),
    /** 北 (38.0, 112.0)，切片-27:211。 */
    NORTH("北", 38.0, 112.0),
}

/** 剔除原因分类；留痕供上层复盘，不静默丢弃。 */
enum class ExclusionReason {
    /** 相机背面半球（视线点积 ≤ 深度容差）。 */
    BACK_HEMISPHERE,
    /** 正面半球但投影出归一化视口 [0,1] 之外。 */
    OFF_SCREEN,
    /** 落点越出切片-27:212 中国区盒（五点由规格锁定，此分支为防御性留痕）。 */
    OUT_OF_SPEC_BOX,
    /** 相机侧输入退化，锚点随整体拒绝留痕。 */
    INPUT_DEGENERATE,
}

/**
 * 一条锚点几何快照；纯描述数据，不含任何可绘制对象。
 * @param visible 是否进可见列表（正面半球 + 在屏内 + 在规格盒内）
 * @param screenX/screenY 归一化屏坐标 ∈ [0,1]（y 向下）；不可见时为 NaN 哨兵，不返 null
 * @param labelDx/labelDy 标签锚点相对标记点的归一化偏移（含避让后偏移）
 * @param inSpecBox 是否落在切片-27:212 中国区盒内
 * @param colorToken 取色 token 名（只引 token，不持裸色值）；@param alpha 色透明度档
 */
data class AnchorSlot(
    val cardinal: Cardinal,
    val lat: Double,
    val lng: Double,
    val visible: Boolean,
    val screenX: Double,
    val screenY: Double,
    val labelDx: Double,
    val labelDy: Double,
    val inSpecBox: Boolean,
    val colorToken: String,
    val alpha: Double,
)

/** 被剔除锚点留痕：方位、落点、原因分类与可读细节。 */
data class ExcludedAnchor(
    val cardinal: Cardinal,
    val lat: Double,
    val lng: Double,
    val reason: ExclusionReason,
    val detail: String,
)

/** 过密聚合结论：热区重叠时上层按组聚合显示，而不是重叠绘制。@param required 是否需要聚合；@param groups 聚合分组（每组 ≥2）；@param reason 裁决理由 */
data class AggregationDecision(
    val required: Boolean,
    val groups: List<List<Cardinal>>,
    val reason: String,
)

/** 裁决结果封闭族：可落位 / 拒绝两类，恒非 null，不抛异常穿透。 */
sealed interface CardinalAnchorGeometry {
    /** 输入合法：可见锚点、剔除留痕、间距与聚合结论。 */
    data class Resolved(
        val slots: List<AnchorSlot>,
        val excluded: List<ExcludedAnchor>,
        /** 可见锚点两两屏幕归一化最近距；可见不足 2 个时为 NaN 哨兵。 */
        val minScreenGap: Double,
        /** 五方两两球面球心角最近值（度）。 */
        val minWorldAngleDeg: Double,
        val aggregation: AggregationDecision,
    ) : CardinalAnchorGeometry

    /** 输入非法：不产出锚点几何，原因可读、可回源。 */
    data class Rejected(val reason: String) : CardinalAnchorGeometry
}

/** 五方锚点几何裁决内核（纯函数）；规格常量与兜底口径集中在头部，分支内禁散落魔法数。 */
object CardinalAnchorGeometryResolver {

    // ── 规格常量（锚到切片行号；兜底值在交付报告逐条注明理由）──

    /** 中国区盒纬度下限（度）：切片-27:212「18–45N」。 */
    const val BOX_LAT_MIN: Double = 18.0
    /** 中国区盒纬度上限（度）：切片-27:212。 */
    const val BOX_LAT_MAX: Double = 45.0
    /** 中国区盒经度下限（度）：切片-27:212「73–135E」。 */
    const val BOX_LNG_MIN: Double = 73.0
    /** 中国区盒经度上限（度）：切片-27:212。 */
    const val BOX_LNG_MAX: Double = 135.0
    /** 锚点视觉直径 dp：切片-27:213,284；= 既有标记点 4dp 的 2 倍。 */
    const val ANCHOR_DIAMETER_DP: Double = 8.0
    /** 热区边长 dp（外扩口径）：切片-27:213,284；既有 `HIT_ZONE_SIDE_DP=48f`。 */
    const val HIT_ZONE_SIDE_DP: Double = 48.0
    /** 标签间距下限 / 标签距标记 dp：切片-27:290,291；既有 `LABEL_GAP_DP=8f`。 */
    const val LABEL_GAP_DP: Double = 8.0
    /** 非当令态透明度：切片-27:284,320「alpha 0.35」。 */
    const val INACTIVE_ALPHA: Double = 0.35
    /** 当令态透明度：兜底——切片-27:320 未给当令 alpha，按全不透明口径。 */
    const val ACTIVE_ALPHA: Double = 1.0
    /** 非当令取色 token：切片-27:320 `textTertiary`。 */
    const val INACTIVE_TOKEN: String = "textTertiary"
    /** 当令取色 token：切片-27:284,320 `brandGold`。 */
    const val ACTIVE_TOKEN: String = "brandGold"
    /** 方位示意层级：切片-27:211「均标 tier3 方位示意」。 */
    const val TIER: Int = 3
    /** 缩放档下限：复用 `GlobeTileContract.MIN_ZOOM`。 */
    const val MIN_ZOOM: Int = GlobeTileContract.MIN_ZOOM
    /** 缩放档上限：复用 `GlobeTileContract.MAX_ZOOM=18`。 */
    const val MAX_ZOOM: Int = GlobeTileContract.MAX_ZOOM
    /** 视场角 / 跨度上限（度）：对齐 `CameraFocusContract.MAX_MIN_SPAN_DEG=180.0`。 */
    const val MAX_SPAN_DEG: Double = 180.0
    /** 视场角 / 跨度下限（度）：对齐 `CameraFocusContract.MIN_SPAN_FLOOR_DEG=0.05`。 */
    const val MIN_SPAN_DEG: Double = 0.05
    /** 极区退化纬度阈值（度）：复用 `GlobeTileContract.POLAR_DEGENERATE_LAT=85.0`。 */
    const val POLAR_DEGENERATE_LAT: Double = GlobeTileContract.POLAR_DEGENERATE_LAT
    /** 正面半球深度容差：复用 `GlobeProjection.DEPTH_EPS`。 */
    private val DEPTH_EPS: Double = GlobeProjection.DEPTH_EPS
    /** 零向量长度平方下限：低于此值视为切线基退化。 */
    private const val BASIS_EPS2: Double = 1e-12

    // ── 拒绝原因常量：集中一处，测试与上层按同一文案回源。 ──
    /** 相机经纬非有限（NaN / 无穷）。 */
    const val REASON_NONFINITE_CAMERA: String = "相机经纬非有限值（NaN/无穷），无法建立视线基"
    /** 相机经纬越界：纬度须 ∈ [-90,90]，经度须 ∈ [-180,180]。 */
    const val REASON_CAMERA_OUT_OF_RANGE: String = "相机经纬越界：纬度须 ∈ [-90,90]，经度须 ∈ [-180,180]"
    /** 屏宽高非法：须为有限正值。 */
    const val REASON_INVALID_SCREEN: String = "屏宽高非法：须为有限正值，无法归一化屏幕坐标"
    /** 缩放档越界：须 ∈ [MIN_ZOOM, MAX_ZOOM]。 */
    const val REASON_ZOOM_OUT_OF_RANGE: String = "缩放档越界：须 ∈ [0,18]，越界显式拒入不静默夹取"
    /** 显式视场角非法：须为有限值且 ∈ (0,180) 度。 */
    const val REASON_INVALID_FOV: String = "显式视场角非法：须为有限值且 ∈ (0,180) 度"
    /** 相机位于极区：切线方向收敛，东西 / 南北切线基不可建。 */
    const val REASON_POLAR_DEGENERATE: String = "相机位于极区（|纬度|≥85°），球面切线基退化，不产出屏幕几何"

    /**
     * 跑一次五方锚点几何裁决。纯函数：不读时钟、网络、全局状态；同输入结果逐位相同。
     * @param cameraLat 相机纬度（度）∈ [-90,90]；@param cameraLng 经度（度）∈ [-180,180]
     * @param screenWidth/Height 视口宽高（px）须 > 0；@param zoomTier 缩放档 ∈ [0,18]
     * @param fovDegrees 显式水平视场角（度）；非 null 时优先于缩放档换算
     * @param active 当令方位；null 全走灰态；@param applyLabelAvoidance 是否启用标签避让
     */
    fun resolve(
        cameraLat: Double,
        cameraLng: Double,
        screenWidth: Double,
        screenHeight: Double,
        zoomTier: Int = MIN_ZOOM,
        fovDegrees: Double? = null,
        active: Cardinal? = null,
        applyLabelAvoidance: Boolean = true,
    ): CardinalAnchorGeometry {
        // ① 相机坐标合法性：非有限先于越界判，避免 NaN 比较把越界分支盖掉。
        if (!cameraLat.isFinite() || !cameraLng.isFinite()) {
            return CardinalAnchorGeometry.Rejected(REASON_NONFINITE_CAMERA)
        }
        // 经度先按 [GlobeProjection.wrapLng] 归一化到 (-180,180]，跨 ±180° 经线的等价表示
        // （如 181° ↔ -179°）落到同一相机方向，不随象限跳变；再做越界闸。
        val normalizedLng = GlobeProjection.wrapLng(cameraLng)
        if (cameraLat < -90.0 || cameraLat > 90.0 || normalizedLng < -180.0 || normalizedLng > 180.0) {
            return CardinalAnchorGeometry.Rejected(REASON_CAMERA_OUT_OF_RANGE)
        }
        // ② 视口尺寸：宽高须有限为正，否则归一化分母为零。
        if (!screenWidth.isFinite() || !screenHeight.isFinite() ||
            screenWidth <= 0.0 || screenHeight <= 0.0
        ) {
            return CardinalAnchorGeometry.Rejected(REASON_INVALID_SCREEN)
        }
        // ③ 视场角：显式入参优先；非法显式角显式拒绝。缩放档越界同样拒入。
        val fovDeg = when {
            fovDegrees != null -> {
                if (!fovDegrees.isFinite() || fovDegrees <= 0.0 || fovDegrees >= MAX_SPAN_DEG) {
                    return CardinalAnchorGeometry.Rejected(REASON_INVALID_FOV)
                }
                fovDegrees
            }

            zoomTier < MIN_ZOOM || zoomTier > MAX_ZOOM -> {
                return CardinalAnchorGeometry.Rejected(REASON_ZOOM_OUT_OF_RANGE)
            }

            else -> spanDegForZoom(zoomTier)
        }
        // ④ 极区退化：|纬度| ≥ 阈值时相机方向贴地轴，切线基收敛为零向量。
        if (abs(cameraLat) >= POLAR_DEGENERATE_LAT) {
            return CardinalAnchorGeometry.Rejected(REASON_POLAR_DEGENERATE)
        }

        val forward = GlobeProjection.direction(cameraLat, normalizedLng)
        val right = GlobeVec3.UNIT_Y.cross(forward).normalize()
        if (right.lengthSquared() < BASIS_EPS2) {
            return CardinalAnchorGeometry.Rejected(REASON_POLAR_DEGENERATE)
        }
        val up = forward.cross(right).normalize()
        val aspect = screenWidth / screenHeight
        val halfTan = tan(fovDeg * GlobeProjection.DEG2RAD / 2.0)
        val gapFraction = LABEL_GAP_DP / min(screenWidth, screenHeight)
        val hitFraction = HIT_ZONE_SIDE_DP / min(screenWidth, screenHeight)

        val slots = mutableListOf<AnchorSlot>()
        val excluded = mutableListOf<ExcludedAnchor>()
        val visible = mutableListOf<AnchorSlot>()

        for (cardinal in Cardinal.values()) {
            val v = GlobeProjection.direction(cardinal.lat, cardinal.lng)
            val inBox = cardinal.lat >= BOX_LAT_MIN && cardinal.lat <= BOX_LAT_MAX &&
                cardinal.lng >= BOX_LNG_MIN && cardinal.lng <= BOX_LNG_MAX

            if (!inBox) {
                excluded += ExcludedAnchor(
                    cardinal, cardinal.lat, cardinal.lng,
                    ExclusionReason.OUT_OF_SPEC_BOX,
                    "落点越出中国区盒 [${BOX_LAT_MIN}–${BOX_LAT_MAX}N / ${BOX_LNG_MIN}–${BOX_LNG_MAX}E]",
                )
                continue
            }

            val fwd = v.dot(forward)
            if (fwd <= -DEPTH_EPS) {
                excluded += ExcludedAnchor(
                    cardinal, cardinal.lat, cardinal.lng,
                    ExclusionReason.BACK_HEMISPHERE,
                    "视线点积 ${"%.4f".format(fwd)} ≤ 深度容差 $DEPTH_EPS，落在相机背面半球",
                )
                continue
            }

            val rx = v.dot(right)
            val ry = v.dot(up)
            val denom = fwd * halfTan
            val nx = rx / denom
            val ny = ry / (denom * aspect)
            val sx = 0.5 + 0.5 * nx
            val sy = 0.5 - 0.5 * ny

            val onScreen = sx >= 0.0 && sx <= 1.0 && sy >= 0.0 && sy <= 1.0
            if (!onScreen) {
                excluded += ExcludedAnchor(
                    cardinal, cardinal.lat, cardinal.lng,
                    ExclusionReason.OFF_SCREEN,
                    "投影出归一化视口：sx=${"%.4f".format(sx)}，sy=${"%.4f".format(sy)}",
                )
                continue
            }

            val token = if (cardinal == active) ACTIVE_TOKEN else INACTIVE_TOKEN
            val alpha = if (cardinal == active) ACTIVE_ALPHA else INACTIVE_ALPHA
            val base = defaultLabelOffset(sx, sy, gapFraction)
            visible += AnchorSlot(
                cardinal = cardinal,
                lat = cardinal.lat,
                lng = cardinal.lng,
                visible = true,
                screenX = sx,
                screenY = sy,
                labelDx = base.first,
                labelDy = base.second,
                inSpecBox = true,
                colorToken = token,
                alpha = alpha,
            )
        }

        // ⑤ 标签避让：按固定方位序两两裁决，过近则把后序锚点沿屏幕连线推离；确定性无随机。
        val avoidOffsets = avoidOffsets(visible, gapFraction, applyLabelAvoidance)
        val adjustedSlots = visible.map { slot ->
            val (dx, dy) = avoidOffsets[slot.cardinal] ?: (slot.labelDx to slot.labelDy)
            slot.copy(labelDx = dx, labelDy = dy)
        }
        slots += adjustedSlots

        // ⑥ 间距：屏幕最近距（可见两两）；球面球心角最近（五方全量，不随相机变化）。
        val minScreenGap = minScreenGap(adjustedSlots)
        val minWorldAngle = minWorldAngleDeg()
        val aggregation = aggregate(adjustedSlots, hitFraction)

        return CardinalAnchorGeometry.Resolved(
            slots = slots.toList(),
            excluded = excluded.toList(),
            minScreenGap = minScreenGap,
            minWorldAngleDeg = minWorldAngle,
            aggregation = aggregation,
        )
    }

    /** 缩放档 → 水平跨度（度）。兜底：切片未给 zoom→视场角表，沿用 slippy-map 惯例 360/2^z，夹到 [下限, 上限]。 */
    private fun spanDegForZoom(zoomTier: Int): Double {
        val span = MAX_SPAN_DEG * 2.0 / pow2(zoomTier)
        return span.coerceIn(MIN_SPAN_DEG, MAX_SPAN_DEG)
    }

    /** 2 的整数次幂；z ∈ [0,18]，整数位移等价，避免引入指数函数。 */
    private fun pow2(z: Int): Double = (1 shl z).toDouble()

    /** 默认标签偏移：沿标记点到视口中心的反方向（向外）走一个间距；贴中心时竖直向上兜底。 */
    private fun defaultLabelOffset(sx: Double, sy: Double, gapFraction: Double): Pair<Double, Double> {
        val dx = sx - 0.5
        val dy = sy - 0.5
        val len = sqrt(dx * dx + dy * dy)
        if (len < 1e-12) return 0.0 to -gapFraction
        return (dx / len * gapFraction) to (dy / len * gapFraction)
    }

    /**
     * 标签避让偏移表：固定序两两比较，间距不足时把后序锚点推离先序锚点；
     * 重合时沿竖直方向推离（确定性兜底方向，不取随机角）。
     */
    private fun avoidOffsets(
        visible: List<AnchorSlot>,
        gapFraction: Double,
        enabled: Boolean,
    ): Map<Cardinal, Pair<Double, Double>> {
        val result = visible.associate { it.cardinal to (it.labelDx to it.labelDy) }.toMutableMap()
        if (!enabled || visible.size < 2) return result

        for (i in visible.indices) {
            val a = visible[i]
            for (j in i + 1 until visible.size) {
                val b = visible[j]
                val dist = screenDistance(a.screenX, a.screenY, b.screenX, b.screenY)
                if (dist >= gapFraction) continue
                val delta = gapFraction - dist
                val (nx, ny) = pushDirection(a.screenX, a.screenY, b.screenX, b.screenY)
                val cur = result[b.cardinal] ?: (0.0 to 0.0)
                result[b.cardinal] = (cur.first + nx * delta) to (cur.second + ny * delta)
            }
        }
        return result
    }

    /** 推离方向：从 a 指向 b 的单位向量；两点重合时竖直向上兜底。 */
    private fun pushDirection(ax: Double, ay: Double, bx: Double, by: Double): Pair<Double, Double> {
        val dx = bx - ax
        val dy = by - ay
        val len = sqrt(dx * dx + dy * dy)
        if (len < 1e-12) return 0.0 to -1.0
        return dx / len to dy / len
    }

    /** 可见锚点屏幕归一化最近距；不足 2 个返回 NaN 哨兵。 */
    private fun minScreenGap(visible: List<AnchorSlot>): Double {
        if (visible.size < 2) return Double.NaN
        var best = Double.POSITIVE_INFINITY
        for (i in visible.indices) {
            for (j in i + 1 until visible.size) {
                best = min(best, screenDistance(
                    visible[i].screenX, visible[i].screenY,
                    visible[j].screenX, visible[j].screenY,
                ))
            }
        }
        return best
    }

    /** 五方球面球心角最近值（度）；与相机无关，由切片-27:211 落点常量直接决定。 */
    private fun minWorldAngleDeg(): Double {
        val entries = Cardinal.values()
        var best = Double.POSITIVE_INFINITY
        for (i in entries.indices) {
            for (j in i + 1 until entries.size) {
                val va = GlobeProjection.direction(entries[i].lat, entries[i].lng)
                val vb = GlobeProjection.direction(entries[j].lat, entries[j].lng)
                best = min(best, GlobeProjection.centralAngle(va, vb) * GlobeProjection.RAD2DEG)
            }
        }
        return best
    }

    /** 过密聚合：热区分数距离内的可见锚点并成一组；组内 ≥2 即需要聚合。 */
    private fun aggregate(visible: List<AnchorSlot>, hitFraction: Double): AggregationDecision {
        if (visible.size < 2) {
            return AggregationDecision(false, emptyList(), "可见锚点不足 2 个，不触发聚合")
        }
        val parent = visible.associate { it.cardinal to it.cardinal }.toMutableMap()
        fun find(c: Cardinal): Cardinal {
            var cur = c
            while (parent[cur] != cur) {
                parent[cur] = parent[parent[cur]] ?: cur
                cur = parent[cur]!!
            }
            return cur
        }
        fun union(a: Cardinal, b: Cardinal) {
            parent[find(a)] = find(b)
        }

        for (i in visible.indices) {
            for (j in i + 1 until visible.size) {
                val dist = screenDistance(
                    visible[i].screenX, visible[i].screenY,
                    visible[j].screenX, visible[j].screenY,
                )
                if (dist < hitFraction) union(visible[i].cardinal, visible[j].cardinal)
            }
        }

        val groups = visible.groupBy { find(it.cardinal) }
            .values
            .filter { it.size >= 2 }
            .map { members -> members.map { it.cardinal } }
            .sortedBy { it.first().name }

        return if (groups.isEmpty()) {
            AggregationDecision(false, emptyList(), "可见锚点热区互不重叠，无需聚合")
        } else {
            AggregationDecision(
                required = true,
                groups = groups,
                reason = "存在 ${groups.size} 组热区重叠锚点，应聚合显示而非重叠绘制",
            )
        }
    }

    /** 两点归一化屏幕欧氏距离。 */
    private fun screenDistance(x1: Double, y1: Double, x2: Double, y2: Double): Double {
        val dx = x2 - x1
        val dy = y2 - y1
        return sqrt(dx * dx + dy * dy)
    }
}
