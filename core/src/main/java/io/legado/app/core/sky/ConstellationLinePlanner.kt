package io.legado.app.core.sky

import kotlin.math.abs
import kotlin.math.min

/**
 * 星空天象层 · 星官 / 星座连线规划与按缩放抽稀内核（纯 JVM 纯函数，零平台依赖，不联网、不读时钟、不取随机）。
 * 给定星点（赤经、赤纬、星等、星官 id）、配对表、视口、缩放标量与可选屏内坐标，输出可见线段
 * （端点落点 / 线宽档 / 透明度档）、被裁剪或抽稀线段及原因、每星官标签锚点与显隐。只出几何，不绘制。
 *
 * 规格回源（切片-26）：线宽 / alpha 星官 1.0px/0.55、星座 0.8px/0.45（:55，规格:153）；
 * 星官线 brandGold 0.55、星座线 textTertiary 0.45（:84，规格:183）；实体星分界 6.5（:66，规格:350）；
 * 标签只随缩放显隐不缩字号（:34）；缩放线性连续不设档数（:15）。逐档阈值 / 降级系数 / 标签间距为兜底，见报告。
 * 边界：非有限缩放 / 视口 → sealed 结论；空星表 → EmptyCatalog；孤儿 / 双出屏 / 双暗 / 自环进 dropped 留痕；
 * 赤经 0/360 折返、负值折回 [0,360)；极区钳位；fov 0 / 180 合法；全程不抛异常、不返 null。
 */
object ConstellationLinePlanner {

    /** 星官连线基准线宽 px（切片-26:55，规格:153）。 */
    const val LINE_WIDTH_XINGGUAN_PX: Double = 1.0

    /** 星座连线基准线宽 px（切片-26:55，规格:153）。 */
    const val LINE_WIDTH_CONSTELLATION_PX: Double = 0.8

    /** 星官连线基准透明度（切片-26:55 / :84，规格:153 / 183）。 */
    const val LINE_ALPHA_XINGGUAN: Double = 0.55

    /** 星座连线基准透明度（切片-26:55 / :84，规格:153 / 183）。 */
    const val LINE_ALPHA_CONSTELLATION: Double = 0.45

    /** 实体星与金字塔层分界（切片-26:66，规格:350）。 */
    const val MAG_BRIGHT_ENTITY: Double = 6.5

    /** 远景连线星等阈值（兜底；取切片-26:54 直径档 2.0 等界）。 */
    const val MAG_THRESHOLD_FAR: Double = 2.0

    /** 暗星参与连线时线宽 / 透明度降级系数（兜底；规格未给降级档系数）。 */
    const val DIMMED_FACTOR: Double = 0.70

    /** 标签之间最小角间距（度，兜底；规格只给标签距星点 8dp，未给标签互斥间距）。 */
    const val LABEL_MIN_SPACING_DEG: Double = 6.0

    /** 低于此缩放标量时双暗连线按杂乱抽稀丢弃；近景保线只降档（兜底分桶口径）。 */
    const val DIM_DROP_ZOOM: Double = 0.34

    /** 极区阈值：|赤纬| 超过此值按极区钳位口径判断（兜底）。 */
    const val POLAR_DEG: Double = 89.0

    /** 视场角退化为 0 时坐标重合判定容差（度）。 */
    private const val EPS: Double = 1e-9

    /** 连线体系：星官（默认主体系）/ 星座（辅助参考层）。 */
    enum class SkyScheme { XINGGUAN, CONSTELLATION }

    /** 线段可见性：整段在屏内 / 一端在屏内已按边界截断。 */
    enum class SkySegmentVisibility { FULL, CLIPPED }

    /** 被丢弃线段原因码：逐条可回查，禁静默丢弃。 */
    enum class DropReason {
        /** 配对引用星表中不存在的星 id。 */ ORPHAN_STAR,
        /** 两端星点均在视口外。 */ BOTH_OFFSCREEN,
        /** 两端皆暗于当前阈值，远景杂乱抽稀。 */ BOTH_DIM,
        /** 自环连线：两端同一星 id，无几何意义。 */ SELF_LOOP,
    }

    /** 线宽 / 透明度档位：基准档 / 暗星降级档。 */
    enum class LineStyleTier {
        /** 两端均亮于阈值。 */ PRIMARY,
        /** 任一端暗于阈值：降一档，连线不断。 */ DIMMED,
    }

