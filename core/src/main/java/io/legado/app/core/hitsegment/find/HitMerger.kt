// 合并器：把邻近零散命中收成一段，降低结果碎片化；假定输入区间按 start 升序
package io.legado.app.core.hitsegment.find

object HitMerger {

    // joinGap<0 按 0 处理：负间隙无业务含义，归零后只合并真正相邻或交叠的区间
    fun merge(ranges: List<HitRange>, joinGap: Int): List<HitRange> {
        val gap = if (joinGap < 0) 0 else joinGap
        if (ranges.isEmpty()) return emptyList()
        val out = ArrayList<HitRange>()
        var cur = ranges[0]
        for (i in 1 until ranges.size) {
            val next = ranges[i]
            // 间隙 = 下一区间起点 - 当前终点；<= gap 即判为可合并的相邻段
            if (next.start - cur.end <= gap) {
                cur = HitRange(cur.start, maxOf(cur.end, next.end))
            } else {
                out.add(cur)
                cur = next
            }
        }
        out.add(cur)
        return out
    }
}
