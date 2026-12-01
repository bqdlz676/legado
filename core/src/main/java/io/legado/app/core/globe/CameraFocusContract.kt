package io.legado.app.core.globe

import kotlin.math.abs
import kotlin.math.max

/**
 * 沙盘镜头推近与聚焦口径内核（纯 JVM 纯函数，零平台依赖，不联网、不持画布、不碰像素）。
 *
 * 归属理由：给定当前视口（中心经纬 + 水平跨度）与目标点（某城 / 据点经纬 + 目标跨度），
 * 本件只产出三类纯决策——推近轨迹分段（起速缓、中段快、落定缓的贝塞尔控制点）、
 * 层级跨越时的 LOD 切换临界点、目标锚定偏移与偏航抑制标记；落点低于可读下限走钳制，
 * 目标过远走「先跳后推」，输入非法走显式拒入。弹簧积分、帧时钟、屏幕插值、渲染取样、
 * 瓦片取数归上层另单，本件不持场景状态、不读渲染上下文。
 *
 * 与同包两件的分工（边界互不越界）：
 *  - [TileLodContract]（W70 底图分级）：管「要哪几张瓦片、各算哪一级 LOD」，瓦片编号与
 *    缺瓦顶替归它；本件只按跨度给镜头侧层级提示与跨越临界点，不产瓦片坐标、不碰缺瓦降级，
 *    瓦片加载调度交回 W70 消费本件的层级序列。
 *  - [PaintedMapProjection]（W97 投影校正）：管「示意图图上点 → 真实经纬」的仿射拟合；
 *    本件输入已是合法经纬，不描点、不拟合变换，校正后的经纬才进入推近决策。
 *  - 一句话：W70 管底图取数、W97 管示意图校正到经纬，本件只管「镜头从哪推到哪、分几段、
 *    何时换档、目标怎么锚住不跑出屏」；实际插值与渲染另单接线。
 *
 * 坐标约定（对齐 [GlobeProjection] / [TileCoordinateContract]）：lat ∈ [-90,90]，
 * lng ∈ (-180,180]，越界显式拒绝不静默夹取；spanDeg 为视口水平跨度（度，球面畸变校正
 * 归投影层）；推近全程锁偏航，不做方位旋转，防高速穿越画面翻滚致晕。
 *
 * 边界口径（边界进类型，禁 `null` / 默认值兜底 / 静默降级）：跨度 ≤0、时长 ≤0、下限 /
 * 边距越界、W70 提示越界、经纬越界或非有限 → [FocusPlanResult.InsufficientData]；落点低于
 * 下限 → [FocusPlanResult.Clamped]；角距 / 纵深超远 → [FocusPlanResult.Jumped]；其余 →
 * [FocusPlanResult.Focused]。全程不抛异常穿透、不返 `null`。无随机数、无外部时钟，
 * 同输入两次规划出逐位相同的轨迹、临界点与锚定偏移。
 */
object CameraFocusContract {

    /** 安全边距默认值（占半跨度比例）：目标落在内缩一圈的安全区内才算不跑出屏；0.15 留两侧余量。 */
    const val DEFAULT_SAFE_MARGIN_RATIO: Double = 0.15

    /** 先跳后推的角距阈值（度）：中心到目标球面角距超过此值，高速穿越易晕，先跳一段粗取景。 */
    const val JUMP_ANGLE_DEG: Double = 120.0

    /** 先跳后推的跨度比阈值：当前跨度 / 目标跨度超过此倍数，纵深穿越过深，先跳到中间取景。 */
    const val JUMP_SPAN_RATIO: Double = 8.0

    /** 跳跃段粗取景跨度（度）：跳到目标点上空但保留整区域可见，再由推近段收窄到落点。 */
    const val JUMP_COARSE_SPAN_DEG: Double = 60.0

    /** 跳跃段在总时长内占比：跳是瞬时重定位，只占前段一小段；其余时间留给推近缓动。 */
    const val JUMP_SPLIT_PROGRESS: Double = 0.35

    /** LOD 远档跨度阈值（度）：视口跨度大于此值归 [GlobeLodLevel.LOD0]（整球 / 大洲可见）。 */
    const val LOD_FAR_SPAN_DEG: Double = 90.0