    /** 标签隐藏原因。 */
    enum class LabelHideReason {
        /** 成员星全部在视口外。 */ OFFSCREEN,
        /** 最亮成员仍暗于标签阈值。 */ TOO_DIM,
        /** 与已显示标签角间距过小，避让隐藏。 */ MIN_SPACING,
    }

    /**
     * 待规划星点快照；本件绝不就地修改入参集合。
     * @param raDeg 赤经（度），[0,360)，负值 / 越界折回
     * @param decDeg 赤纬（度），[-90,90]，越界钳回留痕
     * @param magnitude 视星等，越小越亮；非有限值剔除
     * @param asterismId 星官 / 星座 id，可空（孤立亮星不进标签聚合）
     */
    data class StarNode(
        val id: String,
        val raDeg: Double,
        val decDeg: Double,
        val magnitude: Double,
        val asterismId: String? = null,
    )

    /** 连线配对：两星 id + 体系；样式档在规划期合成。 */
    data class LinePair(
        val fromStarId: String,
        val toStarId: String,
        val scheme: SkyScheme,
    )

    /** 视口快照：中心赤道坐标 + 视场角（度）；投影矩阵不在本件。 */
    data class Viewport(
        val centerRaDeg: Double,
        val centerDecDeg: Double,
        val fovDeg: Double,
    )

    /** 可选屏内坐标：调用方已投影时直用，缺省为空。 */
    data class ScreenPoint(val x: Double, val y: Double)

    /** 端点 / 标签锚点：角度差相对视口中心，赤经差折回 ±180；屏内坐标可空。@param refId 端点星 id，标签处为星官 id。 */
    data class Anchor(
        val refId: String,
        val offsetRaDeg: Double,
        val offsetDecDeg: Double,
        val screenX: Double? = null,
        val screenY: Double? = null,
    )

    /** 规划后的可见线段：端点锚点 + 体系 + 可见性 + 线宽 / 透明度档与基准值。 */
    data class PlannedSegment(
        val scheme: SkyScheme,
        val fromStarId: String,
        val toStarId: String,
        val from: Anchor,
        val to: Anchor,
        val visibility: SkySegmentVisibility,
        val widthTier: LineStyleTier,
        val alphaTier: LineStyleTier,
        val baseWidthPx: Double,
        val baseAlpha: Double,
    )

    /** 被丢弃线段留痕：两端 id + 体系 + 原因码 + 可读原因。 */
    data class DroppedSegment(
        val fromStarId: String,
        val toStarId: String,
        val scheme: SkyScheme,
        val reason: DropReason,
        val reasonText: String,
    )

    /** 星官标签：成员几何锚点 + 显隐 + 隐藏原因 + 成员数。 */
    data class AsterismLabel(
        val asterismId: String,
        val anchorRaDeg: Double,
        val anchorDecDeg: Double,
        val screenX: Double?,
        val screenY: Double?,
        val visible: Boolean,
        val hideReason: LabelHideReason?,
        val memberCount: Int,
    )

    /** 规划结论封闭状态：正常 / 星表空 / 视口非法 / 缩放非法。四态互斥，禁 `null`、禁静默降级。 */
    sealed interface LinePlannerVerdict {

        /**
         * 正常规划结论。
         * @param segments 可见线段，按配对输入顺序稳定输出
         * @param dropped 出屏 / 抽稀 / 非法引用线段及原因
         * @param labels 每个有成员星的星官一条，按成员首次出现顺序输出
         * @param notes 钳位 / 极区 / 剔除等兜底备注
         * @param zoomCoerced true 缩放越界已钳回 [0,1]
         * @param fovCoerced true 视场角越界已钳回 [0,180]
         */
        data class Planned(
            val segments: List<PlannedSegment>,
            val dropped: List<DroppedSegment>,
            val labels: List<AsterismLabel>,
            val notes: List<String>,
            val zoomCoerced: Boolean,
            val fovCoerced: Boolean,
        ) : LinePlannerVerdict

        /** 星表为空：不产生线段与标签。 */
        data class EmptyCatalog(val reason: String) : LinePlannerVerdict

        /** 视口非法：中心坐标或视场角非有限值。 */
        data class InvalidViewport(val reason: String) : LinePlannerVerdict

        /** 缩放非法：缩放标量非有限值。 */
        data class InvalidZoom(val zoom01: Double, val reason: String) : LinePlannerVerdict
    }

