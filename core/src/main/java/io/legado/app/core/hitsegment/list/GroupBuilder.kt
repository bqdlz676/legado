// 组装器：丢弃空命中章节，空章节不出现在结果里，保持传入顺序便于回溯来源
package io.legado.app.core.hitsegment.list

import io.legado.app.core.hitsegment.context.ContextWindow

object GroupBuilder {

    fun group(pairs: List<Pair<String, List<ContextWindow>>>): List<HitGroup> {
        val out = ArrayList<HitGroup>()
        for ((title, hits) in pairs) {
            if (hits.isNotEmpty()) out.add(HitGroup(title, hits)) // 空 hits 直接丢弃
        }
        return out
    }
}
