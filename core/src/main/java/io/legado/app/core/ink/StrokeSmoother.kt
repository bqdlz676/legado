package io.legado.app.core.ink

import kotlin.math.hypot

/**
 * 笔迹抽稀与平滑内核（纯 JVM，零视觉依赖）。
 *
 * 〔干什么〕把画板上报上来的原始触点序列做两道几何加工：先用 RDP
 * （Ramer–Douglas–Peucker）折线抽稀把容差内的冗余采样点删掉、保留首末点与折点；
 * 再以抽稀后的锚点为骨架，按「相邻锚点中点作端点、原锚点作控制点」生成一串二次贝塞尔
 * 段。本件只算点与段、只出坐标 / 压感标量，不碰 `Canvas`、不建 `Path`、不读时钟、
 * 不接平台随机源；着色与路径绘制接线另单。
 *
 * 〔时间戳口径·显式声明〕触点只保留坐标与压感，时间戳不参与任何计算：本件不接收、
 * 不读取、不比较时间字段，抽稀与平滑结果只由几何位置与压感决定。为什么：压感 / 速度类
 * 内核另在 render 侧处理，本件只承担几何抽稀与曲线骨架，避免两套时间口径互相污染。
 *
 * 〔确定性口径〕纯函数：同一入参逐点复现同一结果；数学只引 `kotlin.math`，不引外部
 * 几何库。core 侧不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔边界口径·禁 null 兜底〕容差非有限或 ≤ 0、点列超上限、点数 < 2、坐标 / 压感非有限、
 * 压力越界均为显式 sealed 分支；压力越界不整批拒收，而是钳到 [0,1] 并把原值随
 * [ClampRecord] 留痕后继续完成抽稀平滑。非法输入原值随结论回显，不静默夹取、不裸抛、
 * 不留空白态。
 */
object StrokeSmoother {

    /** 默认抽稀容差（坐标单位）：点到首尾连线距离小于此值即被抽掉；ε 越大保留点越少。 */
    const val DEFAULT_TOLERANCE: Float = 1.5f

    /** 单次受理点列上限：超过即超量拒绝，避免长笔在抽稀与分段上失控。 */
    const val MAX_POINTS: Int = 20000

    /** 压力下界：越界压力钳到此值并留痕。 */
    const val PRESSURE_MIN: Float = 0f

    /** 压力上界：越界压力钳到此值并留痕。 */
    const val PRESSURE_MAX: Float = 1f

    /**
     * 原始触点：坐标与压感均为 Float。
     *
     * 〔为什么存在〕作为本件唯一输入类型，把「位置 + 压感」绑成不可变值；压感缺省在
     * 上游填，本件只校验区间与钳位。时间戳不属于本类型，见类级 KDoc 的时间戳口径。
     */
    data class InkPoint(
        val x: Float,
        val y: Float,
        val pressure: Float,
    )

    /**
     * 压力钳位留痕：记录越界点的原压力与钳位后压力。
     *
     * 〔为什么存在〕钳位若悄悄发生，上层就无法复核哪些点的压感被改过；留痕让越界可
     * 回溯，符合「不静默降级」的边界口径。
     */
    data class ClampRecord(
        val index: Int,
        val rawPressure: Float,
        val clampedPressure: Float,
    )

    /**
     * 二次贝塞尔段：起点 / 控制点 / 终点。
     *
     * 〔为什么存在〕二次贝塞尔只需一个控制点即可表达一段圆滑转场；本件控制点取原锚点，
     * 端点取相邻锚点中点（首末段退回原锚点），段序列即平滑骨架。
     */
    data class BezierSegment(
        val start: InkPoint,
        val control: InkPoint,
        val end: InkPoint,
    )

    /**
     * 抽稀 + 平滑后的快照：锚点列、平滑段列、压力钳位留痕。
     *
     * 〔为什么存在〕把一次加工的三类产出绑成不可变值，供成功态与压力越界态复用同一份
     * 结构，避免两个分支各写一套字段。无压力越界时 [clamped] 为空表。
     */
    data class Smoothed(
        val anchors: List<InkPoint>,
        val segments: List<BezierSegment>,
        val clamped: List<ClampRecord>,
    )

