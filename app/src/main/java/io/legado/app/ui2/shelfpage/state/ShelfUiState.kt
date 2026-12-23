package io.legado.app.ui2.shelfpage.state

/**
 * 书架页四态契约。纯 Kotlin sealed interface，渲染层按穷尽 `when` 分派，
 * 不允许出现第五个隐式分支；每态都有可见内容与可点动作（见各子类 KDoc）。
 */
sealed interface ShelfUiState {

    /** 加载中：[progress] 0f..1f，[step] 是当前阶段的人读说明（如「整理书架」），不留空。 */
    data class Loading(
        val progress: Float,
        val step: String,
    ) : ShelfUiState

    /** 书脊列表态：[books] 为当前可见条目，[selectedId] 为长按选中条目，未选中为 null。 */
    data class Content(
        val books: List<ShelfBook>,
        val selectedId: String?,
    ) : ShelfUiState

    /**
     * 空态：[reason] 区分三类成因；[hint] 是人读引导，[actionLabel] 是下一步按钮文案。
     * 二者至少一项非空（[hasAction] 兜底），空态不许只画一幅画不给出路。
     */
    data class Empty(
        val reason: ShelfEmptyReason,
        val hint: String,
        val actionLabel: String?,
    ) : ShelfUiState {

        /** 空态是否给出可点下一步：按钮文案非空即有动作；无按钮时引导文案本身必须可见。 */
        val hasAction: Boolean
            get() = !actionLabel.isNullOrBlank()

        /** 兜底校验：引导文案与动作按钮至少一项非空，供接线层构造后自检。 */
        val isWellFormed: Boolean
            get() = hint.isNotBlank() || hasAction
    }

    /**
     * 错误态：[reason] 是错误说明；[retryable] 是否可重试；[offline] 是否断网。
     * 断网态渲染专门横幅（缓存说明 + 重试），不与普通错误共用一套文案。
     */
    data class Error(
        val reason: String,
        val retryable: Boolean,
        val offline: Boolean,
    ) : ShelfUiState

    companion object {
        /**
         * 状态工厂（四段链持久化段）：生产者产出的 [ShelfSpineShelf] 快照落进 Content 态，
         * 视图只读快照列表；空快照即空 Content，渲染层不补占位书脊。
         */
        fun fromSpine(
            shelf: ShelfSpineShelf,
            selectedId: String? = null,
        ): ShelfUiState.Content = ShelfUiState.Content(books = shelf.books, selectedId = selectedId)
    }
}

/** 空态成因三分类：书架无书 / 筛选无命中 / 从未导入过源书。 */
enum class ShelfEmptyReason {
    NoBooks,
    NothingMatched,
    ImportNever,
}
