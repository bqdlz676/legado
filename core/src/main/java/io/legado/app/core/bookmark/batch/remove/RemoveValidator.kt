package io.legado.app.core.bookmark.batch.remove

/**
 * 批量删除准入归类：把选择项逐条判成「有效删除 / 各类跳过留痕」。
 *
 * 为什么独立成件：越界 id 剔除与重复 / 空白闸口是删除口径的防线，
 * 单列后可单独反例测试，门面件只做装配。
 */
internal object RemoveValidator {

    /** 归类中间产物：有效项、跳过留痕；不对外暴露。 */
    internal data class Validation(
        val valid: List<RemoveBookmark>,
        val skipped: List<RemoveSkipped>,
    )

    /**
     * 逐条归类选择项。
     *
     * 分支顺序：空 id 闸 → 重复闸 → 查无闸 → 归有效；原因互斥，先命中优先留痕。
     *
     * @param bookmarks 快照清单；按 id 建索引，重复快照 id 只认首次（防御性兜底）。
     * @param selectedIds 本次选中的 id 列表；允许重复、允许空白。
     */
    fun validate(
        bookmarks: List<RemoveBookmark>,
        selectedIds: List<String>,
    ): Validation {
        val index = linkedMapOf<String, RemoveBookmark>()
        // 快照重复 id 防御：后到不覆盖先到，索引口径不随输入序漂移。
        bookmarks.forEach { b -> if (b.id.isNotBlank() && b.id !in index) index[b.id] = b }

        val valid = mutableListOf<RemoveBookmark>()
        val skipped = mutableListOf<RemoveSkipped>()
        val seen = mutableSetOf<String>()

        selectedIds.forEachIndexed { slot, rawId ->
            val id = rawId.trim()
            val locator = id.ifBlank { "sel#${slot + 1}" }
            when {
                id.isBlank() -> skipped += RemoveSkipped(
                    id = locator,
                    reason = RemoveSkipReason.BLANK_ID,
                    detail = "选择 id 为空串，身份不存在，未计入删除。",
                )
                id in seen -> skipped += RemoveSkipped(
                    id = id,
                    reason = RemoveSkipReason.DUPLICATE_SELECTION,
                    detail = "重复选中：首次条目已归类，本条跳过，删除计数不翻倍。",
                )
                else -> {
                    seen += id
                    val hit = index[id]
                    if (hit == null) {
                        skipped += RemoveSkipped(
                            id = id,
                            reason = RemoveSkipReason.NOT_FOUND,
                            detail = "快照查无此 id：越界或已被外部删除，剔除并留痕。",
                        )
                    } else {
                        valid += hit
                    }
                }
            }
        }
        return Validation(valid = valid, skipped = skipped)
    }
}
