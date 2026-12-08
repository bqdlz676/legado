package io.legado.app.core.headinglevel.style

// 标题上留白：按层级深度给纵向间距，浅层级留白更大以拉开书章节奏；数值恒非负，防止负间距挤压正文
object HeadingSpacing {

    // above：层级越浅（level 越小）上留白越大；未匹配分支走末档，结果兜底 >=0
    fun above(style: HeadingStyle): Int {
        val spacing = when (style.level) {
            1 -> 24
            2 -> 16
            3 -> 10
            else -> 6 // 4 及任何越界层级走末档，避免未匹配分支抛异常
        }
        return spacing.coerceAtLeast(0)
    }
}