    /** LOD 近档跨度阈值（度）：视口跨度小于此值归 [GlobeLodLevel.LOD2]（城邑可见），之间为 LOD1。 */
    const val LOD_NEAR_SPAN_DEG: Double = 10.0

    /** 最小跨度下限的硬下界（度）：再近文字与地标不可读，钳制分支的 floor 不得低于此值。 */
    const val MIN_SPAN_FLOOR_DEG: Double = 0.05

    /** 最小跨度下限的硬上界（度）：不可能要求比整球还宽的可读视口，越界显式拒绝。 */
    const val MAX_MIN_SPAN_DEG: Double = 180.0

    /** 轨迹确定性采样步数：临界点与节点序列按固定步数展开，步数集中在此不散落魔法数。 */
    const val SAMPLE_STEPS: Int = 32

    /** 缓动贝塞尔控制点 x1：起段缓入的水平分量（标准 ease-in-out 造型）。 */
    const val EASE_HANDLE_X1: Double = 0.42

    /** 缓动贝塞尔控制点 y1：起段缓入的垂直分量，起步速度压低。 */
    const val EASE_HANDLE_Y1: Double = 0.0

    /** 缓动贝塞尔控制点 x2：落段缓出的水平分量。 */
    const val EASE_HANDLE_X2: Double = 0.58

    /** 缓动贝塞尔控制点 y2：落段缓出的垂直分量，收尾速度压低。 */
    const val EASE_HANDLE_Y2: Double = 1.0

    /**
     * 主入口：当前视口 + 目标点 + 请求参数 → 推近规划四态之一。
     *
     * @param viewport 当前视口快照；中心经纬与跨度合法性逐分支校验
     * @param target 目标点快照；经纬与落点跨度逐分支校验
     * @param request 时长 / 最小跨度下限 / 安全边距 / 可选 W70 缩放提示
     */
    fun plan(
        viewport: FocusViewport,
        target: FocusTarget,
        request: FocusRequest,
    ): FocusPlanResult {
        // ① 有限性闸：NaN / 无穷在后续比较里恒假，会把越界分支盖掉，先于一切区间判定。
        if (!isFiniteAll(viewport.centerLat, viewport.centerLng, viewport.spanDeg) ||
            !isFiniteAll(target.lat, target.lng, target.spanDeg) ||
            !isFiniteAll(request.minSpanDeg, request.safeMarginRatio)
        ) {
            return FocusPlanResult.InsufficientData(FocusInsufficientReason.NONFINITE_NUMERIC)
        }

        // ② 中心经纬闸：非有限已在上一步，此处判区间；不在内核里静默回绕 / 夹取后假装合法。
        if (!validLat(viewport.centerLat) || !validLng(viewport.centerLng)) {
            return FocusPlanResult.InsufficientData(FocusInsufficientReason.CENTER_COORD_OUT_OF_RANGE)
        }

        // ③ 目标经纬闸：同上，越界直接拒入。
        if (!validLat(target.lat) || !validLng(target.lng)) {
            return FocusPlanResult.InsufficientData(FocusInsufficientReason.TARGET_COORD_OUT_OF_RANGE)
        }

        // ④ 当前跨度闸：≤0 没有「视口覆盖范围」定义，除零与半跨度换算均无意义。
        if (viewport.spanDeg <= 0.0) {
            return FocusPlanResult.InsufficientData(FocusInsufficientReason.SPAN_NON_POSITIVE)
        }

        // ⑤ 目标跨度闸：≤0 同样无定义；与当前跨度分开成两条原因，便于上层区分「还没取景」与「取景退化」。
        if (target.spanDeg <= 0.0) {
            return FocusPlanResult.InsufficientData(FocusInsufficientReason.TARGET_SPAN_OUT_OF_RANGE)
        }

        // ⑥ 时长闸：≤0 的推近没有分段 / 临界点定义，显式拒绝而不是压成瞬时跳变。
        if (request.durationMs <= 0L) {
            return FocusPlanResult.InsufficientData(FocusInsufficientReason.DURATION_NON_POSITIVE)
        }

        // ⑦ 最小跨度下限闸：非正 / 低于硬下界 / 宽过整球，钳制 floor 本身非法，不静默取默认。
        if (request.minSpanDeg < MIN_SPAN_FLOOR_DEG || request.minSpanDeg > MAX_MIN_SPAN_DEG) {
            return FocusPlanResult.InsufficientData(FocusInsufficientReason.MIN_SPAN_OUT_OF_RANGE)
        }

        // ⑧ 安全边距闸：必须落在 [0, 0.5)；≥0.5 内缩区与外扩区交叠，「不出屏」判据无意义。
        if (request.safeMarginRatio < 0.0 || request.safeMarginRatio >= 0.5) {
            return FocusPlanResult.InsufficientData(FocusInsufficientReason.SAFE_MARGIN_OUT_OF_RANGE)
        }

        // ⑨ W70 缩放提示闸：提供了就必须落在 [GlobeTileContract.MIN_ZOOM, MAX_ZOOM]；
        //    提示只做边界核对，真正瓦片分级归 W70，本件不据此产瓦片。
        request.zoomHint?.let { hint ->
            if (hint < GlobeTileContract.MIN_ZOOM || hint > GlobeTileContract.MAX_ZOOM) {
                return FocusPlanResult.InsufficientData(FocusInsufficientReason.LOD_OUT_OF_RANGE)
            }
        }

        // ⑩ 落点跨度钳制：低于可读下限则轨迹落点收到下限；目标原值不丢弃，由原因分支留痕。
        val clamped = target.spanDeg < request.minSpanDeg
        val endSpan = max(target.spanDeg, request.minSpanDeg)
        val lodEnd = lodForSpan(endSpan)

        // ⑪ 先跳后推判定：球面角距过远或纵深比过深，直接长距离缓动穿越易晕，分跳跃段 + 推近段。
        val angleDeg = centralAngleDeg(
            viewport.centerLat, viewport.centerLng,
            target.lat, target.lng,
        )
        val spanRatio = viewport.spanDeg / endSpan
        val far = angleDeg > JUMP_ANGLE_DEG || spanRatio > JUMP_SPAN_RATIO

        val path = buildPath(
            viewport = viewport,
            targetLat = target.lat,
            targetLng = target.lng,
            endSpan = endSpan,
            marginRatio = request.safeMarginRatio,
            jump = far,
        )

        return when {
            clamped -> FocusPlanResult.Clamped(
                path = path,
                minSpanDeg = request.minSpanDeg,
                reason = ClampReason.TARGET_BELOW_MIN_SPAN,
            )
            far -> FocusPlanResult.Jumped(path = path, reason = JumpReason.FAR_TARGET_JUMP_FIRST)
            else -> FocusPlanResult.Focused(path = path, targetLod = lodEnd)
        }
    }

