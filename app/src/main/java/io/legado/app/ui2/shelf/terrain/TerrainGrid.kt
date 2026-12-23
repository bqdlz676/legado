package io.legado.app.ui2.shelf.terrain

/**
 * 书架立体地形网格：列行划分的等距隆起面。
 *
 * 起伏由自写整数 hash + 双线性插值（值噪声）确定性生成，不依赖 [kotlin.random.Random]：
 * 同一 [columns]/[rows]、同一坐标永远得到同一高度，便于缓存、回放与单测对照。
 *
 * @property columns 列数，必须 > 0。
 * @property rows 行数，必须 > 0。
 */
class TerrainGrid(val columns: Int, val rows: Int) {

    init {
        require(columns > 0 && rows > 0) { "terrain grid dimensions must be positive" }
    }

    /**
     * 取 (col, row) 处隆起高度，返回 0f..1f。
     *
     * 越界列行夹回边界（不抛异常、不留空）；[relief] 夹到 0f..1f，对应
     * `SkinMaterial.terrainRelief`：0f 时整面全平，1f 时隆起幅度最大。
     */
    fun heightAt(col: Int, row: Int, relief: Float): Float {
        val c = col.coerceIn(0, columns - 1)
        val r = row.coerceIn(0, rows - 1)
        val reliefSafe = relief.coerceIn(0f, 1f)
        if (reliefSafe == 0f) return 0f
        val noise = valueNoise(c + CELL_CENTER, r + CELL_CENTER)
        return (noise * reliefSafe).coerceIn(0f, 1f)
    }

    /** 供绘制层逐格采样一整行：长度恒为 [columns]，逐列值与 [heightAt] 一致。 */
    fun sampleRow(row: Int, relief: Float): FloatArray =
        FloatArray(columns) { c -> heightAt(c, row, relief) }

    /** 单 octave 值噪声：四点 hash 双线性插值，smoothstep 缓和过渡。 */
    private fun valueNoise(x: Float, y: Float): Float {
        val x0 = x.toInt()
        val y0 = y.toInt()
        val fx = smooth(x - x0)
        val fy = smooth(y - y0)
        val v00 = hash(x0, y0)
        val v10 = hash(x0 + 1, y0)
        val v01 = hash(x0, y0 + 1)
        val v11 = hash(x0 + 1, y0 + 1)
        val top = lerp(v00, v10, fx)
        val bottom = lerp(v01, v11, fx)
        return lerp(top, bottom, fy)
    }

    /** 确定性整数 hash：乘法折叠 + 两次异或移位，输出 0f..1f，禁调 Random。 */
    private fun hash(x: Int, y: Int): Float {
        var h = (x.toLong() * HASH_A + y.toLong() * HASH_B) and MASK
        h = h xor (h ushr 13)
        h = (h * HASH_C) and MASK
        h = h xor (h ushr 16)
        return h / MASK.toFloat()
    }

    private fun smooth(t: Float): Float = t * t * (3f - 2f * t)

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private companion object {
        const val CELL_CENTER = 0.5f
        const val HASH_A = 374761393L
        const val HASH_B = 668265263L
        const val HASH_C = 1274126177L
        const val MASK = 0x7fffffffL
    }
}
