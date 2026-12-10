package io.legado.app.core.a2.pattern2

import kotlin.math.abs

/** 母题四型：回纹方折回旋、云纹弧卷成团、雷纹折角闪电、水波纹层叠起伏。 */
enum class MotifType { MEANDER, CLOUD, THUNDER, WATER }

/** 纹样格点：整数格位坐标，供上层按网格铺贴描线。 */
data class GridPoint(val x: Int, val y: Int)

/**
 * 母题生成回执。
 *
 * @param points 递归生成的格点序列
 * @param type 母题型别
 * @param order 生效阶数；阶数非法回落 [FALLBACK_ORDER]
 * @param invalid true＝请求阶数 ≤0，不是合法递归深度
 * @param open true＝首尾未闭合，母题是一条开口折线而非闭环
 */
data class MotifGrid(
    val points: List<GridPoint>,
    val type: MotifType,
    val order: Int,
    val invalid: Boolean,
    val open: Boolean,
)

/**
 * 纹样母题：四型按阶数递归生成格点。
 *
 * 为什么闭合判定放在生成层而不是渲染层：闭环母题要首尾相接做连续描边，开口母题的
 * 两端要留笔锋；这个区别决定铺贴时要不要接缝补笔，属于母题自身属性，先打标可回查。
 */
object Motif {

    /** 阶数非法时的回落深度，避免递归深度压成 0 而空出整张纹样。 */
    const val FALLBACK_ORDER = 1

    /**
     * 按型别与阶数生成母题；阶数 ≤0 判 invalid 取 1；首尾不重合标 open。
     */
    fun generate(type: MotifType, order: Int): MotifGrid {
        val invalid = order <= 0
        val effective = if (invalid) FALLBACK_ORDER else order
        val points = build(type, effective)
        val closed = points.size >= 2 && points.first() == points.last()
        return MotifGrid(points, type, effective, invalid, open = !closed)
    }

    private fun build(type: MotifType, order: Int): List<GridPoint> = when (type) {
        MotifType.MEANDER -> meander(order)
        MotifType.CLOUD -> cloud(order)
        MotifType.THUNDER -> thunder(order)
        MotifType.WATER -> water(order)
    }

    /** 回纹：方环逐层内收，外环首尾相接成闭环。 */
    private fun meander(order: Int): List<GridPoint> {
        val out = ArrayList<GridPoint>()
        ring(order, 0, 0, out)
        if (out.isNotEmpty() && out.first() != out.last()) out.add(out.first())
        return out
    }

    private fun ring(side: Int, ox: Int, oy: Int, out: MutableList<GridPoint>) {
        if (side <= 0) return
        for (i in 0..side) out.add(GridPoint(ox + i, oy))
        for (i in 1..side) out.add(GridPoint(ox + side, oy + i))
        for (i in side - 1 downTo 0) out.add(GridPoint(ox + i, oy + side))
        for (i in side - 1 downTo 1) out.add(GridPoint(ox, oy + i))
        if (side > 2) ring(side - 2, ox + 1, oy + 1, out)
    }

    /** 云纹：三角弧卷逐阶叠出，末端收回起点成闭环。 */
    private fun cloud(order: Int): List<GridPoint> {
        val out = ArrayList<GridPoint>()
        lobes(order, 0, 0, out)
        if (out.isNotEmpty() && out.first() != out.last()) out.add(out.first())
        return out
    }

    private fun lobes(count: Int, ox: Int, oy: Int, out: MutableList<GridPoint>) {
        if (count <= 0) {
            out.add(GridPoint(ox, oy))
            return
        }
        val width = count * 2
        for (i in 0..width) {
            val dx = i - count
            val height = count - abs(dx)
            out.add(GridPoint(ox + i, oy + height))
        }
        lobes(count - 1, ox + width, oy, out)
    }

    /** 雷纹：折角锯齿逐阶外推，折线两端不相接，天然开口。 */
    private fun thunder(order: Int): List<GridPoint> {
        val out = ArrayList<GridPoint>()
        zigzag(order, 0, 0, out)
        return out
    }

    private fun zigzag(rows: Int, ox: Int, oy: Int, out: MutableList<GridPoint>) {
        if (rows <= 0) {
            out.add(GridPoint(ox, oy))
            return
        }
        for (step in 0 until rows) {
            out.add(GridPoint(ox + step, oy + step))
            out.add(GridPoint(ox + step + 1, oy + step))
        }
        zigzag(rows - 1, ox + rows, oy, out)
    }

    /** 水波纹：横波逐行下排，各行独立起收，整体开口。 */
    private fun water(order: Int): List<GridPoint> {
        val out = ArrayList<GridPoint>()
        waves(order, 0, 0, out)
        return out
    }

    private fun waves(rows: Int, ox: Int, oy: Int, out: MutableList<GridPoint>) {
        if (rows <= 0) return
        val width = rows * 2
        for (i in 0..width) {
            out.add(GridPoint(ox + i, oy + rows + (i % 2)))
        }
        waves(rows - 1, ox, oy + rows + 2, out)
    }
}
