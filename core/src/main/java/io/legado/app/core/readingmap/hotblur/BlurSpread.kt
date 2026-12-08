package io.legado.app.core.readingmap.hotblur

/**
 * 邻格加权扩散内核：把每格强度按三抽头核摊到左 / 中 / 右；边界收缩，不绕边、不补零外扩。
 *
 * 〔口径〕
 * 1. 对每格取自身与左右现存格；缺邻格时把该抽头系数从核里剔除，剩余系数重新归一
 *    （边界收缩），不把缺邻格当 0 平摊——避免靠边格被恒压暗一档；
 * 2. 纵向不扩散：同 row 内只沿 col 三抽头，跨行强度互不混叠；
 * 3. 输入负值 / 非有限值按 0 入扩散，避免 NaN 沿邻格蔓延；
 * 4. 同格重复输入取较大值（打平保留首现，保证确定性）；
 * 5. 纯函数：同一份输入两次扩散逐格一致；不读时钟、不持可变状态。
 */
object BlurSpread {

    /**
     * 扩散入口。
     *
     * 为什么收口在本入口：待扩散采样与扩散核只由上层注入，本入口不就地改写；摊薄只随
     * 本入口推进，同输入重复扩散结论一致。
     *
     * @param cols 网格列数；越界列下标由本件忽略
     * @param rows 网格行数
     * @param samples 待扩散格
     * @param kernel 扩散核；不传取 [BlurKernel.DEFAULT]
     */
    fun spread(
        cols: Int,
        rows: Int,
        samples: List<BlurSample>,
        kernel: BlurKernel = BlurKernel.DEFAULT,
    ): BlurGrid {
        require(cols >= 1 && rows >= 1) { "网格尺寸须 ≥1" }

        val byKey = LinkedHashMap<Pair<Int, Int>, Double>()
        for (s in samples) {
            val v = sanitize(s.value)
            if (s.col < 0 || s.col >= cols || s.row < 0 || s.row >= rows) continue
            val prev = byKey[s.col to s.row]
            if (prev == null || v > prev) byKey[s.col to s.row] = v
        }

        val weights = kernel.weights
        val result = ArrayList<BlurCell>()
        for ((key, _) in byKey) {
            val (col, row) = key
            val neighborCols = listOf(col - 1, col, col + 1)
            var acc = 0.0
            var usedWeight = 0.0
            for (k in 0..2) {
                val nc = neighborCols[k]
                if (nc < 0 || nc >= cols) continue   // 边界收缩：缺邻格剔除该抽头，不绕边
                val here = byKey[nc to row] ?: 0.0
                acc += here * weights[k]
                usedWeight += weights[k]
            }
            val normalized = if (usedWeight > 0.0) acc / usedWeight else 0.0
            result += BlurCell(col, row, normalized)
        }
        return BlurGrid(cols, rows, result)
    }

    /** 负值 / 非有限值统一按 0：脏值不进扩散链。 */
    private fun sanitize(v: Double): Double = if (v.isFinite() && v > 0.0) v else 0.0
}