    /**
     * 处理结论：全部为显式 sealed 分支，禁 `null`、禁静默降级、禁空白态。
     *
     * 〔为什么存在〕把「成功」与每一种非法 / 退化输入编进类型，上层必须穷举分支才能取到
     * 点列，漏判就在编译期暴露，而不是运行期踩到空值。
     */
    sealed interface StrokeResult {

        /** 合法输入，已抽稀并平滑；[smoothed] 携带锚点、段列与钳位留痕（此时留痕为空）。 */
        data class Ok(val smoothed: Smoothed) : StrokeResult

        /** 点数不足：输入点列 < 2，无法构成线段；[count] 回显实际点数。 */
        data class TooFewPoints(val count: Int) : StrokeResult

        /** 容差非法：ε 非有限或 ≤ 0；[tolerance] 回显被拒的容差值。 */
        data class ToleranceInvalid(val tolerance: Float) : StrokeResult

        /** 坐标非法：x / y / 压力为 NaN / Inf 等非有限值；[index] 为首处非法下标，[point] 回显原值。 */
        data class CoordinateInvalid(val index: Int, val point: InkPoint) : StrokeResult

        /** 压力越界：越界压力已钳到 [PRESSURE_MIN, PRESSURE_MAX] 并留痕，仍继续完成抽稀平滑；快照随本分支回显。 */
        data class PressureOutOfRange(val smoothed: Smoothed) : StrokeResult

        /** 超量拒绝：点数 > [MAX_POINTS]；[count] 回显实际点数。 */
        data class TooManyPoints(val count: Int) : StrokeResult
    }

    /**
     * 入口：容差先验 → 超量 / 点数校验 → 非有限值校验 → 压力钳位留痕 → RDP 抽稀 → 二次贝塞尔段生成。
     *
     * @param points 原始触点列；坐标与压感为 Float，时间戳不参与计算。
     * @param tolerance 抽稀容差 ε，默认 [DEFAULT_TOLERANCE]；必须为有限正数。
     * @return 显式 sealed 结论；合法路径返回 [StrokeResult.Ok]，压力越界返回 [StrokeResult.PressureOutOfRange]。
     */
    fun smooth(points: List<InkPoint>, tolerance: Float = DEFAULT_TOLERANCE): StrokeResult {
        // 容差先验：非有限或 ≤ 0 直接拒，不进入几何计算。
        if (!tolerance.isFinite() || tolerance <= 0f) {
            return StrokeResult.ToleranceInvalid(tolerance)
        }
        // 超量拒绝：上限集中在 [MAX_POINTS]，避免长笔放大后续抽稀 / 分段开销。
        if (points.size > MAX_POINTS) {
            return StrokeResult.TooManyPoints(points.size)
        }
        // 点数不足：两点才能定一段折线。
        if (points.size < 2) {
            return StrokeResult.TooFewPoints(points.size)
        }
        // 非有限值（坐标 / 压力）：NaN、Inf 一律拒，距离与中点运算无法在其上保持确定性。
        points.forEachIndexed { index, point ->
            if (!point.x.isFinite() || !point.y.isFinite() || !point.pressure.isFinite()) {
                return StrokeResult.CoordinateInvalid(index, point)
            }
        }
        // 压力越界：钳位到 [0,1] 并逐条留痕，钳位后的点列继续参与几何加工。
        val clamped = mutableListOf<ClampRecord>()
        val sanitized = points.mapIndexed { index, point ->
            if (point.pressure < PRESSURE_MIN || point.pressure > PRESSURE_MAX) {
                val clampedPressure = point.pressure.coerceIn(PRESSURE_MIN, PRESSURE_MAX)
                clamped.add(ClampRecord(index, point.pressure, clampedPressure))
                point.copy(pressure = clampedPressure)
            } else {
                point
            }
        }
        // RDP 抽稀：保留首末点与偏离折线超过 ε 的折点。
        val anchors = rdp(sanitized, tolerance)
        // 抽稀后退化为 < 2 点（理论上首末必留，此分支为防御性兜底）。
        if (anchors.size < 2) {
            return StrokeResult.TooFewPoints(anchors.size)
        }
        // 二次贝塞尔段骨架生成。
        val segments = buildSegments(anchors)
        val snapshot = Smoothed(anchors = anchors, segments = segments, clamped = clamped)
        return if (clamped.isEmpty()) {
            StrokeResult.Ok(snapshot)
        } else {
            StrokeResult.PressureOutOfRange(snapshot)
        }
    }

