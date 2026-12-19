package io.legado.app.ui.map.sandbox

import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * 沙盘 Canvas 绘制热循环的预分配暂存器（单线程绘制线程内顺序复用，不跨帧/跨线程共享）。
 *
 * 为什么需要：地形 pass 每帧逐顶点投影、逐三角排序、逐三角建 Path；叠加/河流/等高线 pass
 * 每帧构造投影结果 data class、局部坐标 Pair、Offset 列表与 Path/Stroke——这些全部是
 * 稳态每帧固定垃圾。本类把可复用缓冲收口到一处，Screen 用 remember 持有一份传进各 pass；
 * 只增不减（容量随最大网格/三角数扩容一次），稳态 draw 不再因这些点产生新对象。
 *
 * 不持有任何 Compose 状态，不改变任何绘制结果语义，仅承载标量数组与一个可 reset 的 Path。
 */
internal class SandboxRenderScratch {

    /** 单点投影结果载体（projectInto 覆写）。 */
    val projBuf = ProjectedPointBuf()

    /** 局部 km 写入缓冲：[0]=eastKm，[1]=northKm。 */
    val localKm = DoubleArray(2)

    /** 方向单位向量写入缓冲：[0]=x，[1]=y。 */
    val dirBuf = FloatArray(2)

    /** 墨粒采样输出缓冲：[0]=alpha，[1]=radiusScale，[2]=jitter。 */
    val inkSample = FloatArray(3)

    /** 等高线双线性高程回传 out（避免每帧/每段装箱）。 */
    val contourUp = DoubleArray(2)

    /** 等高线线段两端投影载体（原 projectContourPoint 每端返回 data class）。 */
    val contourBufA = ProjectedPointBuf()
    val contourBufB = ProjectedPointBuf()

    /** 复用的路径实例；每次使用前 reset()。 */
    val path = Path()

    /** 河流线宽随河道谷宽逐条变化：同宽复用同一个 Stroke，变宽才重建。 */
    private var lastStrokeWidth: Float = Float.NaN
    private var lastStroke: Stroke? = null

    fun strokeOf(width: Float): Stroke {
        if (lastStroke == null || width != lastStrokeWidth) {
            lastStrokeWidth = width
            lastStroke = Stroke(width = width, join = StrokeJoin.Round)
        }
        return lastStroke!!
    }

    // ── 地形 pass：顶点投影数组 + 三角深度/顺序数组 ──
    var px = FloatArray(0)
        private set
    var py = FloatArray(0)
        private set
    var depth = DoubleArray(0)
        private set
    var order = IntArray(0)
        private set
    var triDepth = DoubleArray(0)
        private set

    /** 按本帧顶点数/三角数确保容量（只扩不缩，稳态零分配）。 */
    fun ensureTerrain(vertexCount: Int, triangleCount: Int) {
        if (px.size < vertexCount) {
            px = FloatArray(vertexCount)
            py = FloatArray(vertexCount)
            depth = DoubleArray(vertexCount)
        }
        if (order.size < triangleCount) {
            order = IntArray(triangleCount)
            triDepth = DoubleArray(triangleCount)
        }
    }

    /**
     * 按 triDepth 升序重排 order[0 until count]（画家算法远先近后）。
     * 手写原始类型快排（三数取中 pivot + 小区间插入排序）：不走 Comparator 装箱。
     */
    fun sortTriOrder(count: Int) {
        if (count <= 1) return
        quickSort(order, triDepth, 0, count - 1)
    }

    private fun quickSort(idx: IntArray, key: DoubleArray, loIn: Int, hiIn: Int) {
        var lo = loIn
        var hi = hiIn
        while (lo < hi) {
            if (hi - lo < 16) {
                // 小段插入排序：原始类型、无递归开销
                for (i in lo + 1..hi) {
                    val k = idx[i]
                    val kv = key[k]
                    var j = i - 1
                    while (j >= lo && key[idx[j]] > kv) {
                        idx[j + 1] = idx[j]
                        j--
                    }
                    idx[j + 1] = k
                }
                return
            }
            val mid = (lo + hi) ushr 1
            // 三数取中把中位数放 hi 作 pivot，降低已排序输入退化风险
            if (key[idx[mid]] < key[idx[lo]]) swap(idx, mid, lo)
            if (key[idx[hi]] < key[idx[lo]]) swap(idx, hi, lo)
            if (key[idx[mid]] < key[idx[hi]]) swap(idx, mid, hi)
            val pivot = key[idx[hi]]
            var i = lo
            var j = hi - 1
            while (true) {
                while (i <= j && key[idx[i]] < pivot) i++
                while (i <= j && j >= lo && key[idx[j]] > pivot) j--
                if (i >= j) break
                swap(idx, i, j)
                i++
                j--
            }
            swap(idx, i, hi)
            // 先递归短边，长边留循环，栈深 O(log n)
            if (i - lo < hi - i) {
                quickSort(idx, key, lo, i - 1)
                lo = i + 1
            } else {
                quickSort(idx, key, i + 1, hi)
                hi = i - 1
            }
        }
    }

    private fun swap(a: IntArray, i: Int, j: Int) {
        val t = a[i]
        a[i] = a[j]
        a[j] = t
    }
}