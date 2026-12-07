package io.legado.app.core.host.shelfblank

/**
 * 书架空态装配器（纯 JVM，可单测）。
 *
 * 职责：接收 [ShelfblankEvent]，按书数 / 分组数 / 搜索结果数判定空态场景，
 * 产出对应文案键、占位图键与建议动作键，装配为不可变 [ShelfblankState]。
 *
 * 判据口径：
 * - 判据①：bookCount == 0 落 NO_BOOK 场景；
 * - 判据②：groupCount == 0 且有书落 NO_GROUP 场景；
 * - 判据③：resultCount == 0 且有书有分组落 SEARCH_NO_RESULT 场景；
 * - 判据④：三场景动作键有序固定；
 * - 判据⑤：任一计数为负落 Failed；空查询却零结果记兜底降级；
 * - 判据⑥：Ready / Degraded / Empty / Failed 四态封闭。
 */
class ShelfblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: ShelfblankState = emptyState()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfblankStats = ShelfblankStats.Empty
        private set

    /** 是否出现过非法计数；一旦出现落 Failed。 */
    private var invalidSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: ShelfblankEvent): ShelfblankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfblankEvent.Assemble -> onAssemble(event.bookCount, event.groupCount, event.resultCount, event.queryLength)
            is ShelfblankEvent.Reset -> onReset()
        }
    }

    private fun onAssemble(bookCount: Int, groupCount: Int, resultCount: Int, queryLength: Int): ShelfblankState {
        // 判据⑤：计数非法直接落 Failed，不装配空态。
        if (bookCount < 0 || groupCount < 0 || resultCount < 0 || queryLength < 0) {
            invalidSeen = true
            lastMark = BlankMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            refreshStage()
            return state
        }
        val scene = decideScene(bookCount, groupCount, resultCount)
        val sheet = buildSheet(scene)
        val fallback = scene == BlankScene.SEARCH_NO_RESULT && queryLength == 0
        state = ShelfblankState(
            sheet = sheet,
            bookCount = bookCount,
            groupCount = groupCount,
            resultCount = resultCount,
        )
        when (scene) {
            BlankScene.NONE -> {
                lastMark = BlankMark.NONE
                stats = stats.copy(noneCount = stats.noneCount + 1)
            }
            else -> {
                lastMark = BlankMark.ASSEMBLED
                stats = stats.copy(assembledCount = stats.assembledCount + 1)
            }
        }
        if (fallback) {
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
        }
        refreshStage(fallback)
        return state
    }

    /** 判据①②③：按优先级判定场景，先无书、再无分组、再搜索无结果。 */
    private fun decideScene(bookCount: Int, groupCount: Int, resultCount: Int): BlankScene = when {
        bookCount == 0 -> BlankScene.NO_BOOK
        groupCount == 0 -> BlankScene.NO_GROUP
        resultCount == 0 -> BlankScene.SEARCH_NO_RESULT
        else -> BlankScene.NONE
    }

    private fun buildSheet(scene: BlankScene): BlankSheet = when (scene) {
        BlankScene.NO_BOOK -> BlankSheet(
            scene = scene,
            titleKey = TITLE_NO_BOOK,
            subtitleKey = SUBTITLE_NO_BOOK,
            illustrationKey = ILLUSTRATION_NO_BOOK,
            actionKeys = ACTIONS_NO_BOOK,
        )
        BlankScene.NO_GROUP -> BlankSheet(
            scene = scene,
            titleKey = TITLE_NO_GROUP,
            subtitleKey = SUBTITLE_NO_GROUP,
            illustrationKey = ILLUSTRATION_NO_GROUP,
            actionKeys = ACTIONS_NO_GROUP,
        )
        BlankScene.SEARCH_NO_RESULT -> BlankSheet(
            scene = scene,
            titleKey = TITLE_SEARCH_NO_RESULT,
            subtitleKey = SUBTITLE_SEARCH_NO_RESULT,
            illustrationKey = ILLUSTRATION_SEARCH_NO_RESULT,
            actionKeys = ACTIONS_SEARCH_NO_RESULT,
        )
        BlankScene.NONE -> BlankSheet(
            scene = scene,
            titleKey = "",
            subtitleKey = "",
            illustrationKey = "",
            actionKeys = emptyList(),
        )
    }

    private fun onReset(): ShelfblankState {
        state = emptyState()
        lastMark = BlankMark.PLAIN
        refreshStage(false)
        return state
    }

    /** 按非法标记 / 兜底标记 / 场景是否为 NONE 落四态；统计累计值不在复位时清零。 */
    private fun refreshStage(fallback: Boolean = false) {
        stage = when {
            invalidSeen -> BlankStage.Failed
            fallback -> BlankStage.Degraded
            state.sheet.scene == BlankScene.NONE -> BlankStage.Empty
            else -> BlankStage.Ready
        }
    }

    companion object {
        /** NO_BOOK 场景文案与动作键。 */
        const val TITLE_NO_BOOK: String = "shelf.blank.no_book.title"
        const val SUBTITLE_NO_BOOK: String = "shelf.blank.no_book.subtitle"
        const val ILLUSTRATION_NO_BOOK: String = "ill.shelf.empty_book"
        val ACTIONS_NO_BOOK: List<String> = listOf("action.import", "action.discover")

        /** NO_GROUP 场景文案与动作键。 */
        const val TITLE_NO_GROUP: String = "shelf.blank.no_group.title"
        const val SUBTITLE_NO_GROUP: String = "shelf.blank.no_group.subtitle"
        const val ILLUSTRATION_NO_GROUP: String = "ill.shelf.empty_group"
        val ACTIONS_NO_GROUP: List<String> = listOf("action.create_group")

        /** SEARCH_NO_RESULT 场景文案与动作键。 */
        const val TITLE_SEARCH_NO_RESULT: String = "shelf.blank.search_no_result.title"
        const val SUBTITLE_SEARCH_NO_RESULT: String = "shelf.blank.search_no_result.subtitle"
        const val ILLUSTRATION_SEARCH_NO_RESULT: String = "ill.shelf.empty_search"
        val ACTIONS_SEARCH_NO_RESULT: List<String> = listOf("action.clear_query", "action.search_other")

        private fun emptyState(): ShelfblankState = ShelfblankState(
            sheet = BlankSheet(BlankScene.NONE, "", "", "", emptyList()),
            bookCount = 0,
            groupCount = 0,
            resultCount = 0,
        )
    }
}
