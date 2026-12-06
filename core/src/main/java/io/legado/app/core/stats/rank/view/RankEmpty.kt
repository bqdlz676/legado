package io.legado.app.core.stats.rank.view

/**
 * 空榜兜底：标题、说明与建议动作恒非空，杜绝空白态。
 *
 * 文案为内置纯文本兜底；上层可覆写，本件不返 null、不返空串。
 *
 * @param title 空榜标题。
 * @param hint 空榜说明一句话。
 * @param action 建议动作文案。
 */
data class RankEmpty(
    val title: String,
    val hint: String,
    val action: String,
) {

    companion object {
        /** 默认兜底；三字段恒为非空串。 */
        fun of(): RankEmpty = RankEmpty(
            title = "暂无阅读排行",
            hint = "读完第一章后，这本书会出现在这里",
            action = "去书架选一本开始读",
        )

        /** 判断榜单是否为空；空榜才走 [of] 兜底。 */
        fun isEmpty(rows: List<RankRow>): Boolean = rows.isEmpty()
    }
}
