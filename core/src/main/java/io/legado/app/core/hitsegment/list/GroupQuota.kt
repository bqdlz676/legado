// 配额裁剪：某维度上限 <=0 表示该维度不设上限；双 0 时原样返回，不裁组数也不丢命中
package io.legado.app.core.hitsegment.list

object GroupQuota {

    fun limit(groups: List<HitGroup>, maxGroups: Int, maxHitsPerGroup: Int): List<HitGroup> {
        val groupSlice = if (maxGroups > 0) groups.take(maxGroups) else groups
        return groupSlice.map { g ->
            val hitSlice = if (maxHitsPerGroup > 0) g.hits.take(maxHitsPerGroup) else g.hits
            g.copy(hits = hitSlice)
        }
    }
}
