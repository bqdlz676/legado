package io.legado.app.core.text.layout.bookmark

/**
 * 增改回执：一次 [Upsert.upsert] 后书签表的归宿与标记。
 *
 * @property list 增改后的书签表（保持入册顺序）。
 * @property added 新位置追加一条。
 * @property merged 同章同偏移已存在，只更新标题。
 * @property evicted 超上限被淘汰的最早书签（按入册先后从头部丢）。
 * @property invalid 章序 <0，未入表。
 * @property assumed 上限 ≤0，回落默认 [Upsert.DEFAULT_CAP]。
 * @property effectiveCap 本次实际生效的上限。
 */
data class UpsertResult(
    val list: List<Mark>,
    val added: Boolean,
    val merged: Boolean,
    val evicted: List<Mark>,
    val invalid: Boolean,
    val assumed: Boolean,
    val effectiveCap: Int,
)

/**
 * 书签增改：同章同偏移已存在只换标题，不存在追加；超上限丢最早。
 *
 * 为什么同位置必须合并：同一位置点两次若留两条，列表里看着像重复 bug，改名、
 * 删除都只能命中其一；身份与创建序号沿用旧条，新标题覆盖旧标题。
 */
object Upsert {

    /** 默认书签上限；cap ≤0 时回落此值。 */
    const val DEFAULT_CAP: Int = 200

    /**
     * @param list 既有书签表；原样读取，返回新表。
     * @param mark 待入书签；[Mark.invalid] 跳过。
     * @param cap 书签上限；≤0 回落 [DEFAULT_CAP] 并标 [UpsertResult.assumed]。
     * @param stats 可选记账。
     */
    fun upsert(
        list: List<Mark>,
        mark: Mark,
        cap: Int = DEFAULT_CAP,
        stats: BookmarkStats? = null,
    ): UpsertResult {
        val effectiveCap = if (cap <= 0) DEFAULT_CAP else cap
        val capAssumed = cap <= 0
        if (capAssumed) stats?.recordAssumed()

        if (mark.invalid) {
            stats?.recordInvalid()
            stats?.sample(list)
            return UpsertResult(
                list = list.toList(),
                added = false,
                merged = false,
                evicted = emptyList(),
                invalid = true,
                assumed = capAssumed,
                effectiveCap = effectiveCap,
            )
        }

        val next = list.toMutableList()
        val hit = next.indexOfFirst {
            it.chapterIndex == mark.chapterIndex && it.charOffset == mark.charOffset
        }

        if (hit >= 0) {
            // 同位置两条等于重复劳动：只换标题，身份、偏移、创建序号沿用旧条。
            val old = next[hit]
            next[hit] = old.copy(title = mark.title)
            stats?.recordMerged()
            stats?.recordMark(mark)
            stats?.sample(next)
            return UpsertResult(
                list = next.toList(),
                added = false,
                merged = true,
                evicted = emptyList(),
                invalid = false,
                assumed = capAssumed,
                effectiveCap = effectiveCap,
            )
        }

        next += mark
        stats?.recordAdded()
        stats?.recordMark(mark)

        val evicted = mutableListOf<Mark>()
        while (next.size > effectiveCap) {
            // 最早入册者先淘汰；入册顺序即列表头部。
            evicted += next.removeAt(0)
        }
        if (evicted.isNotEmpty()) stats?.recordEvicted(evicted.size)

        stats?.sample(next)
        return UpsertResult(
            list = next.toList(),
            added = true,
            merged = false,
            evicted = evicted.toList(),
            invalid = false,
            assumed = capAssumed,
            effectiveCap = effectiveCap,
        )
    }
}
