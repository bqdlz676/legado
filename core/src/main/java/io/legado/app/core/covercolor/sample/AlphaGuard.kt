package io.legado.app.core.covercolor.sample

/**
 * 透明度守卫：统计可见像素占比，供上层判断书封是否有足够实底可取色。
 * 适用条件：纯 JVM；空数组回 0f；与采样跳过规则一致，alpha==0 计为不可见。
 */
object AlphaGuard {

    /** 返回可见像素占比 0f..1f；空数组回 0f，避免除零。 */
    fun opaqueRatio(pixels: IntArray): Float {
        if (pixels.isEmpty()) return 0f
        var visible = 0
        for (argb in pixels) {
            if ((argb ushr 24) and 0xFF != 0) visible++
        }
        return visible.toFloat() / pixels.size.toFloat()
    }
}