    /**
     * 规划一次连线集合：纯函数、确定性；同输入两次逐序一致，不就地改入参。
     * 校验顺序：缩放 → 视口 → 星表空 → 坐标归一 → 窗口判断 → 配对分流 → 标签聚合。
     * @param zoom01 缩放标量，0 = 最远全景，1 = 最近局部
     * @param screenPoints 可选屏内坐标；有则锚点直用，无则只出角度差
     */
    fun plan(
        stars: List<StarNode>,
        pairs: List<LinePair>,
        viewport: Viewport,
        zoom01: Double,
        screenPoints: Map<String, ScreenPoint> = emptyMap(),
    ): LinePlannerVerdict {
        // ① 缩放非法：非有限值无法比较远近。
        if (!zoom01.isFinite()) {
            return LinePlannerVerdict.InvalidZoom(zoom01, "缩放标量必须为有限值")
        }
        // ② 视口非法：窗口几何不成立。
        if (!viewport.centerRaDeg.isFinite() ||
            !viewport.centerDecDeg.isFinite() ||
            !viewport.fovDeg.isFinite()
        ) {
            return LinePlannerVerdict.InvalidViewport("视口中心坐标 / 视场角必须为有限值")
        }

        val zoomCoerced = zoom01 !in 0.0..1.0
        val zoom = zoom01.coerceIn(0.0, 1.0)
        val fovCoerced = viewport.fovDeg !in 0.0..180.0
        val fov = viewport.fovDeg.coerceIn(0.0, 180.0)

        // ③ 星表为空：不凭空造线。
        if (stars.isEmpty()) return LinePlannerVerdict.EmptyCatalog("星表为空，无可规划连线")

        val notes = mutableListOf<String>()
        // ④ 坐标归一：非法留痕剔除；赤经折回；赤纬钳位；同 id 首见为准。
        val catalog = LinkedHashMap<String, StarNode>()
        for (raw in stars) {
            val node = normalize(raw, notes) ?: continue
            if (!catalog.containsKey(node.id)) catalog[node.id] = node
        }
        if (catalog.isEmpty()) return LinePlannerVerdict.EmptyCatalog("星表坐标全部非法，无可规划星点")

        val halfRa = fov / 2.0
        val halfDec = fov / 2.0
        // 连续插值：远景阈值 [MAG_THRESHOLD_FAR]，近景阈值 [MAG_BRIGHT_ENTITY]（:15 连续口径）。
        val magCeiling = MAG_THRESHOLD_FAR + (MAG_BRIGHT_ENTITY - MAG_THRESHOLD_FAR) * zoom

        val anchors = catalog.mapValues { (_, star) -> anchorOf(star, viewport, screenPoints) }
        val wholeSky = fov >= 180.0 - EPS
        val inside = anchors.mapValues { (_, anchor) ->
            wholeSky || insideWindow(anchor.offsetRaDeg, anchor.offsetDecDeg, halfRa, halfDec)
        }

        val segments = mutableListOf<PlannedSegment>()
        val dropped = mutableListOf<DroppedSegment>()

        // ⑤ 配对分流：孤儿 → 自环 → 双出屏 → 双暗抽稀 → 可见 / 截断。顺序随输入。
        for (pair in pairs) {
            val a = catalog[pair.fromStarId]
            val b = catalog[pair.toStarId]
            if (a == null || b == null) {
                dropped += orphan(pair, "配对引用了星表中不存在的星 id")
                continue
            }
            if (pair.fromStarId == pair.toStarId) {
                dropped += DroppedSegment(a.id, b.id, pair.scheme, DropReason.SELF_LOOP, "两端为同一星 id，自环连线无几何意义")
                continue
            }

            val ai = inside.getValue(a.id)
            val bi = inside.getValue(b.id)
            if (!ai && !bi) {
                dropped += DroppedSegment(a.id, b.id, pair.scheme, DropReason.BOTH_OFFSCREEN, "两端星点均在视口外")
                continue
            }

            val aDim = a.magnitude > magCeiling
            val bDim = b.magnitude > magCeiling
            if (aDim && bDim && zoom < DIM_DROP_ZOOM) {
                dropped += DroppedSegment(a.id, b.id, pair.scheme, DropReason.BOTH_DIM, "两端皆暗于远景阈值，按杂乱抽稀丢弃")
                continue
            }

            val va = anchors.getValue(a.id)
            val vb = anchors.getValue(b.id)
            val visibility = if (ai && bi) SkySegmentVisibility.FULL else SkySegmentVisibility.CLIPPED
            val dimmed = aDim || bDim
            val tier = if (dimmed) LineStyleTier.DIMMED else LineStyleTier.PRIMARY
            val (baseWidthPx, baseAlpha) = styleOf(pair.scheme, dimmed)

            val fromAnchor: Anchor
            val toAnchor: Anchor
            when {
                ai && bi -> { fromAnchor = va; toAnchor = vb }
                ai -> { fromAnchor = va; toAnchor = clipAnchor(va, vb, halfRa, halfDec) }
                else -> { fromAnchor = clipAnchor(vb, va, halfRa, halfDec); toAnchor = vb }
            }

            segments += PlannedSegment(
                scheme = pair.scheme,
                fromStarId = a.id,
                toStarId = b.id,
                from = fromAnchor,
                to = toAnchor,
                visibility = visibility,
                widthTier = tier,
                alphaTier = tier,
                baseWidthPx = baseWidthPx,
                baseAlpha = baseAlpha,
            )
        }

        // ⑥ 标签聚合：在屏 → 亮度 → 间距避让，顺序判定。
        val labels = planLabels(catalog, inside, magCeiling, screenPoints)

        return LinePlannerVerdict.Planned(
            segments = segments.toList(),
            dropped = dropped.toList(),
            labels = labels,
            notes = notes.toList(),
            zoomCoerced = zoomCoerced,
            fovCoerced = fovCoerced,
        )
    }

