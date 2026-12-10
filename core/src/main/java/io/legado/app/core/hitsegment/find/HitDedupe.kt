// 去重器：多源合并后同一区间可能重复出现，只保留首个出现位置以维持原始顺序
package io.legado.app.core.hitsegment.find

object HitDedupe {

    fun unique(ranges: List<HitRange>): List<HitRange> {
        val seen = HashSet<HitRange>()
        val out = ArrayList<HitRange>()
        for (r in ranges) {
            if (seen.add(r)) out.add(r) // add 成功即首次出现，按原列表顺序保留
        }
        return out
    }
}
