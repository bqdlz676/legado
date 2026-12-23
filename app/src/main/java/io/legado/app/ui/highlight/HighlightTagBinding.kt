package io.legado.app.ui.highlight

/**
 * 高亮标签与笔记绑定状态机：纯函数、零平台依赖，只做绑定 / 解绑 / 笔记共存裁决与复用冲突回报。
 *
 * 为什么存在：一条高亮可挂多个标签，标签是否允许跨高亮复用、标签与笔记能否共存、解绑后
 * 空集合怎么收口，需要一处可单测的中立规则；本对象不持有可变状态，同一快照 + 同一事件
 * 重复调用得到同一结果（幂等），持久化、UI 提示与着色均由外层接线。
 *
 * 裁决口径：
 *  - 标签名去首尾空白后比对；同一高亮重复绑同一标签 → 幂等，不重复入集；
 *  - 单条高亮标签数超过 [MAX_TAGS_PER_HIGHLIGHT] → 拒绝；
 *  - 标签已挂在别的高亮上 → 标记跨高亮复用冲突并回报清单，不静默允许，既有绑定保持不动；
 *  - 标签与笔记可共存；纯笔记（无标签）合法；标签与笔记同时为空 → 空壳拒绝；
 *  - 解绑后标签集为空且无笔记留存 → 该高亮进入已解绑态；
 *  - 全部输出按高亮 id 字典序稳定排列，结果不依赖 hash 遍历序。
 */
object HighlightTagBinding {

    /**
     * 单条高亮允许挂的标签数上限（兜底：`docs/落文-规格切片/` 各切片与 `docs/落文-规矩总纲.md`
     * 均未单列高亮标签条数上限；取 6，覆盖常用归类量级——重点 / 人物 / 出处 / 伏笔等并列标签，
     * 超出整次绑定拒绝，防止单条高亮标签膨胀拖垮面板平铺与检索过滤）。
     */
    const val MAX_TAGS_PER_HIGHLIGHT = 6

    /** 初始空快照：尚无任何绑定记录。 */
    fun empty(): HighlightTagBindState.Bound = HighlightTagBindState.Bound(emptyList())

    /**
     * 事件分发：按事件类型转到对应纯函数；同一快照 + 同一事件必得同一结果。
     *
     * @param entries 当前绑定记录快照（调用方持有）。
     * @param event 绑定 / 解绑 / 挂笔记 / 摘笔记事件。
     */
    fun apply(
        entries: List<HighlightTagBindRecord>,
        event: HighlightTagBindEvent,
    ): HighlightTagBindState = when (event) {
        is HighlightTagBindEvent.BindTag ->
            bind(entries, event.highlightId, event.tag, event.noteId)
        is HighlightTagBindEvent.UnbindTag ->
            unbindTag(entries, event.highlightId, event.tag)
        is HighlightTagBindEvent.AttachNote ->
            attachNote(entries, event.highlightId, event.noteId)
        is HighlightTagBindEvent.DetachNote ->
            detachNote(entries, event.highlightId)
    }

    /**
     * 绑定标签（可同时挂笔记）：先核空壳与上限，再判复用冲突，最后入集。
     *
     * @param entries 当前记录快照。
     * @param highlightId 目标高亮标识。
     * @param tag 标签名；去空白后为空且无笔记时按空壳拒绝。
     * @param noteId 一并挂的笔记标识；null 表示沿用既有笔记。
     */
    fun bind(
        entries: List<HighlightTagBindRecord>,
        highlightId: String,
        tag: String,
        noteId: String?,
    ): HighlightTagBindState {
        val id = highlightId.trim()
        val tagTrim = tag.trim()
        val noteNorm = noteId?.trim()?.ifBlank { null }

        if (id.isBlank()) {
            return HighlightTagBindState.Rejected(
                TagBindRejectReason.EMPTY_SHELL,
                "高亮标识为空，无法定位绑定"
            )
        }
        if (tagTrim.isBlank() && noteNorm == null) {
            return HighlightTagBindState.Rejected(
                TagBindRejectReason.EMPTY_SHELL,
                "标签与笔记同时为空，空壳记录拒绝"
            )
        }

        val existing = entries.firstOrNull { it.highlightId == id }
        val currentTags = existing?.tags ?: emptySet()

        // 纯笔记绑定：标签为空，只更新笔记，不动标签集。
        if (tagTrim.isBlank()) {
            val merged = upsertRecord(entries, id, currentTags, noteNorm)
            return HighlightTagBindState.Bound(snapshot(merged))
        }

        // 幂等：同一高亮已挂该标签，不重复入集；仅在笔记变更时更新笔记。
        if (tagTrim in currentTags) {
            val merged = upsertRecord(entries, id, currentTags, noteNorm ?: existing?.noteId)
            return HighlightTagBindState.Bound(snapshot(merged))
        }

        if (currentTags.size >= MAX_TAGS_PER_HIGHLIGHT) {
            return HighlightTagBindState.Rejected(
                TagBindRejectReason.TAG_LIMIT_EXCEEDED,
                "标签数 ${currentTags.size} 已达上限 $MAX_TAGS_PER_HIGHLIGHT，拒绝追加「$tagTrim」"
            )
        }

        // 跨高亮复用：标签已挂在别的高亮上 → 冲突并回报清单，快照不动，不静默允许。
        val otherHolders = entries
            .filter { tagTrim in it.tags }
            .map { it.highlightId }
        if (otherHolders.isNotEmpty()) {
            val reuse = TagReuseEntry(tagTrim, (otherHolders + id).sorted())
            return HighlightTagBindState.Conflict(listOf(reuse), snapshot(entries))
        }

        val newTags = (currentTags + tagTrim).sorted().toSet()
        val newNote = noteNorm ?: existing?.noteId
        val merged = upsertRecord(entries, id, newTags, newNote)
        return HighlightTagBindState.Bound(snapshot(merged))
    }

