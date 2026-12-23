package io.legado.app.core.bookmark.batch.recolor

/**
 * 批量改色准入归类：把选择项逐条判成「有效改色 / 同色跳过 / 各类跳过留痕」。
 *
 * 为什么独立成件：归类规则是改色口径的闸口，单列后可单独反例测试
 * （空 id、重复、查无、同色），门面件只做装配，不掺分支细节。
 */
internal object RecolorValidator {

    /** 归类中间产物：有效项、同色未写计数、跳过留痕；不对外暴露。 */
    internal data class Validation(
        val valid: List<RecolorBookmark>,
        val unchanged: Int,
        val skipped: List<RecolorSkipped>,
    )

    /**
     * 逐条归类选择项。
     *
     * 分支顺序：空 id 闸 → 重复闸 → 查无闸 → 同色闸 → 归有效；
     * 顺序固定是因为原因互斥，先命中的原因优先留痕，避免一条项记两条原因。
     *
     * @param bookmarks 快照清单；按 id 建索引，重复快照 id 只认首次（防御性兜底）。
     * @param selectedIds 本次选中的 id 列表；允许重复、允许空白。
     * @param targetColor 批量目标色；与当前色相同的项不产生写值。
     */
    fun validate(
        bookmarks: List<RecolorBookmark>,
        selectedIds: List<String>,
        targetColor: Int,
    ): Validation {
        val index = linkedMapOf<String, RecolorBookmark>()
        // 快照重复 id 防御：后到的不覆盖先到的，避免索引口径随输入序漂移。
        bookmarks.forEach { b -> if (b.id.isNotBlank() && b.id !in index) index[b.id] = b }

        val valid = mutableListOf<RecolorBookmark>()
        val skipped = mutableListOf<RecolorSkipped>()
        val seen = mutableSetOf<String>()
        var unchanged = 0

        selectedIds.forEachIndexed { slot, rawId ->
            val id = rawId.trim()
            val locator = id.ifBlank { "sel#${slot + 1}" }
            when {
                id.isBlank() -> skipped += RecolorSkipped(
                    id = locator,
                    reason = RecolorSkipReason.BLANK_ID,
                    detail = "选择 id 为空串，身份不存在，未计入改色。",
                )
                id in seen -> skipped += RecolorSkipped(
                    id = id,
                    reason = RecolorSkipReason.DUPLICATE_SELECTION,
                    detail = "重复选中：首次条目已归类，本条跳过，计数不翻倍。",
                )
                else -> {
                    seen += id
                    val hit = index[id]
                    when {
                        hit == null -> skipped += RecolorSkipped(
                            id = id,
                            reason = RecolorSkipReason.NOT_FOUND,
                            detail = "快照查无此 id：越界或已被外部删除，剔除并留痕。",
                        )
                        hit.color == targetColor -> {
                            unchanged += 1
                            skipped += RecolorSkipped(
                                id = id,
                                reason = RecolorSkipReason.ALREADY_SAME_COLOR,
                                detail = "当前色已是目标色 $targetColor，无写值必要，跳过不写。",
                            )
                        }
                        else -> valid += hit
                    }
                }
            }
        }
        return Validation(valid = valid, unchanged = unchanged, skipped = skipped)
    }
}
