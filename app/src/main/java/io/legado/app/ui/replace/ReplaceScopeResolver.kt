package io.legado.app.ui.replace

/**
 * 生效范围解析纯函数：成员归一、重复检出、上限判定、命中判断与事件迁移（无状态、零平台依赖）。
 *
 * 为什么存在：把「范围模型 + 当前书 id → 校验结论」与「已生效状态 + 书目目标 → 是否命中」从
 * ViewModel / 适配器抽成中立纯函数——同一输入两次调用结论逐字段一致（幂等）；不联网、不读时钟、
 * 不持有可变状态、不回写入参；成员清单按字典序稳定输出，结论不依赖哈希遍历序或输入偶然次序。
 *
 * 判定口径：
 *  - [ScopeType.ALL_BOOKS]：不限成员，直接落 [ReplaceScopeState.Unrestricted]；
 *  - [ScopeType.BOOK_LIST] / [ScopeType.CATEGORY]：成员先归一（去首尾空白、忽略大小写），
 *    归一后为空 → [ScopeRejectReason.EMPTY_MEMBER_SET]；归一后出现同名 →
 *    [ScopeRejectReason.DUPLICATE_MEMBER]，重复名逐条列出；成员条数超
 *    [ReplaceScopeLimits.MAX_MEMBERS] → [ScopeRejectReason.MEMBER_OVER_LIMIT]；
 *    通过则落 [ReplaceScopeState.Active]，成员去重后按字典序升序；
 *  - [ScopeType.CURRENT_BOOK]：当前书 id 为空白 → [ScopeRejectReason.CURRENT_BOOK_ID_MISSING]；
 *    否则按归一后的 id 落 [ReplaceScopeState.Active]；
 *  - 命中判断：全部类型恒命中；书单 / 分类按成员集与目标所属书单 / 分类名归一后求交；
 *    当前书按归一后 id 全等判定；拒绝态一律不命中。
 */
object ReplaceScopeResolver {

    /**
     * 解析入口：纯函数，校验范围模型并输出生效 / 不限 / 拒绝终端态；不修改入参模型。
     *
     * @param model 范围选择模型（只读）
     * @param currentBookId 当前书身份键，可空；仅当前书范围需要
     * @return 已生效 / 不限即全部 / 带原因码的拒绝态之一
     */
    fun resolve(
        model: ReplaceScopeModel,
        currentBookId: String?,
    ): ReplaceScopeState = when (model.type) {
        ScopeType.ALL_BOOKS -> ReplaceScopeState.Unrestricted

        ScopeType.CURRENT_BOOK -> resolveCurrentBook(currentBookId)

        ScopeType.BOOK_LIST, ScopeType.CATEGORY -> resolveMembers(model.type, model.members)
    }

    /**
     * 命中判断：已生效状态对书目目标是否生效；拒绝态与未通过校验的范围一律不命中。
     *
     * @param state 解析终端态（只读）
     * @param target 待判书目目标（只读）
     * @return `true` 表示规则对该书生效；`false` 表示不生效或状态已拒绝
     */
    fun applies(
        state: ReplaceScopeState,
        target: BookScopeTarget,
    ): Boolean = when (state) {
        ReplaceScopeState.Unrestricted -> true

        is ReplaceScopeState.Rejected -> false

        is ReplaceScopeState.Active -> when (state.type) {
            ScopeType.ALL_BOOKS -> true

            ScopeType.CURRENT_BOOK -> state.members.firstOrNull() == normalize(target.bookId)

            ScopeType.BOOK_LIST -> intersects(target.bookListNames, state.members)

            ScopeType.CATEGORY -> intersects(target.categoryNames, state.members)
        }
    }