    /** 坐标归一助手：非有限值剔除；赤经折回；赤纬钳位；极区与越界逐条留痕。 */
    private fun normalize(raw: StarNode, notes: MutableList<String>): StarNode? {
        if (!raw.raDeg.isFinite() || !raw.decDeg.isFinite() || !raw.magnitude.isFinite()) {
            notes += "星 ${raw.id} 坐标 / 星等非有限值，留痕剔除"
            return null
        }
        var dec = raw.decDeg
        if (dec < -90.0 || dec > 90.0) {
            notes += "星 ${raw.id} 赤纬 $dec 越界，钳回 [-90,90]"
            dec = dec.coerceIn(-90.0, 90.0)
        }
        if (abs(dec) > POLAR_DEG) notes += "星 ${raw.id} 处极区，按钳位赤纬参与窗口判断"
        return raw.copy(raDeg = wrapRa(raw.raDeg), decDeg = dec)
    }

    /** 锚点助手：角度差相对视口中心；有屏内坐标直用，无则留空。 */
    private fun anchorOf(star: StarNode, viewport: Viewport, screen: Map<String, ScreenPoint>): Anchor {
        val sp = screen[star.id]
        return Anchor(
            refId = star.id,
            offsetRaDeg = wrapDeltaRa(star.raDeg - viewport.centerRaDeg),
            offsetDecDeg = star.decDeg - viewport.centerDecDeg,
            screenX = sp?.x,
            screenY = sp?.y,
        )
    }

    /** 窗口内判断：矩形赤道窗口；fov=0 退化为中心点重合；180 度全天入窗。 */
    private fun insideWindow(offsetRa: Double, offsetDec: Double, halfRa: Double, halfDec: Double): Boolean {
        if (halfDec <= EPS) return abs(offsetDec) <= EPS && abs(offsetRa) <= EPS
        return abs(offsetDec) <= halfDec && abs(offsetRa) <= halfRa.coerceAtMost(180.0)
    }

    /** 体系样式：基准值按切片-26:55；暗星降级档乘 [DIMMED_FACTOR]，连线不断。 */
    private fun styleOf(scheme: SkyScheme, dimmed: Boolean): Pair<Double, Double> {
        val baseWidth = if (scheme == SkyScheme.XINGGUAN) LINE_WIDTH_XINGGUAN_PX else LINE_WIDTH_CONSTELLATION_PX
        val baseAlpha = if (scheme == SkyScheme.XINGGUAN) LINE_ALPHA_XINGGUAN else LINE_ALPHA_CONSTELLATION
        val factor = if (dimmed) DIMMED_FACTOR else 1.0
        return baseWidth * factor to baseAlpha * factor
    }

