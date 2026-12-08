// 省略号守卫：仅当命中未贴文本首尾时才在对应侧补省略号，避免首尾也出现假截断
package io.legado.app.core.hitsegment.context

object WindowGuard {

    fun ellipsis(w: ContextWindow, textLength: Int): ContextWindow {
        val head = w.range.start > 0              // 不在首部 → 前文确有截断，加前省略号
        val tail = w.range.end < textLength      // 不在尾部 → 后文确有截断，加后省略号
        val prefix = if (head) "…" + w.prefix else w.prefix
        val suffix = if (tail) w.suffix + "…" else w.suffix
        return w.copy(prefix = prefix, suffix = suffix)
    }
}
