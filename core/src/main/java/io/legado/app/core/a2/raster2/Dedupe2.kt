package io.legado.app.core.a2.raster2

/**
 * 像素坐标去重与排序辅助件：只做集合口径整理，不回改栅格化内核。
 *
 * 为什么排序键固定 (y, x)：栅格对账常按扫描线逐行比对，行优先字典序与
 * 矩形填充产出顺序一致，便于把两条栅格结果逐点对齐。
 */
object Raster2Dedupe2 {

    /** 去重后按 (行, 列) 字典序升序排序。 */
    fun distinctSorted(pixels: List<Raster2Pixel2>): List<Raster2Pixel2> =
        pixels.distinct().sortedWith(compareBy({ it.y }, { it.x }))

    /** 去重并保留首次出现的先后顺序。 */
    fun distinctPreservingOrder(pixels: List<Raster2Pixel2>): List<Raster2Pixel2> {
        val seen = HashSet<Raster2Pixel2>()
        val out = ArrayList<Raster2Pixel2>()
        for (pixel in pixels) {
            if (seen.add(pixel)) out.add(pixel)
        }
        return out
    }

    /** 两条像素序列是否为同一坐标集合（不计顺序与重复）。 */
    fun sameSet(a: List<Raster2Pixel2>, b: List<Raster2Pixel2>): Boolean =
        a.toSet() == b.toSet()
}
