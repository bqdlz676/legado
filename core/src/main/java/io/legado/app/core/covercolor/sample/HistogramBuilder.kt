package io.legado.app.core.covercolor.sample

/**
 * 直方图构建器：按步长抽取像素，跳过全透明像素后量化入桶。
 * 适用条件：输入为 ARGB IntArray；stride<=0 当 1 处理；不读文件、不依赖图像库。
 */
object HistogramBuilder {

    /** 量化：每通道取高 4 位，压缩为 (r4<<8)|(g4<<4)|b4，相近色并入同一桶。 */
    private fun quantize(argb: Int): Int {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return ((r ushr 4) shl 8) or ((g ushr 4) shl 4) or (b ushr 4)
    }

    /** 构建直方图；alpha==0 的全透明像素不计入；stride<=0 视为步长 1。 */
    fun build(pixels: IntArray, stride: Int): Histogram {
        val step = if (stride <= 0) 1 else stride
        val counts = HashMap<Int, Int>()
        var i = 0
        while (i < pixels.size) {
            val argb = pixels[i]
            if ((argb ushr 24) and 0xFF != 0) {
                val key = quantize(argb)
                counts[key] = (counts[key] ?: 0) + 1
            }
            i += step
        }
        return Histogram(counts)
    }
}
