package io.legado.app.core.host.backupselect

/**
 * 选择计数只读快照：事件数、条目总数、选中数、可勾选数、最近动作名。
 * 统计与判定分离：只累计上报，不参与选择口径。
 */
data class BackupselectStats(
    val events: Long,
    val totalCount: Int,
    val selectedCount: Int,
    val selectableCount: Int,
    val lastAction: String,
) {

    companion object {

        /** 空基线：计数归零、动作为空串，monoid 单位元。 */
        val Empty: BackupselectStats = BackupselectStats(0, 0, 0, 0, "")
    }

    /** 冻结一帧只读上报；键名固定，测试按名取值。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "totalCount" to totalCount,
        "selectedCount" to selectedCount,
        "selectableCount" to selectableCount,
    )
}

/** 可变累加器：判定点就地递增，快照复制一份对外。 */
class BackupselectStatsRecorder {

    private var events = 0L
    private var totalCount = 0
    private var selectedCount = 0
    private var selectableCount = 0
    private var lastAction = ""

    fun recordEvent() {
        events += 1L
    }

    fun settle(selected: Int, total: Int, selectable: Int) {
        selectedCount = selected
        totalCount = total
        selectableCount = selectable
    }

    fun recordAction(action: String) {
        lastAction = action
    }

    fun snapshot(): BackupselectStats = BackupselectStats(
        events,
        totalCount,
        selectedCount,
        selectableCount,
        lastAction,
    )
}