    /**
     * 事件迁移：纯函数；提交事件当场解析，重置事件回到空成员集基线拒绝态，不保留上一批选择。
     *
     * @param state 当前状态（只读，不被修改）
     * @param event 待处理事件
     * @return 迁移后的状态
     */
    fun reduce(
        state: ReplaceScopeState,
        event: ReplaceScopeEvent,
    ): ReplaceScopeState = when (event) {
        is ReplaceScopeEvent.ScopeSubmitted -> resolve(event.model, event.currentBookId)

        ReplaceScopeEvent.Reset -> ReplaceScopeState.Rejected(
            reason = ScopeRejectReason.EMPTY_MEMBER_SET,
            message = "已重置，无待判生效范围",
            receivedCount = 0,
            limit = ReplaceScopeLimits.MAX_MEMBERS,
            duplicates = emptyList(),
        )
    }

    /** 当前书分支：缺空白 id 显式拒绝；通过则成员仅含归一后的当前书 id。 */
    private fun resolveCurrentBook(
        currentBookId: String?,
    ): ReplaceScopeState {
        val bookId = normalize(currentBookId.orEmpty())
        if (bookId.isEmpty()) {
            return ReplaceScopeState.Rejected(
                reason = ScopeRejectReason.CURRENT_BOOK_ID_MISSING,
                message = "当前书范围缺当前书 id，无法判定只对哪本书生效",
                receivedCount = 0,
                limit = 0,
                duplicates = emptyList(),
            )
        }
        return ReplaceScopeState.Active(
            type = ScopeType.CURRENT_BOOK,
            memberCount = 1,
            members = listOf(bookId),
        )
    }

    /** 书单 / 分类分支：空集 → 重复 → 超上限依次显式拒绝，通过后输出去重升序成员清单。 */
    private fun resolveMembers(
        type: ScopeType,
        rawMembers: List<String>,
    ): ReplaceScopeState {
        val normalized = rawMembers.mapNotNull { member ->
            normalize(member).takeIf { it.isNotEmpty() }
        }

        if (normalized.isEmpty()) {
            return ReplaceScopeState.Rejected(
                reason = ScopeRejectReason.EMPTY_MEMBER_SET,
                message = "成员集为空：书单 / 分类范围剥去首尾空白后没有有效成员",
                receivedCount = rawMembers.size,
                limit = ReplaceScopeLimits.MAX_MEMBERS,
                duplicates = emptyList(),
            )
        }

        val duplicates = normalized
            .groupingBy { it }
            .eachCount()
            .filter { entry -> entry.value > 1 }
            .keys
            .sorted()
        if (duplicates.isNotEmpty()) {
            return ReplaceScopeState.Rejected(
                reason = ScopeRejectReason.DUPLICATE_MEMBER,
                message = "成员重复：${duplicates.size} 个成员名出现多次，须去重后再提交",
                receivedCount = normalized.size,
                limit = ReplaceScopeLimits.MAX_MEMBERS,
                duplicates = duplicates,
            )
        }

        if (normalized.size > ReplaceScopeLimits.MAX_MEMBERS) {
            return ReplaceScopeState.Rejected(
                reason = ScopeRejectReason.MEMBER_OVER_LIMIT,
                message = "成员 ${normalized.size} 条超过上限 ${ReplaceScopeLimits.MAX_MEMBERS}",
                receivedCount = normalized.size,
                limit = ReplaceScopeLimits.MAX_MEMBERS,
                duplicates = emptyList(),
            )
        }

        val distinct = normalized.distinct().sorted()
        return ReplaceScopeState.Active(
            type = type,
            memberCount = distinct.size,
            members = distinct,
        )
    }

    /** 成员 / 目标名归一：去首尾空白后按小写比较；大小写与首尾空白不参与是否同名判定。 */
    private fun normalize(raw: String): String = raw.trim().lowercase()

    /** 目标所属名集与生效成员集归一后求交；任一命中即生效，不依赖哈希遍历序。 */
    private fun intersects(
        targetNames: List<String>,
        members: List<String>,
    ): Boolean = targetNames.any { target ->
        normalize(target).let { normalizedTarget ->
            normalizedTarget.isNotEmpty() && members.contains(normalizedTarget)
        }
    }
}