    /**
     * 跨度 → 镜头侧层级提示（与 [GlobeLodPolicy] 远 / 中 / 近三档同序；本件只给档位提示，
     * 不做迟滞换档，迟滞归 LOD 策略件）。跨度越大档位越远。
     */
    fun lodForSpan(spanDeg: Double): GlobeLodLevel = when {
        spanDeg > LOD_FAR_SPAN_DEG -> GlobeLodLevel.LOD0
        spanDeg >= LOD_NEAR_SPAN_DEG -> GlobeLodLevel.LOD1
        else -> GlobeLodLevel.LOD2
    }

    /**
     * 缓动进度（ease-in-out cubic）：起步与收尾压低速度、中段最快；t ∈ [0,1]，
     * 越界按端点钳住，保证节点序列不跑出 [0,1]。贝塞尔控制点见 [EASE_HANDLE_*] 常量。
     */
    fun ease(progress: Double): Double {
        val t = progress.coerceIn(0.0, 1.0)
        return if (t < 0.5) 4.0 * t * t * t else 1.0 - (-2.0 * t + 2.0).let { it * it * it } / 2.0
    }

    /** 两经纬点球面角距（度）；复用 [GlobeProjection] 方向向量与夹角内核，本件不另立球面公式。 */
    private fun centralAngleDeg(latA: Double, lngA: Double, latB: Double, lngB: Double): Double {
        val a = GlobeProjection.direction(latA, lngA)
        val b = GlobeProjection.direction(latB, lngB)
        return GlobeProjection.centralAngle(a, b) * GlobeProjection.RAD2DEG
    }

