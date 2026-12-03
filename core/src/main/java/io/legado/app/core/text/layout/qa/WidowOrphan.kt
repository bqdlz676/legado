package io.legado.app.core.text.layout.qa

/**
 * 孤行 / 孤字检出。
 *
 * 〔判定口径〕
 *  - 孤行·orphan：段首行落在页末——一段之首孤零零挂在上一页底，后续行全去新页，
 *    读者在页底看不到段内承接。修法：前推一行（把段首行推到下一页，与段内后续同页）。
 *  - 孤行·widow：段末行落在页首——一段之尾孤零零挂在新页顶，上一页尾看不到收束。
 *    修法：回拉一行（把这行拉回上一页，与段内前文同页）。
 *  - 孤字：成段行只挂一个正文字。修法：压缩到本行（收紧上行字距 / 收回一字，使上行多挂一字）。
 *
 * 为什么只认标记位：段首段尾、页首页尾由分页层算定，质检不重算分页，只按既有标记判定；
 * 标记缺失（既非段首也非段尾）的中间行不参与孤行裁决。一行同时命中多条时，孤行优先于孤字。
 */
object WidowOrphan {

    /** 检出一批行中的孤行与孤字；返回问题清单，排序与聚合归 [QaReport]。 */
    fun check(lines: List<QaLine>): List<QaIssue> {
        val out = ArrayList<QaIssue>()
        for (line in lines) {
            when {
                line.isParagraphStart && line.isPageEnd -> out += QaIssue(
                    type = IssueType.ORPHAN_LINE,
                    pageIndex = line.pageIndex,
                    lineIndex = line.lineIndex,
                    severity = Severity.FIXABLE,
                    message = "段首行落在页末（孤行）",
                    suggestion = "前推一行：把段首行推到下一页，与段内后续行同页",
                )

                line.isParagraphEnd && line.isPageStart -> out += QaIssue(
                    type = IssueType.WIDOW_LINE,
                    pageIndex = line.pageIndex,
                    lineIndex = line.lineIndex,
                    severity = Severity.FIXABLE,
                    message = "段末行落在页首（孤行）",
                    suggestion = "回拉一行：把段末行拉回上一页，与段内前文同页",
                )

                line.isSingleChar -> out += QaIssue(
                    type = IssueType.SINGLE_CHAR,
                    pageIndex = line.pageIndex,
                    lineIndex = line.lineIndex,
                    severity = Severity.FIXABLE,
                    message = "一行只挂一个字（孤字）",
                    suggestion = "压缩到本行：收紧上行字距或回拉一字，使上行多挂一字",
                )
            }
        }
        return out
    }
}