    /** 截断点：屏内端 A 到屏外端 B 与窗口矩形求交；屏内坐标随 t 线性内插。 */
    private fun clipAnchor(inA: Anchor, outB: Anchor, halfRa: Double, halfDec: Double): Anchor {
        if (halfRa <= EPS || halfDec <= EPS) return inA
        var t = 1.0
        val dx = outB.offsetRaDeg - inA.offsetRaDeg
        val dy = outB.offsetDecDeg - inA.offsetDecDeg
        if (dx > EPS) t = min(t, (halfRa - inA.offsetRaDeg) / dx)
        else if (dx < -EPS) t = min(t, (-halfRa - inA.offsetRaDeg) / dx)
        if (dy > EPS) t = min(t, (halfDec - inA.offsetDecDeg) / dy)
        else if (dy < -EPS) t = min(t, (-halfDec - inA.offsetDecDeg) / dy)
        t = t.coerceIn(0.0, 1.0)
        val sx = if (inA.screenX != null && outB.screenX != null) {
            inA.screenX!! + t * (outB.screenX!! - inA.screenX!!)
        } else null
        val sy = if (inA.screenY != null && outB.screenY != null) {
            inA.screenY!! + t * (outB.screenY!! - inA.screenY!!)
        } else null
        return Anchor(inA.refId, inA.offsetRaDeg + t * dx, inA.offsetDecDeg + t * dy, sx, sy)
    }

    /** 标签聚合：LinkedHashMap 保首次出现序；锚点取成员几何均值；显隐按在屏 / 亮度 / 间距判定。 */
    private fun planLabels(
        catalog: LinkedHashMap<String, StarNode>,
        inside: Map<String, Boolean>,
        magCeiling: Double,
        screen: Map<String, ScreenPoint>,
    ): List<AsterismLabel> {
        val groups = LinkedHashMap<String, MutableList<StarNode>>()
        for (star in catalog.values) {
            val key = star.asterismId ?: continue
            groups.getOrPut(key) { mutableListOf() } += star
        }

        val shown = mutableListOf<Anchor>()
        val labels = mutableListOf<AsterismLabel>()
        for ((asterismId, members) in groups) {
            val anchor = labelAnchor(asterismId, members, screen)
            val anyInside = members.any { inside[it.id] == true }
            val brightest = members.minOf { it.magnitude }
            val hideReason = when {
                !anyInside -> LabelHideReason.OFFSCREEN
                brightest > magCeiling -> LabelHideReason.TOO_DIM
                tooCloseToShown(anchor, shown) -> LabelHideReason.MIN_SPACING
                else -> null
            }
            if (hideReason == null) shown += anchor
            labels += AsterismLabel(
                asterismId = asterismId,
                anchorRaDeg = anchor.offsetRaDeg,
                anchorDecDeg = anchor.offsetDecDeg,
                screenX = anchor.screenX,
                screenY = anchor.screenY,
                visible = hideReason == null,
                hideReason = hideReason,
                memberCount = members.size,
            )
        }
        return labels.toList()
    }

    /** 标签锚点：成员角度 / 屏内坐标算术均值；赤经均值为兜底口径（同星官成员天区相邻）。 */
    private fun labelAnchor(asterismId: String, members: List<StarNode>, screen: Map<String, ScreenPoint>): Anchor {
        val screenPts = members.mapNotNull { screen[it.id] }
        return Anchor(
            refId = asterismId,
            offsetRaDeg = members.map { it.raDeg }.average(),
            offsetDecDeg = members.map { it.decDeg }.average(),
            screenX = screenPts.takeIf { it.isNotEmpty() }?.map { it.x }?.average(),
            screenY = screenPts.takeIf { it.isNotEmpty() }?.map { it.y }?.average(),
        )
    }

    /** 间距避让：与已显示标签角距离小于 [LABEL_MIN_SPACING_DEG] 即过近。 */
    private fun tooCloseToShown(anchor: Anchor, shown: List<Anchor>): Boolean {
        val min2 = LABEL_MIN_SPACING_DEG * LABEL_MIN_SPACING_DEG
        return shown.any { other ->
            val dra = anchor.offsetRaDeg - other.offsetRaDeg
            val ddec = anchor.offsetDecDeg - other.offsetDecDeg
            dra * dra + ddec * ddec < min2
        }
    }

    /** 孤儿引用留痕助手。 */
    private fun orphan(pair: LinePair, text: String) = DroppedSegment(
        fromStarId = pair.fromStarId,
        toStarId = pair.toStarId,
        scheme = pair.scheme,
        reason = DropReason.ORPHAN_STAR,
        reasonText = text,
    )

    /** 赤经折回 [0,360)：确定性取模，不读随机、不读时钟。 */
    private fun wrapRa(ra: Double): Double = ((ra % 360.0) + 360.0) % 360.0

    /** 赤经差折回 [-180,180]：处理 0/360 折返跨越。 */
    private fun wrapDeltaRa(delta: Double): Double {
        var d = ((delta % 360.0) + 360.0) % 360.0
        if (d > 180.0) d -= 360.0
        return d
    }
}