    /** 轨迹装配：锚定偏移、分段、节点采样与 LOD 临界点一次性算出；纯函数不就地改输入。 */
    private fun buildPath(
        viewport: FocusViewport,
        targetLat: Double,
        targetLng: Double,
        endSpan: Double,
        marginRatio: Double,
        jump: Boolean,
    ): FocusPath {
        val lngDelta = wrapShort(targetLng - viewport.centerLng)
        val halfSpan = viewport.spanDeg / 2.0
        val safeHalf = halfSpan * (1.0 - marginRatio)
        val anchor = AnchorOffset(
            latDelta = targetLat - viewport.centerLat,
            lngDelta = lngDelta,
            keptOnScreen = abs(targetLat - viewport.centerLat) <= safeHalf &&
                abs(lngDelta) <= safeHalf,
        )

        val coarseSpan = if (jump) {
            // 跳跃段粗取景跨度不小于当前跨度，避免跳一下反而更近；也不大于整球。
            max(JUMP_COARSE_SPAN_DEG, viewport.spanDeg.coerceAtMost(MAX_MIN_SPAN_DEG))
        } else {
            endSpan
        }

        val stages = if (jump) {
            listOf(
                FocusStage(FocusStageKind.JUMP, 0.0, JUMP_SPLIT_PROGRESS),
                FocusStage(FocusStageKind.PUSH, JUMP_SPLIT_PROGRESS, 1.0),
            )
        } else {
            listOf(FocusStage(FocusStageKind.PUSH, 0.0, 1.0))
        }

        val nodes = sampleNodes(
            viewport = viewport,
            targetLat = targetLat,
            targetLng = targetLng,
            lngDelta = lngDelta,
            coarseSpan = coarseSpan,
            endSpan = endSpan,
            jump = jump,
        )
        val crossings = collectCrossings(nodes)

        return FocusPath(
            start = viewport,
            endLat = targetLat,
            endLng = targetLng,
            endSpanDeg = endSpan,
            handles = BezierHandles(EASE_HANDLE_X1, EASE_HANDLE_Y1, EASE_HANDLE_X2, EASE_HANDLE_Y2),
            anchor = anchor,
            yawLocked = true,
            stages = stages,
            crossings = crossings,
            nodes = nodes,
        )
    }

    /** 固定步数采样轨迹节点；跳跃段先到目标点上空粗取景，推近段再收窄到落点。 */
    private fun sampleNodes(
        viewport: FocusViewport,
        targetLat: Double,
        targetLng: Double,
        lngDelta: Double,
        coarseSpan: Double,
        endSpan: Double,
        jump: Boolean,
    ): List<FocusNode> {
        val out = ArrayList<FocusNode>(SAMPLE_STEPS + 1)
        for (step in 0..SAMPLE_STEPS) {
            val t = step.toDouble() / SAMPLE_STEPS
            val (lat, lng, span) = if (!jump) {
                val e = ease(t)
                Triple(
                    viewport.centerLat + e * (targetLat - viewport.centerLat),
                    viewport.centerLng + e * lngDelta,
                    viewport.spanDeg + e * (endSpan - viewport.spanDeg),
                )
            } else if (t < JUMP_SPLIT_PROGRESS) {
                val e = ease(t / JUMP_SPLIT_PROGRESS)
                Triple(
                    viewport.centerLat + e * (targetLat - viewport.centerLat),
                    viewport.centerLng + e * lngDelta,
                    viewport.spanDeg + e * (coarseSpan - viewport.spanDeg),
                )
            } else {
                val e = ease((t - JUMP_SPLIT_PROGRESS) / (1.0 - JUMP_SPLIT_PROGRESS))
                Triple(targetLat, targetLng, coarseSpan + e * (endSpan - coarseSpan))
            }
            out += FocusNode(
                progress = t,
                centerLat = lat,
                centerLng = lng,
                spanDeg = span,
                lod = lodForSpan(span),
            )
        }
        return out
    }

