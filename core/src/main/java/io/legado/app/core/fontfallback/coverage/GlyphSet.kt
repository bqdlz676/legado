package io.legado.app.core.fontfallback.coverage

// 字形集合：纯码点集合模型，contains 只做集合命中判断，不解析字体文件、不读取字体度量。
data class GlyphSet(val codepoints: Set<Int>) {

    // 判断单个码点是否在集合内；入参为 Unicode 码点（Int），不接收代理半值。
    fun contains(cp: Int): Boolean = codepoints.contains(cp)
}
