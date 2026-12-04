package io.legado.app.core.text.layout.terrain

import kotlin.math.sqrt

/**
 * 格点法线（单位三维向量，x 沿列、y 沿行、z 向上）。
 *
 * @property missing 邻域四向全为缺失值，法线退化为垂直向上，未由真实高程导出。
 * @property clamped 传入 cellPx ≤0，已钳到 1 参与差分。
 */
data class NormalResult(
    val nx: Double,
    val ny: Double,
    val nz: Double,
    val missing: Boolean,
    val clamped: Boolean,
)

/**
 * 高度场法线估算：中心差分取四邻高差，再归一化为三维单位向量。
 *
 * 〔差分口径〕∂h/∂x = (h(c+1,r) − h(c−1,r)) / (2·cellPx)，y 向同理；
 * 高度场 z = h(x,y) 的法线取 (−∂h/∂x, −∂h/∂y, 1)，再归一化。
 * 〔缺失口径〕四邻全部缺失才判 [NormalResult.missing] 并返 (0,0,1)；
 * 部分邻域缺失时按 heightAt 的 0 兜底参与差分，不中途抛空。
 */
object Normal {

    /** 估算 (c, r) 处法线；[rawCellPx] ≤0 钳到 1 并标 clamped。 */
    fun normalAt(field: HeightField, c: Int, r: Int, rawCellPx: Int): NormalResult {
        val clamped = rawCellPx <= 0
        val cellPx = if (clamped) 1 else rawCellPx
        if (field.invalid) return up(missing = true, clamped)

        val left = field.heightAt(c - 1, r)
        val right = field.heightAt(c + 1, r)
        val top = field.heightAt(c, r - 1)
        val bottom = field.heightAt(c, r + 1)

        if (left.missing && right.missing && top.missing && bottom.missing) {
            return up(missing = true, clamped)
        }

        val dx = (right.height - left.height).toDouble() / (2.0 * cellPx)
        val dy = (bottom.height - top.height).toDouble() / (2.0 * cellPx)
        var nx = -dx
        var ny = -dy
        var nz = 1.0
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        nx /= len
        ny /= len
        nz /= len
        return NormalResult(nx, ny, nz, missing = false, clamped)
    }

    /** 垂直向上单位向量；missing 标给「无真实邻域可导」的兜底结果。 */
    private fun up(missing: Boolean, clamped: Boolean) =
        NormalResult(0.0, 0.0, 1.0, missing = missing, clamped = clamped)
}