    /** 沿节点序列收集档位跨越临界点：相邻节点档位不同即记一条，进度取后一节点；顺序固定。 */
    private fun collectCrossings(nodes: List<FocusNode>): List<LodCrossing> {
        val crossings = ArrayList<LodCrossing>()
        for (i in 1 until nodes.size) {
            val prev = nodes[i - 1]
            val curr = nodes[i]
            if (prev.lod != curr.lod) {
                crossings += LodCrossing(
                    atProgress = curr.progress,
                    fromLod = prev.lod,
                    toLod = curr.lod,
                )
            }
        }
        return crossings
    }

    /** 经度差归一到 (-180, 180] 短弧方向，避免跨 180° 经线时轨迹绕远圈。 */
    private fun wrapShort(delta: Double): Double {
        var d = delta % 360.0
        if (d > 180.0) d -= 360.0
        if (d <= -180.0) d += 360.0
        return d
    }

    private fun validLat(lat: Double): Boolean = lat >= -90.0 && lat <= 90.0

    private fun validLng(lng: Double): Boolean = lng > -180.0 && lng <= 180.0

    private fun isFiniteAll(vararg values: Double): Boolean = values.all { it.isFinite() }
}

/** 轨迹起点视口快照（不可变；调用方按相机当前帧装入，内核不改任何状态）。 */
data class FocusViewport(
    val centerLat: Double,
    val centerLng: Double,
    /** 视口水平跨度（度）；≤0 走 [FocusInsufficientReason.SPAN_NON_POSITIVE] 分支。 */
    val spanDeg: Double,
)

/** 推近目标点快照（不可变）。 */
data class FocusTarget(
    val lat: Double,
    val lng: Double,
    /** 目标落点跨度（度）；≤0 走 [FocusInsufficientReason.TARGET_SPAN_OUT_OF_RANGE] 分支。 */
    val spanDeg: Double,
)

/** 推近请求参数快照（不可变；时长 / 下限 / 边距 / 可选 W70 缩放提示）。 */
data class FocusRequest(
    /** 推近总时长（毫秒）；≤0 走 [FocusInsufficientReason.DURATION_NON_POSITIVE] 分支。 */
    val durationMs: Long,
    /** 落定后最小可读跨度下限（度）；越界走 [FocusInsufficientReason.MIN_SPAN_OUT_OF_RANGE]。 */
    val minSpanDeg: Double,
    /** 目标安全边距（占半跨度比例），默认 [CameraFocusContract.DEFAULT_SAFE_MARGIN_RATIO]。 */
    val safeMarginRatio: Double = CameraFocusContract.DEFAULT_SAFE_MARGIN_RATIO,
    /** 可选 W70 缩放级别提示；提供后越出瓦片分级硬边界走 [FocusInsufficientReason.LOD_OUT_OF_RANGE]。 */
    val zoomHint: Int? = null,
)

/** 缓动贝塞尔控制点（x1,y1,x2,y2 ∈ [0,1]）；控制点只描述造型，实际缓动取值走 [CameraFocusContract.ease]。 */
data class BezierHandles(
    val x1: Double,
    val y1: Double,
    val x2: Double,
    val y2: Double,
)

/** 目标锚定偏移快照：相对当前视口中心的经纬差 + 是否落在安全区内；落点帧偏移归零，起帧偏移供上层判断要不要先平移纳回目标。 */
data class AnchorOffset(
    val latDelta: Double,
    val lngDelta: Double,
    /** true = 目标在当前视口安全区内，不会跑出屏幕；false = 起帧目标已在屏外，轨迹先纳回。 */
    val keptOnScreen: Boolean,
)

/** 单次 LOD 跨越临界点：进度 [atProgress] 处档位由 [fromLod] 切到 [toLod]。 */
data class LodCrossing(
    val atProgress: Double,
    val fromLod: GlobeLodLevel,
    val toLod: GlobeLodLevel,
)

/** 轨迹采样节点：进度 [progress] ∈ [0,1]，含该帧中心经纬、跨度与镜头侧层级提示。 */
data class FocusNode(
    val progress: Double,
    val centerLat: Double,
    val centerLng: Double,
    val spanDeg: Double,
    val lod: GlobeLodLevel,
)

/** 轨迹分段类型：JUMP 为重定位跳跃段，PUSH 为缓动推近段。 */
enum class FocusStageKind { JUMP, PUSH }