    /**
     * 仅挂标签（不动笔记）：标签名去空白后为空 → [TagBindRejectReason.BLANK_TAG] 拒绝；
     * 其余口径与 [bind] 一致。
     */
    fun addTag(
        entries: List<HighlightTagBindRecord>,
        highlightId: String,
        tag: String,
    ): HighlightTagBindState {
        val id = highlightId.trim()
        if (id.isBlank()) {
            return HighlightTagBindState.Rejected(
                TagBindRejectReason.EMPTY_SHELL,
                "高亮标识为空，无法定位绑定"
            )
        }
        if (tag.trim().isBlank()) {
            return HighlightTagBindState.Rejected(
                TagBindRejectReason.BLANK_TAG,
                "标签名为空白，拒绝挂标签"
            )
        }
        return bind(entries, id, tag, null)
    }

    /**
     * 摘除标签：标签不在集合内时幂等空转；摘后标签集为空且无笔记 → 该高亮进入已解绑态。
     */
    fun unbindTag(
        entries: List<HighlightTagBindRecord>,
        highlightId: String,
        tag: String,
    ): HighlightTagBindState {
        val id = highlightId.trim()
        val tagTrim = tag.trim()
        val existing = entries.firstOrNull { it.highlightId == id }
            ?: return HighlightTagBindState.Bound(snapshot(entries))
        if (tagTrim !in existing.tags) {
            return HighlightTagBindState.Bound(snapshot(entries))
        }

        val remaining = (existing.tags - tagTrim).sorted().toSet()
        return settleRemoval(entries, id, remaining, existing.noteId)
    }

    /**
     * 挂 / 换笔记：不动标签集；无既有记录时落成纯笔记记录；空白笔记标识按空壳拒绝。
     */
    fun attachNote(
        entries: List<HighlightTagBindRecord>,
        highlightId: String,
        noteId: String,
    ): HighlightTagBindState {
        val id = highlightId.trim()
        val noteNorm = noteId.trim().ifBlank { null }
        if (id.isBlank() || noteNorm == null) {
            return HighlightTagBindState.Rejected(
                TagBindRejectReason.EMPTY_SHELL,
                "高亮标识或笔记标识为空，空壳记录拒绝"
            )
        }
        val existing = entries.firstOrNull { it.highlightId == id }
        val merged = upsertRecord(entries, id, existing?.tags ?: emptySet(), noteNorm)
        return HighlightTagBindState.Bound(snapshot(merged))
    }

    /**
     * 摘除笔记：不动标签集；摘后标签与笔记皆空 → 该高亮进入已解绑态。
     */
    fun detachNote(
        entries: List<HighlightTagBindRecord>,
        highlightId: String,
    ): HighlightTagBindState {
        val id = highlightId.trim()
        val existing = entries.firstOrNull { it.highlightId == id }
            ?: return HighlightTagBindState.Bound(snapshot(entries))
        return settleRemoval(entries, id, existing.tags, null)
    }

    /**
     * 解空收口：标签集与笔记皆空则移出记录并进已解绑态；否则保留更新后的记录。
     */
    private fun settleRemoval(
        entries: List<HighlightTagBindRecord>,
        id: String,
        remainingTags: Set<String>,
        noteId: String?,
    ): HighlightTagBindState {
        val kept = entries.filterNot { it.highlightId == id }
        return if (remainingTags.isEmpty() && noteId == null) {
            HighlightTagBindState.Unbound(
                emptyHighlightIds = listOf(id),
                entries = snapshot(kept),
            )
        } else {
            val merged = kept + HighlightTagBindRecord(id, remainingTags, noteId)
            HighlightTagBindState.Bound(snapshot(merged))
        }
    }

    /** upsert 一条记录：同高亮 id 覆盖旧记录，其余原样保留。 */
    private fun upsertRecord(
        entries: List<HighlightTagBindRecord>,
        id: String,
        tags: Set<String>,
        noteId: String?,
    ): List<HighlightTagBindRecord> {
        val kept = entries.filterNot { it.highlightId == id }
        return kept + HighlightTagBindRecord(id, tags.sorted().toSet(), noteId)
    }

    /** 规范化快照：高亮 id 字典序稳定，标签集内字典序稳定，结果不依赖 hash 序。 */
    private fun snapshot(records: List<HighlightTagBindRecord>): List<HighlightTagBindRecord> =
        records
            .sortedBy { it.highlightId }
            .map { it.copy(tags = it.tags.sorted().toSet()) }
}
