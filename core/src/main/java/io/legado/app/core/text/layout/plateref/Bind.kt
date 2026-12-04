package io.legado.app.core.text.layout.plateref

/**
 * 一条正文 ↔ 图版绑定。
 *
 * @property ref 正文引用；始终保留，悬空也不静默丢。
 * @property plate 命中的图版；null 即 [dangling]——指向不存在的 plateId。
 * @property dangling 引用指向的图版不在有效图版表内。
 * @property duplicate 同一引用重复绑定同一图版（第二次及以后记 duplicate）。
 */
data class Binding(
    val ref: Ref,
    val plate: Plate?,
    val dangling: Boolean,
    val duplicate: Boolean,
)

/**
 * 双向绑定结果：有序绑定表 + 无引用图版清单。
 *
 * @property bindings 绑定表，按 (章序, 字偏移, plateId) 稳定升序输出。
 * @property orphanPlates 没有任何引用指向的有效图版；地图成孤岛要留给上层提示。
 */
data class BindResult(
    val bindings: List<Binding>,
    val orphanPlates: List<Plate>,
)

/**
 * 引用与图版双向绑定：只算对应关系与标记，不画版、不查数据、不联网。
 *
 * 为什么悬空不丢：引用指向的图版缺失多为数据缺口，静默删掉读者点了无反应；
 * 留 [Binding.dangling] 由上层在正文上标「图版待补」，缺口可回查。
 */
object Bind {

    /**
     * 双向绑定。
     *
     * 有效图版才入索引：[Plate.invalid] 的图版落不到版面，不参与对应；
     * 引用无论好坏都进绑定表，坏坐标与悬空分别由标记暴露给上层。
     */
    fun bind(refs: List<Ref>, plates: List<Plate>): BindResult {
        val validPlates = plates.filterNot { it.invalid }
        val byId = validPlates.associateBy { it.plateId }

        val seen = HashSet<String>()
        val bound = ArrayList<Binding>()
        val touchedIds = HashSet<String>()

        for (ref in refs) {
            val plate = byId[ref.plateId]
            val dangling = plate == null
            val key = "${ref.plateId}#${ref.chapterIndex}:${ref.charOffset}:${ref.spanLen}"
            val duplicate = seen.contains(key)
            seen.add(key)
            if (!dangling) touchedIds.add(ref.plateId)
            bound.add(Binding(ref, plate, dangling, duplicate))
        }

        // 排序键含 plateId 兜底：同章同偏移多条引用时输出仍稳定，不依赖输入次序。
        val ordered = bound.sortedWith(
            compareBy(
                { it.ref.chapterIndex },
                { it.ref.charOffset },
                { it.ref.plateId },
            ),
        )

        val orphans = validPlates.filterNot { it.plateId in touchedIds }
        return BindResult(ordered, orphans)
    }
}