/** 单段轨迹：[fromProgress] → [toProgress]，闭区间进度。 */
data class FocusStage(
    val kind: FocusStageKind,
    val fromProgress: Double,
    val toProgress: Double,
)

/**
 * 推近轨迹快照（不可变；实例只由 [CameraFocusContract.plan] 成功 / 钳制 / 跳跃分支产出）。
 * [endSpanDeg] 已钳到可读下限；[yawLocked] 全程偏航锁定不旋转；[stages] 普通推近一段、
 * 先跳后推两段；[crossings] 为 LOD 跨越临界点序列；[nodes] 为固定步数采样节点序列。
 */
data class FocusPath(
    val start: FocusViewport,
    val endLat: Double,
    val endLng: Double,
    val endSpanDeg: Double,
    val handles: BezierHandles,
    val anchor: AnchorOffset,
    val yawLocked: Boolean,
    val stages: List<FocusStage>,
    val crossings: List<LodCrossing>,
    val nodes: List<FocusNode>,
)

/** 拒入原因枚举：输入 / 配置不足，未产出有效轨迹；reason 说明拒入分支。 */
enum class FocusInsufficientReason {
    /** 任一坐标 / 跨度 / 边距为 NaN 或无穷：后续比较无定义。 */
    NONFINITE_NUMERIC,
    /** 当前视口中心纬度 ∉ [-90,90] 或经度 ∉ (-180,180]。 */
    CENTER_COORD_OUT_OF_RANGE,
    /** 目标纬度 ∉ [-90,90] 或经度 ∉ (-180,180]。 */
    TARGET_COORD_OUT_OF_RANGE,
    /** 当前视口跨度 ≤0：视口覆盖范围无定义。 */
    SPAN_NON_POSITIVE,
    /** 目标落点跨度 ≤0：落点取景范围无定义。 */
    TARGET_SPAN_OUT_OF_RANGE,
    /** 推近时长 ≤0：分段与临界点无定义。 */
    DURATION_NON_POSITIVE,
    /** 最小跨度下限低于硬下界或宽过整球：钳制 floor 本身非法。 */
    MIN_SPAN_OUT_OF_RANGE,
    /** 安全边距不在 [0, 0.5)：内缩安全区判据无意义。 */
    SAFE_MARGIN_OUT_OF_RANGE,
    /** W70 缩放提示越出 [GlobeTileContract.MIN_ZOOM, GlobeTileContract.MAX_ZOOM]。 */
    LOD_OUT_OF_RANGE,
}

/** 先跳后推原因枚举：轨迹仍产出，含跳跃段 + 推近段两段。 */
enum class JumpReason {
    /** 目标角距或纵深比超远：直接长距离缓动穿越易晕，先跳到粗取景再推近。 */
    FAR_TARGET_JUMP_FIRST,
}

/** 跨度钳制原因枚举：落点跨度低于可读下限，轨迹落点收到下限。 */
enum class ClampReason {
    /** 目标落点跨度低于 [FocusRequest.minSpanDeg]，已钳到下限。 */
    TARGET_BELOW_MIN_SPAN,
}

/**
 * 推近规划统一结果（sealed 四态；恒非 null，四态之外不抛异常、不返 `null`）。
 */
sealed interface FocusPlanResult {

    /**
     * 正常推近：无跳段、未触下限；[targetLod] 为落点镜头侧层级提示，真正瓦片分级归 W70。
     */
    data class Focused(
        val path: FocusPath,
        val targetLod: GlobeLodLevel,
    ) : FocusPlanResult

    /** 先跳后推：[path] 含 JUMP + PUSH 两段；[reason] 说明超远触发类别。 */
    data class Jumped(
        val path: FocusPath,
        val reason: JumpReason,
    ) : FocusPlanResult

    /** 跨度钳制：[path] 落点跨度钳到 [minSpanDeg]；[reason] 说明触限类别。 */
    data class Clamped(
        val path: FocusPath,
        val minSpanDeg: Double,
        val reason: ClampReason,
    ) : FocusPlanResult

    /** 输入 / 配置不足：未产出有效轨迹；[reason] 为拒入分支。 */
    data class InsufficientData(val reason: FocusInsufficientReason) : FocusPlanResult
}
