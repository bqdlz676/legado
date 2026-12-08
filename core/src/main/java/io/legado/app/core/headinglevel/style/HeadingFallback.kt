package io.legado.app.core.headinglevel.style

// 样式兜底：空样式表直接补一条一级默认样式，保证任何渲染入口都拿得到非空列表，不留空白态
object HeadingFallback {

    // ensure：list 非空原样返回；空表回 level=1 默认一条，与样式表一档预设对齐
    fun ensure(list: List<HeadingStyle>): List<HeadingStyle> {
        if (list.isNotEmpty()) return list
        return listOf(
            HeadingStyle(level = 1, sizeRatio = 1.30f, letterSpacing = 0.06f, divider = true)
        )
    }
}
