// 切片器：只做 substring 与边界夹紧，不访问网络/时钟，窗口内容原样保留原文大小写
package io.legado.app.core.hitsegment.context

import io.legado.app.core.hitsegment.find.HitRange

object WindowBuilder {

    // radius<0 按 0 处理：负半径无意义，归零后前后文均为空串
    fun build(text: String, range: HitRange, radius: Int): ContextWindow {
        val r = if (radius < 0) 0 else radius
        val len = text.length
        val start = range.start.coerceIn(0, len)   // 边界夹紧：脏区间不越界崩切片
        val end = range.end.coerceIn(start, len)
        val preFrom = (start - r).coerceAtLeast(0)
        val sufTo = (end + r).coerceAtMost(len)
        return ContextWindow(
            range = HitRange(start, end),
            prefix = text.substring(preFrom, start),
            hit = text.substring(start, end),
            suffix = text.substring(end, sufTo)
        )
    }
}
