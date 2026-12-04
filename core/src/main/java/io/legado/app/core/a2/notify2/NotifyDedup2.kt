package io.legado.app.core.a2.notify2

/**
 * 去重结果：保留条目 + 被窗口合并的条数。
 *
 * @param kept 去重后条目，保持首次出现顺序
 * @param mergedCount 落在去重窗口内被合并的条数
 */
data class DedupResult2(
    val kept: List<NotifyItem2>,
    val mergedCount: Int,
)

/**
 * 去重窗口与抑制规则：同书同类在时间窗内合并；静音时段与已投递条目抑制。
 *
 * 为什么与判定分离：到期看时刻关系，去重抑制看条目间关系，
 * 分开后窗口长度与静音规则调整不动判定口径。
 */
object NotifyDedup2 {

    /**
     * 窗口去重：同 `book + kind` 的条目，距首条不超过窗口毫秒的合并为一条，
     * 保留最早到期的那条；窗口外另起一组。
     */
    fun dedupWindow(items: List<NotifyItem2>, windowMillis: Long): DedupResult2 {
        val kept = ArrayList<NotifyItem2>()
        var merged = 0
        items.forEach { item ->
            val twin = kept.lastOrNull { it.book == item.book && it.kind == item.kind }
            if (twin != null && kotlin.math.abs(item.dueAt - twin.dueAt) <= windowMillis) {
                merged++
                if (item.dueAt < twin.dueAt) kept[kept.lastIndex] = item
            } else {
                kept += item
            }
        }
        return DedupResult2(kept, merged)
    }

    /**
     * 是否落在静音时段。
     *
     * @param nowMinute 当前时刻当天分钟数 [0,1439]
     * @param muteStartMinute 静音起点分钟
     * @param muteEndMinute 静音终点分钟；起点大于终点视为跨零点
     */
    fun inMuteWindow(nowMinute: Int, muteStartMinute: Int, muteEndMinute: Int): Boolean {
        if (muteStartMinute == muteEndMinute) return false
        return if (muteStartMinute < muteEndMinute) {
            nowMinute in muteStartMinute..muteEndMinute
        } else {
            nowMinute >= muteStartMinute || nowMinute <= muteEndMinute
        }
    }

    /** 是否已投递抑制：同 id 曾在已投递集合内则不再投。 */
    fun alreadyDelivered(item: NotifyItem2, deliveredIds: Set<String>): Boolean =
        item.id in deliveredIds

    /** 去重组键：同书同类进同一窗口；键稳定可对账。 */
    fun dedupKey(item: NotifyItem2): String = "${item.book}::${item.kind}"
}
