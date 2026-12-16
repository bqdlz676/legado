package io.legado.app.ui.book.read.ink

/**
 * SVG path 形变插值（规格 §6 PathMorph：两 SVG path 之间插值，不硬切）。
 *
 * 本层为纯几何工具：把 path d 载荷抽成有序点列，点数不等时先重采样到固定点数，
 * 再按点线性插值；不引 Android `Path` / Compose，可离线 JVM 单测。
 * 边界：空串 / 无数值 / 单点都不崩，回落空表或单点表。
 */
internal object PathMorph {

    /** 重采样固定点数：两端路径统一到此密度后逐点插值，点数不等也不错位。 */
    const val RESAMPLE_POINTS: Int = 24

    /** 从 path d 载荷抽取有序点列；数值两两成组，落单尾值丢弃；无数值返回空表。 */
    fun pointsOf(svgPath: String): List<Pair<Float, Float>> {
        if (svgPath.isBlank()) return emptyList()
        val numbers = NUMBER_REGEX
            .findAll(svgPath)
            .map { it.value.toFloatOrNull() }
            .filterNotNull()
            .toList()
        return buildList {
            var i = 0
            while (i + 1 < numbers.size) {
                add(numbers[i] to numbers[i + 1])
                i += 2
            }
        }
    }

    /**
     * 重采样到 [count] 个点（按点列下标均匀取点；单点 / 空表兜底）。
     * count ≤ 1 时返回单点表，不除零。
     */
    fun resample(points: List<Pair<Float, Float>>, count: Int = RESAMPLE_POINTS): List<Pair<Float, Float>> {
        if (points.isEmpty()) return emptyList()
        if (count <= 1 || points.size == 1) return listOf(points.first())
        if (points.size == count) return points.toList()
        return List(count) { index ->
            val ratio = index.toFloat() / (count - 1)
            val scaled = ratio * (points.size - 1)
            val lo = scaled.toInt().coerceIn(0, points.size - 2)
            val hi = (lo + 1).coerceAtMost(points.size - 1)
            val frac = (scaled - lo).coerceIn(0f, 1f)
            val a = points[lo]
            val b = points[hi]
            Pair(
                a.first + (b.first - a.first) * frac,
                a.second + (b.second - a.second) * frac,
            )
        }
    }

    /** 两端点列逐点线性插值；t 夹到 [0,1]；长度不等时先各自重采样到同点数。 */
    fun lerpPoints(
        from: List<Pair<Float, Float>>,
        to: List<Pair<Float, Float>>,
        t: Float,
    ): List<Pair<Float, Float>> {
        if (from.isEmpty() || to.isEmpty()) return emptyList()
        val count = minOf(RESAMPLE_POINTS, from.size, to.size).coerceAtLeast(1)
        val a = resample(from, count)
        val b = resample(to, count)
        val k = t.coerceIn(0f, 1f)
        return a.zip(b) { p, q ->
            Pair(
                p.first + (q.first - p.first) * k,
                p.second + (q.second - p.second) * k,
            )
        }
    }

    /** 两段 path 插值：抽点 → 重采样 → 逐点 lerp，返回中间点列。 */
    fun morphPoints(fromPath: String, toPath: String, t: Float): List<Pair<Float, Float>> =
        lerpPoints(pointsOf(fromPath), pointsOf(toPath), t)

    /** 点列回填 path d 载荷（M 起点 + L 连点）；空表返回空串。 */
    fun toPathString(points: List<Pair<Float, Float>>): String {
        if (points.isEmpty()) return ""
        val head = "M ${format(points.first().first)} ${format(points.first().second)}"
        val rest = points.drop(1).joinToString(" ") {
            "L ${format(it.first)} ${format(it.second)}"
        }
        return if (rest.isEmpty()) head else "$head $rest"
    }

    private fun format(v: Float): String = v.toString()

    private val NUMBER_REGEX = Regex("-?\\d+(?:\\.\\d+)?")
}
