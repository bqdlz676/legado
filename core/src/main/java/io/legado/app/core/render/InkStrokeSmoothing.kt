package io.legado.app.core.render

import kotlin.math.acos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 手写批注笔迹平滑内核（纯 JVM，零视觉依赖）。
 *
 * 〔干什么〕把原始采样点列（坐标 + 压感 + 相对时间戳）处理成可绘制的平滑笔迹：距离 /
 * 时间双阈值去抖、拐点保真（曲率超阈处不外推、不圆化字角）、三次贝塞尔段拟合（按给定最大
 * 偏差容限自行求解控制点并按需分段）、压感映射笔锋宽度（起收笔渐细、转折稍粗）、按笔速调
 * 墨量（快笔枯、慢笔润），末做点列去重与单调时间校验。本件只出点列、控制点与比值快照，
 * 不碰 Canvas、不读时钟、不接平台随机源。
 *
 * 〔与 W63 批注锚点的分工〕[AnnotationAnchor] 管「批注钉回正文哪个字符区间」，回答身份
 * 归属；本件管「这笔墨迹在纸面坐标上写成什么形状、多宽多润」，不回写字符区间、不做正文指纹
 * 匹配。两侧只共享原始点列上的压感 / 时间戳标量，互不持有对方类型。
 *
 * 〔与 W92 墨迹晕染的分工〕[InkBleedSnapshot] 管「墨落纸之后往纤维里渗多远、毛边与湿边
 * 加深」；本件管「行笔当下的笔迹形态与墨量基调」，只给宽度比值与墨量比值，不生成扩散半径、
 * 抖动毛刺列与湿边带。实际着色、离屏缓冲、粒子铺排与路径绘制接线另单。
 *
 * 〔确定性口径〕纯函数：同入参逐点复现，不引用平台随机源；core 侧不 import `android.*`
 * 与 `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔边界口径·禁 null 兜底〕点列 < 2、时间戳非单调、压感越界、容限 ≤ 0、配置非法、非有限值、
 * 拟合最大偏差超限均为显式 sealed 分支，不静默夹取、不裸抛；非法输入原值随结果回显。
 */
object InkStrokeSmoothing {

    /**
     * 平滑入口：校验 → 去抖去重 → 速度 / 弧长 / 拐点 → 笔宽墨量 → 贝塞尔分段拟合。
     *
     * @param points 原始采样点列；压感 null 表示无压感笔（手指 / 鼠标），走速度反推模型；
     *   时间戳 null 表示该帧无时间戳，速度按参考步长反推。
     * @param config 去抖阈值 / 拐点角 / 偏差容限 / 笔锋墨量系数集中配置。
     */
    fun smooth(
        points: List<StrokePointInput>,
        config: InkSmoothingConfig = InkSmoothingConfig.Default,
    ): StrokeSmoothResult {
        // ① 空点列：无点可平滑，属信息量不足，不产出空快照兜底。
        if (points.isEmpty()) {
            return StrokeSmoothResult.InsufficientData(
                reason = StrokeSmoothingInsufficientReason.EMPTY_STROKE,
                detail = "点列为空，无笔迹可平滑",
            )
        }
        // ② 配置闸：偏差容限 ≤0 或非有限时「贴合到多近」没有合法尺度，先于坐标判定拒入。
        if (!config.maxDeviation.isFinite() || config.maxDeviation <= 0.0) {
            return StrokeSmoothResult.Rejected(
                stroke = rawEcho(points),
                reason = StrokeSmoothingRejectionReason.TOLERANCE_NON_POSITIVE,
                detail = "最大偏差容限非法：${config.maxDeviation}，必须 > 0",
            )
        }
        // ③ 配置闸：细分深度为负意味着既不允许拟合也不允许拆分，属配置错误，显式拒入。
        if (config.maxSubdivisionDepth < 0) {
            return StrokeSmoothResult.Rejected(
                stroke = rawEcho(points),
                reason = StrokeSmoothingRejectionReason.CONFIG_INVALID,
                detail = "最大细分深度为负：${config.maxSubdivisionDepth}，必须 ≥ 0",
            )
        }
        // ④ 非有限值：NaN / ±Infinity 会沿长度、速度、宽度、墨量链污染整笔，入口即记拒入。
        if (points.any {
                !it.x.isFinite() || !it.y.isFinite() ||
                    (it.pressure != null && !it.pressure.isFinite()) ||
                    (it.elapsedSeconds != null && !it.elapsedSeconds.isFinite())
            }
        ) {
            return StrokeSmoothResult.Rejected(
                stroke = rawEcho(points),
                reason = StrokeSmoothingRejectionReason.NON_FINITE_INPUT,
                detail = "坐标 / 压感 / 时间戳任一含 NaN 或 ±Infinity",
            )
        }
        // ⑤ 压感越界：压感语义闭区间 [0,1]，越界属输入错误；不就近夹取，交上层补值重算。
        if (points.any { it.pressure != null && (it.pressure < 0.0 || it.pressure > 1.0) }) {
            return StrokeSmoothResult.Rejected(
                stroke = rawEcho(points),
                reason = StrokeSmoothingRejectionReason.PRESSURE_OUT_OF_RANGE,
                detail = "存在压感落在 [0,1] 闭区间之外的采样点",
            )
        }
        // ⑥ 时间戳单调校验：相邻两帧都带时间戳时后帧不得早于前帧；相等视为同帧，合法。
        for (i in 1 until points.size) {
            val prevT = points[i - 1].elapsedSeconds
            val curT = points[i].elapsedSeconds
            if (prevT != null && curT != null && curT < prevT) {
                return StrokeSmoothResult.Rejected(
                    stroke = rawEcho(points),
                    reason = StrokeSmoothingRejectionReason.TIMESTAMP_NON_MONOTONIC,
                    detail = "时间戳在第 ${i - 1}→$i 帧倒挂：$prevT → $curT",
                )
            }
        }
        // ⑦ 单点：无对偶方向可算速度、切线、起收笔剖面，显式数据不足态，不兜底成线段。
        if (points.size < 2) {
            return StrokeSmoothResult.InsufficientData(
                reason = StrokeSmoothingInsufficientReason.SINGLE_POINT,
                detail = "点列仅 ${points.size} 个点，撑不起一笔笔迹",
            )
        }

        // ⑧ 去抖 + 去重：距离 / 时间双滤同时满足才判抖动近点剔除；完全重合单列原因上报。
        val kept = ArrayList<StrokePointInput>(points.size)
        var droppedNear = 0
        var droppedDup = 0
        for (p in points) {
            val last = kept.lastOrNull()
            if (last == null) { kept.add(p); continue }
            val dist = hypot(p.x - last.x, p.y - last.y)
            val dt = if (last.elapsedSeconds != null && p.elapsedSeconds != null) {
                p.elapsedSeconds!! - last.elapsedSeconds!!
            } else { null }
            when {
                dist <= config.zeroLengthEps -> droppedDup++
                dist <= config.deJitterDistanceEps &&
                    (dt == null || dt <= config.deJitterTimeEps) -> droppedNear++
                else -> kept.add(p)
            }
        }
        // 去抖后退化到单点：原始列虽有多点，但有效信息量不足，交 InsufficientData 分支。
        if (kept.size < 2) {
            return StrokeSmoothResult.InsufficientData(
                reason = StrokeSmoothingInsufficientReason.SINGLE_POINT,
                detail = "去抖 / 去重后仅剩 ${kept.size} 个有效点",
            )
        }

        val speeds = speeds(kept, config)
        val arcRatios = arcRatios(kept, config.zeroLengthEps)
        val corners = cornerMask(kept, config.cornerAngleRadians)

        // ⑨ 逐点笔宽 / 墨量：比值均为归一化快照，绝对笔宽由上层 W39 剖面层按基准宽度乘算。
        val smoothed = ArrayList<SmoothedPoint>(kept.size)
        for (i in kept.indices) {
            val p = kept[i]
            smoothed.add(
                SmoothedPoint(
                    x = p.x, y = p.y, pressure = p.pressure,
                    widthRatio = widthAt(p, speeds[i], corners[i], arcRatios[i], config),
                    inkRatio = inkAt(p, speeds[i], config),
                    elapsedSeconds = p.elapsedSeconds,
                )
            )
        }
        val totalLength = segmentLengths(kept, config.zeroLengthEps).sum()

        // ⑩ 贝塞尔分段拟合：拐点强制切段；容限内一段三次曲线贴合，超容限按最偏点细分；
        //    细分深度用尽仍超限，落 DEVIATION_EXCEEDED 拒入，不硬凑圆滑曲线。
        val segments = fitSegments(kept, corners, config) ?: return StrokeSmoothResult.Rejected(
            stroke = SmoothStroke(smoothed, totalLength, points.size, kept.size),
            reason = StrokeSmoothingRejectionReason.DEVIATION_EXCEEDED,
            detail = "细分深度 ${config.maxSubdivisionDepth} 用尽后，仍有采样点偏离贝塞尔曲线超过容限 ${config.maxDeviation}",
        )

        val stroke = SmoothStroke(smoothed, totalLength, points.size, kept.size)
        val dropped = droppedNear + droppedDup
        return when {
            dropped == 0 -> StrokeSmoothResult.Smoothed(stroke = stroke, segments = segments)
            else -> StrokeSmoothResult.Thinned(
                stroke = stroke, segments = segments, dropped = dropped,
                reason = if (droppedDup > 0) ThinReason.EXACT_DUPLICATE else ThinReason.DEJITTER_DISTANCE_TIME,
            )
        }
    }

    /** 按拐点掩码把点列切成不跨拐点的拟合区间；拐点本身作为两段公共端点保留。 */
    private fun splitSpans(points: List<StrokePointInput>, corners: BooleanArray): List<Pair<Int, Int>> {
        val cuts = ArrayList<Int>()
        cuts.add(0)
        for (i in 1 until corners.size - 1) if (corners[i]) cuts.add(i)
        cuts.add(points.size - 1)
        val spans = ArrayList<Pair<Int, Int>>(cuts.size - 1)
        for (k in 0 until cuts.size - 1) spans.add(cuts[k] to cuts[k + 1])
        return spans
    }

    /** 逐区间拟合贝塞尔段；任一区间细分后仍超限返回 null，由入口记 DEVIATION_EXCEEDED。 */
    private fun fitSegments(
        points: List<StrokePointInput>,
        corners: BooleanArray,
        config: InkSmoothingConfig,
    ): List<CubicSegment>? {
        val out = ArrayList<CubicSegment>()
        for ((i, j) in splitSpans(points, corners)) {
            val span = fitSpan(points, i, j, config, depth = 0) ?: return null
            out.addAll(span)
        }
        return out
    }

    /** 单区间递归拟合：两点出直线段；多点先解控制点，超容限按最偏点一分为二。 */
    private fun fitSpan(
        points: List<StrokePointInput>,
        i: Int, j: Int,
        config: InkSmoothingConfig, depth: Int,
    ): List<CubicSegment>? {
        val p0 = points[i]
        val p3 = points[j]
        // 两点区间：三次曲线退化为弦直线，控制点三等分弦长，偏差恒为 0，无需细分。
        if (j - i <= 1) {
            val dx = (p3.x - p0.x) / 3.0
            val dy = (p3.y - p0.y) / 3.0
            return listOf(
                CubicSegment(
                    p0x = p0.x, p0y = p0.y,
                    c1x = p0.x + dx, c1y = p0.y + dy,
                    c2x = p3.x - dx, c2y = p3.y - dy,
                    p3x = p3.x, p3y = p3.y, startIndex = i, endIndex = j,
                )
            )
        }
        val prev = points[max(0, i - 1)]
        val next = points[min(points.size - 1, j + 1)]
        val p1 = points[i + 1]
        val p2 = points[j - 1]
        // Catmull-Rom 转三次贝塞尔：控制点由邻点切线方向派生，不引外部曲线库，1/6 为
        // CR→Bézier 标准切向量缩放。
        val c1x = p0.x + (p1.x - prev.x) / 6.0
        val c1y = p0.y + (p1.y - prev.y) / 6.0
        val c2x = p3.x - (next.x - p2.x) / 6.0
        val c2y = p3.y - (next.y - p2.y) / 6.0

        val (maxDev, splitAt) = maxDeviation(points, i, j, c1x, c1y, c2x, c2y)
        if (maxDev <= config.maxDeviation) {
            return listOf(
                CubicSegment(
                    p0x = p0.x, p0y = p0.y, c1x = c1x, c1y = c1y,
                    c2x = c2x, c2y = c2y, p3x = p3.x, p3y = p3.y,
                    startIndex = i, endIndex = j,
                )
            )
        }
        // 超容限：深度未用尽则在最偏点拆分两段递归；用尽仍超限返回 null 走拒入分支。
        if (depth >= config.maxSubdivisionDepth) return null
        val left = fitSpan(points, i, splitAt, config, depth + 1) ?: return null
        val right = fitSpan(points, splitAt, j, config, depth + 1) ?: return null
        return left + right
    }

    /**
     * 求区间内各内部采样点到当前三次曲线的最大偏差：参数 t 按弦长比例取值，曲线点由三次
     * 贝塞尔闭式求值；返回最大偏差值与最偏点下标（供拆分定位）。
     */
    private fun maxDeviation(
        points: List<StrokePointInput>,
        i: Int, j: Int,
        c1x: Double, c1y: Double, c2x: Double, c2y: Double,
    ): Pair<Double, Int> {
        val p0 = points[i]
        val p3 = points[j]
        val chord = hypot(p3.x - p0.x, p3.y - p0.y)
        var worst = 0.0
        var worstIndex = i + 1
        for (m in i + 1 until j) {
            val pm = points[m]
            val t = if (chord > 0.0) {
                hypot(pm.x - p0.x, pm.y - p0.y) / chord
            } else { 0.0 }.coerceIn(0.0, 1.0)
            val (bx, by) = bezierPoint(p0.x, p0.y, c1x, c1y, c2x, c2y, p3.x, p3.y, t)
            val dev = hypot(pm.x - bx, pm.y - by)
            if (dev > worst) { worst = dev; worstIndex = m }
        }
        return worst to worstIndex
    }

    /** 三次贝塞尔闭式求值：B(t) = (1-t)³P0 + 3(1-t)²t C1 + 3(1-t)t² C2 + t³ P3。 */
    private fun bezierPoint(
        p0x: Double, p0y: Double, c1x: Double, c1y: Double,
        c2x: Double, c2y: Double, p3x: Double, p3y: Double, t: Double,
    ): Pair<Double, Double> {
        val u = 1.0 - t
        val w0 = u * u * u
        val w1 = 3.0 * u * u * t
        val w2 = 3.0 * u * t * t
        val w3 = t * t * t
        return w0 * p0x + w1 * c1x + w2 * c2x + w3 * p3x to
            w0 * p0y + w1 * c1y + w2 * c2y + w3 * p3y
    }

    /** 逐段长度；重合段记 0，总长度判定在上游统一做，段内不静默合并重合点。 */
    private fun segmentLengths(points: List<StrokePointInput>, eps: Double): List<Double> {
        val out = ArrayList<Double>(points.size - 1)
        for (i in 0 until points.size - 1) {
            val len = hypot(points[i + 1].x - points[i].x, points[i + 1].y - points[i].y)
            out.add(if (len <= eps) 0.0 else len)
        }
        return out
    }

    /** 逐点速度（坐标单位 / 秒）：段速度 = 段长 / 时间差；时间戳缺省或倒挂按参考步长反推。 */
    private fun speeds(points: List<StrokePointInput>, config: InkSmoothingConfig): List<Double> {
        val n = points.size
        val seg = ArrayList<Double>(max(0, n - 1))
        for (i in 0 until n - 1) {
            val a = points[i]
            val b = points[i + 1]
            val len = hypot(b.x - a.x, b.y - a.y)
            val dt = if (a.elapsedSeconds != null && b.elapsedSeconds != null) {
                val raw = b.elapsedSeconds!! - a.elapsedSeconds!!
                if (raw > 0.0) raw else REFERENCE_DT
            } else { REFERENCE_DT }
            seg.add(len / dt)
        }
        val out = ArrayList<Double>(n)
        for (i in 0 until n) {
            val speed = when {
                seg.isEmpty() -> 0.0
                i == 0 -> seg[0]
                i == n - 1 -> seg[seg.size - 1]
                else -> (seg[i - 1] + seg[i]) * 0.5
            }
            out.add(speed)
        }
        return out
    }

    /** 逐点累计弧长比例 ∈ [0,1]；总长度为零的退化情形上游已拒，这里不再兜底。 */
    private fun arcRatios(points: List<StrokePointInput>, eps: Double): List<Double> {
        val lengths = segmentLengths(points, eps)
        val total = lengths.sum()
        val out = ArrayList<Double>(lengths.size + 1)
        var acc = 0.0
        out.add(0.0)
        for (len in lengths) {
            acc += len
            out.add(if (total > eps) acc / total else 0.0)
        }
        return out
    }

    /** 拐点掩码：内部点入 / 出切线夹角 ≥ 阈值记真；端点不参与转角判定。 */
    private fun cornerMask(points: List<StrokePointInput>, cornerAngleRadians: Double): BooleanArray {
        val n = points.size
        val mask = BooleanArray(n)
        for (i in 1 until n - 1) {
            val inX = points[i].x - points[i - 1].x
            val inY = points[i].y - points[i - 1].y
            val outX = points[i + 1].x - points[i].x
            val outY = points[i + 1].y - points[i].y
            val inLen = hypot(inX, inY)
            val outLen = hypot(outX, outY)
            if (inLen <= 0.0 || outLen <= 0.0) continue
            val cosAngle = ((inX * outX + inY * outY) / (inLen * outLen)).coerceIn(-1.0, 1.0)
            mask[i] = acos(cosAngle) >= cornerAngleRadians
        }
        return mask
    }

    /** 笔宽比值：有压感走压感主项，无压感走速度反推；起收笔渐细、转折稍粗，宽度恒为正。 */
    private fun widthAt(
        p: StrokePointInput, speed: Double, corner: Boolean,
        arcRatio: Double, config: InkSmoothingConfig,
    ): Double {
        val pressure = p.pressure
        var base = if (pressure != null) {
            config.pressureWidthWeight * pressure + (1.0 - config.pressureWidthWeight)
        } else {
            0.5 + 0.5 / (1.0 + speed * config.speedScale)
        }
        base = applyOnset(base, arcRatio, config)
        base = applyRelease(base, arcRatio, config)
        if (corner) base *= config.cornerBoost
        return base.coerceAtLeast(config.tipWidthRatio)
    }

    /** 墨量比值：快笔枯、慢笔润；有压感压感主项 + 速度副项，无压感纯速度反向档位。 */
    private fun inkAt(p: StrokePointInput, speed: Double, config: InkSmoothingConfig): Double {
        val speedTerm = 1.0 / (1.0 + speed * config.speedScale)
        val pressure = p.pressure
        return if (pressure != null) {
            (pressure * config.pressureInkWeight + speedTerm * (1.0 - config.pressureInkWeight))
                .coerceIn(0.0, 1.0)
        } else { speedTerm.coerceIn(0.0, 1.0) }
    }

    /** 起笔爬升：首段弧长内宽度从起步残宽平滑爬到满宽；smoothstep 避免起步突兀折角。 */
    private fun applyOnset(width: Double, arcRatio: Double, config: InkSmoothingConfig): Double {
        if (config.onsetRatio <= 0.0 || arcRatio >= config.onsetRatio) return width
        val t = smoothstep(arcRatio / config.onsetRatio)
        return width * (ONSET_FLOOR + (1.0 - ONSET_FLOOR) * t)
    }

    /** 收笔出锋：末段弧长内宽度平滑衰减到 tipWidthRatio 残宽，尾端收束成尖但不归零。 */
    private fun applyRelease(width: Double, arcRatio: Double, config: InkSmoothingConfig): Double {
        if (config.releaseRatio <= 0.0 || arcRatio <= 1.0 - config.releaseRatio) return width
        val t = smoothstep((arcRatio - (1.0 - config.releaseRatio)) / config.releaseRatio)
        val factor = config.tipWidthRatio + (1.0 - config.tipWidthRatio) * (1.0 - t)
        return width * factor
    }

    /** smoothstep 插值：t 截到 [0,1]，端点斜率为 0，起收笔过渡无折角。 */
    private fun smoothstep(t: Double): Double {
        val x = t.coerceIn(0.0, 1.0)
        return x * x * (3.0 - 2.0 * x)
    }

    /** 拒入时原值回显：点列原样保留，宽度 / 墨量给中性比值，供上层回显「原值 + 原因」。 */
    private fun rawEcho(points: List<StrokePointInput>): SmoothStroke = SmoothStroke(
        points = points.map {
            SmoothedPoint(
                x = it.x, y = it.y, pressure = it.pressure,
                widthRatio = 1.0, inkRatio = 1.0, elapsedSeconds = it.elapsedSeconds,
            )
        },
        totalLength = 0.0, originalCount = points.size, keptCount = points.size,
    )

    private companion object {
        /** 参考时间步（秒）：时间戳缺省时按 60fps 等步长反推速度，测试不绑真实帧率。 */
        const val REFERENCE_DT: Double = 1.0 / 60.0
        /** 起笔爬升段宽度下限占满宽比例；起步不贴零，避免起笔成针尖断点。 */
        const val ONSET_FLOOR: Double = 0.35
    }
}

/**
 * 平滑后单个采样点只读快照：位置 + 原压感回显 + 笔宽比值 + 墨量比值。
 *
 * @param pressure 原压感 ∈ [0,1]；null 表示无压感笔，宽度 / 墨量走速度反推模型。
 * @param widthRatio 笔宽归一化比值；绝对笔宽由上层笔锋剖面层按基准宽度乘算，本件不出绝对宽。
 * @param inkRatio 墨量归一化比值 ∈ [0,1]；快笔偏枯、慢笔偏润，供墨色 / 飞白分层着色。
 * @param elapsedSeconds 原相对起笔时刻时间戳（秒）；null 表示该帧无时间戳。
 */
data class SmoothedPoint(
    val x: Double,
    val y: Double,
    val pressure: Double?,
    val widthRatio: Double,
    val inkRatio: Double,
    val elapsedSeconds: Double?,
)

/**
 * 一段三次贝塞尔只读快照：端点 P0 / P3 与两个控制点 C1 / C2 + 回指原点点列的下标区间。
 * 路径绘制接线层拿到本结构即可直接铺贝塞尔路径，本件不持有 Paint 与画布状态。
 */
data class CubicSegment(
    val p0x: Double, val p0y: Double,
    val c1x: Double, val c1y: Double,
    val c2x: Double, val c2y: Double,
    val p3x: Double, val p3y: Double,
    val startIndex: Int, val endIndex: Int,
)

/**
 * 平滑完成后的只读笔迹：逐点快照 + 总弧长 + 原始 / 保留点数；上层拿不到内核可变状态。
 *
 * @param originalCount 输入原始采样点数。
 * @param keptCount 去抖 / 去重后参与拟合的有效点数。
 */
data class SmoothStroke(
    val points: List<SmoothedPoint>,
    val totalLength: Double,
    val originalCount: Int,
    val keptCount: Int,
)

/**
 * 平滑阈值与系数集中配置；阈值 / 系数钉在这一处，函数体内不散落魔法数，调参只动本类。
 */
data class InkSmoothingConfig(
    /** 去抖距离阈值（坐标单位）：与上一保留点距离 ≤ 此值才可能被判为抖动近点剔除。 */
    val deJitterDistanceEps: Double = DEFAULT_DEJITTER_DIST,
    /** 去抖时间阈值（秒）：距离满足且帧间隔 ≤ 此值才剔除；缺时间戳只看距离。 */
    val deJitterTimeEps: Double = DEFAULT_DEJITTER_TIME,
    /** 拐点判定夹角阈值（弧度）；夹角达到即记拐点，强制切段不外推圆化。 */
    val cornerAngleRadians: Double = DEFAULT_CORNER_ANGLE,
    /** 贝塞尔拟合最大偏差容限（坐标单位）；必须 > 0，超限细分，用尽仍超限则拒入。 */
    val maxDeviation: Double = DEFAULT_MAX_DEVIATION,
    /** 贝塞尔递归细分最大深度；0 表示不允许拆分，超容限即拒入。 */
    val maxSubdivisionDepth: Int = DEFAULT_MAX_DEPTH,
    /** 起笔爬升段占总弧长比例 ∈ [0,1)；0 表示不起笔渐细。 */
    val onsetRatio: Double = DEFAULT_ONSET_RATIO,
    /** 收笔出锋段占总弧长比例 ∈ [0,1)；0 表示不收笔渐细。 */
    val releaseRatio: Double = DEFAULT_RELEASE_RATIO,
    /** 转折处笔宽加粗倍率；拐点宽度乘此值，邻位不额外过渡。 */
    val cornerBoost: Double = DEFAULT_CORNER_BOOST,
    /** 速度模型系数：越大速度对收窄 / 减墨越敏感。 */
    val speedScale: Double = DEFAULT_SPEED_SCALE,
    /** 有压感时笔宽压感主项权重；其余份额走速度反推副项。 */
    val pressureWidthWeight: Double = DEFAULT_PRESSURE_WEIGHT,
    /** 有压感时墨量压感主项权重；其余份额走速度反向副项。 */
    val pressureInkWeight: Double = DEFAULT_PRESSURE_INK_WEIGHT,
    /** 尾锋残余宽度占比；收笔最细处不低于此比值，保证宽度恒正。 */
    val tipWidthRatio: Double = DEFAULT_TIP_RATIO,
    /** 重合点判定阈值：段长 ≤ 此值记完全重合，单列去重原因。 */
    val zeroLengthEps: Double = DEFAULT_ZERO_EPS,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: InkSmoothingConfig = InkSmoothingConfig()

        const val DEFAULT_DEJITTER_DIST: Double = 0.5
        const val DEFAULT_DEJITTER_TIME: Double = 0.02
        /** 35°：小于此角视为平滑弯道，不触发拐点切段与顿笔加粗。 */
        const val DEFAULT_CORNER_ANGLE: Double = 0.6108652381980153
        const val DEFAULT_MAX_DEVIATION: Double = 1.5
        const val DEFAULT_MAX_DEPTH: Int = 4
        const val DEFAULT_ONSET_RATIO: Double = 0.12
        const val DEFAULT_RELEASE_RATIO: Double = 0.15
        const val DEFAULT_CORNER_BOOST: Double = 1.3
        const val DEFAULT_SPEED_SCALE: Double = 0.3
        const val DEFAULT_PRESSURE_WEIGHT: Double = 0.7
        const val DEFAULT_PRESSURE_INK_WEIGHT: Double = 0.7
        const val DEFAULT_TIP_RATIO: Double = 0.04
        const val DEFAULT_ZERO_EPS: Double = 1e-9
    }
}

/** 平滑推演结果（sealed 四态）：正常平滑 / 去抖抽稀 / 不可受理 / 数据不足，禁 null、禁裸抛。 */
sealed class StrokeSmoothResult {

    /** 正常平滑：点列无需剔除，附平滑笔迹与贝塞尔分段只读快照。 */
    data class Smoothed(
        val stroke: SmoothStroke,
        val segments: List<CubicSegment>,
    ) : StrokeSmoothResult()

    /** 去抖 / 去重后出笔：附笔迹、分段、剔除点数与剔除原因；原始 / 保留点数在 stroke 内回显。 */
    data class Thinned(
        val stroke: SmoothStroke,
        val segments: List<CubicSegment>,
        val dropped: Int,
        val reason: ThinReason,
    ) : StrokeSmoothResult()

    /** 入口拒入：输入非法，未产出拟合剖面；原值随 [stroke] 回显，[reason] + [detail] 说明原因。 */
    data class Rejected(
        val stroke: SmoothStroke,
        val reason: StrokeSmoothingRejectionReason,
        val detail: String,
    ) : StrokeSmoothResult()

    /** 数据不足：点列形态撑不起一笔笔迹（空列 / 单点 / 去抖后退化），上层走待补数据分支。 */
    data class InsufficientData(
        val reason: StrokeSmoothingInsufficientReason,
        val detail: String,
    ) : StrokeSmoothResult()
}

/** 去抖剔除原因枚举；距离时间双滤与完全重合分列，便于上层统计采样质量。 */
enum class ThinReason {
    /** 距离 + 时间双阈值判定为抖动近点剔除。 */
    DEJITTER_DISTANCE_TIME,

    /** 与上一保留点完全重合，按去重剔除。 */
    EXACT_DUPLICATE,
}

/** 拒入原因枚举（纯 JVM，无平台类型）；每条对应一条独立校验分支。 */
enum class StrokeSmoothingRejectionReason {
    /** 最大偏差容限 ≤ 0 或非有限，拟合尺度不成立。 */
    TOLERANCE_NON_POSITIVE,

    /** 配置项非法（如细分深度为负）。 */
    CONFIG_INVALID,

    /** 坐标 / 压感 / 时间戳任一含 NaN 或 ±Infinity。 */
    NON_FINITE_INPUT,

    /** 压感落在 [0,1] 闭区间之外。 */
    PRESSURE_OUT_OF_RANGE,

    /** 相邻帧时间戳倒挂，非单调递增（相等视为同帧，合法）。 */
    TIMESTAMP_NON_MONOTONIC,

    /** 细分深度用尽后，仍有采样点偏离贝塞尔曲线超过容限。 */
    DEVIATION_EXCEEDED,
}

/** 数据不足原因枚举；与拒入区分：输入类型合法但信息量不足以成笔。 */
enum class StrokeSmoothingInsufficientReason {
    /** 点列为空。 */
    EMPTY_STROKE,

    /** 原始单点，或去抖 / 去重后退化为单点。 */
    SINGLE_POINT,
}