    /**
     * RDP 折线抽稀：迭代版（索引栈，避免长笔递归爆栈）。
     *
     * 〔为什么存在〕原始采样在平直段会重复落点，抽稀后折点保真、平直段瘦身，平滑骨架
     * 只架在有意义的锚点上。返回顺序与原列一致，首末点必保留。
     */
    private fun rdp(points: List<InkPoint>, eps: Float): List<InkPoint> {
        if (points.size < 3) {
            return points
        }
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.size - 1] = true
        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.size - 1)
        while (stack.isNotEmpty()) {
            val (lo, hi) = stack.removeLast()
            if (hi - lo < 2) {
                continue
            }
            var maxDistance = -1f
            var maxIndex = -1
            for (index in lo + 1 until hi) {
                val distance = distanceToSegment(points[index], points[lo], points[hi])
                if (distance > maxDistance) {
                    maxDistance = distance
                    maxIndex = index
                }
            }
            if (maxIndex >= 0 && maxDistance > eps) {
                keep[maxIndex] = true
                stack.addLast(lo to maxIndex)
                stack.addLast(maxIndex to hi)
            }
        }
        return points.filterIndexed { index, _ -> keep[index] }
    }

    /**
     * 点到线段的最短距离；线段退化（首末重合）时退回点到端点距离。
     *
     * 〔为什么存在〕RDP 判折点靠的就是「离首尾连线多远」，距离口径必须稳定可复现，
     * 故投影参数先夹到 [0,1] 再求垂线距离。
     */
    private fun distanceToSegment(point: InkPoint, a: InkPoint, b: InkPoint): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0f) {
            return hypot(point.x - a.x, point.y - a.y)
        }
        var t = ((point.x - a.x) * dx + (point.y - a.y) * dy) / lengthSquared
        t = when {
            t < 0f -> 0f
            t > 1f -> 1f
            else -> t
        }
        val projectionX = a.x + t * dx
        val projectionY = a.y + t * dy
        return hypot(point.x - projectionX, point.y - projectionY)
    }

    /**
     * 两锚点中点：坐标取算术平均，压力取算术平均（压感随中点插值，不丢不截）。
     *
     * 〔为什么存在〕二次贝塞尔端点架在相邻锚点中点上，中点需要一个确定的压力值，平均
     * 是最朴素可复现的插值口径。
     */
    private fun midpoint(a: InkPoint, b: InkPoint): InkPoint {
        return InkPoint(
            x = (a.x + b.x) / 2f,
            y = (a.y + b.y) / 2f,
            pressure = (a.pressure + b.pressure) / 2f,
        )
    }

    /**
     * 由锚点列生成二次贝塞尔段，段数 = 锚点数 - 1。
     *
     * 口径：相邻锚点中点为内部端点；控制点取原锚点；首段起点与末段终点退回原首末锚点，
     * 保证整笔首尾不被中点化推出去。段序列顺序与锚点顺序一致。
     */
    private fun buildSegments(anchors: List<InkPoint>): List<BezierSegment> {
        val count = anchors.size
        if (count < 2) {
            return emptyList()
        }
        val midpoints = ArrayList<InkPoint>(count - 1)
        for (index in 0 until count - 1) {
            midpoints.add(midpoint(anchors[index], anchors[index + 1]))
        }
        val segments = ArrayList<BezierSegment>(count - 1)
        for (index in 0 until count - 1) {
            val start = if (index == 0) anchors[0] else midpoints[index - 1]
            val control = anchors[index]
            val end = if (index == count - 2) anchors[count - 1] else midpoints[index]
            segments.add(BezierSegment(start = start, control = control, end = end))
        }
        return segments
    }
}
