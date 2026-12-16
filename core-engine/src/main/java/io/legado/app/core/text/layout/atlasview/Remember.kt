package io.legado.app.core.text.layout.atlasview

/**
 * 记忆写入回执：当前记忆表快照与四类标记。
 *
 * @property entries 写入后的记忆表不可变快照（plateId → 视口）。
 * @property invalid store 为 null、图版标识为空或上限 <1，未写入。
 * @property replaced 同一图版已存在旧记录，仅保留最新一条。
 * @property appended 新图版首次入表。
 * @property evicted 触达上限后淘汰了最久未用的图版。
 * @property evictedId 被淘汰图版标识；未淘汰为 null。
 */
data class RememberResult(
    val entries: Map<String, ViewBox>,
    val invalid: Boolean,
    val replaced: Boolean,
    val appended: Boolean,
    val evicted: Boolean,
    val evictedId: String?,
)

/**
 * 记忆读取回执：命中视口与命中标记。
 *
 * @property view 命中标 [hit] 时为记忆视口；未命中为 null（交上层用默认视口，不伪造）。
 * @property hit 表中存在该图版记录。
 */
data class RecallResult(
    val view: ViewBox?,
    val hit: Boolean,
)

/**
 * 图版视口记忆：切回图版时恢复上次平移缩放。同图版只留最新一条；表长按 LRU
 * 淘汰最久未用者，记忆不能无界增长。本件只读写传入的表，不做持久化。
 */
object Remember {

    /** 新建记忆表：访问序 LinkedHashMap，get/put 都会把条目移到最近使用端。 */
    fun newStore(): MutableMap<String, ViewBox> = LinkedHashMap(16, 0.75f, true)

    /**
     * 记入一条图版视口。
     *
     * @param store 记忆表；null 判 [RememberResult.invalid] 返空表。
     * @param plateId 图版标识；空白不入表。
     * @param view 待记忆视口。
     * @param cap 表长上限，默认 50；超限按 LRU 淘汰最久未用者。
     */
    fun remember(
        store: MutableMap<String, ViewBox>?,
        plateId: String,
        view: ViewBox,
        cap: Int = 50,
    ): RememberResult {
        if (store == null || plateId.isBlank() || cap < 1) {
            return RememberResult(
                entries = emptyMap(),
                invalid = true,
                replaced = false,
                appended = false,
                evicted = false,
                evictedId = null,
            )
        }

        val replaced = store.containsKey(plateId)
        store[plateId] = view
        val appended = !replaced

        var evicted = false
        var evictedId: String? = null
        while (store.size > cap) {
            val eldest = store.keys.first()
            store.remove(eldest)
            evicted = true
            evictedId = eldest
        }

        return RememberResult(
            entries = store.toMap(),
            invalid = false,
            replaced = replaced,
            appended = appended,
            evicted = evicted,
            evictedId = evictedId,
        )
    }

    /**
     * 读取一条图版视口：命中标 [RecallResult.hit]；未命中返 null，交上层落默认视口。
     * store 为 null 按未命中处理，不伪造默认视口。
     */
    fun recall(store: MutableMap<String, ViewBox>?, plateId: String): RecallResult {
        if (store == null || plateId.isBlank()) {
            return RecallResult(view = null, hit = false)
        }
        val cached = store[plateId] ?: return RecallResult(view = null, hit = false)
        return RecallResult(view = cached, hit = true)
    }
}
