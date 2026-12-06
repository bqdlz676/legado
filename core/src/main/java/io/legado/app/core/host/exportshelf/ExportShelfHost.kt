package io.legado.app.core.host.exportshelf

import io.legado.app.core.host.exportshelf.ExportFormat
import io.legado.app.core.host.exportshelf.ExportRow
import io.legado.app.core.host.exportshelf.ExportShelfEvent
import io.legado.app.core.host.exportshelf.ExportShelfMark
import io.legado.app.core.host.exportshelf.ExportShelfStage
import io.legado.app.core.host.exportshelf.ExportShelfStats
import io.legado.app.core.host.exportshelf.ExportState

/**
 * 书架导出状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：空选择时 [ExportShelfEvent.SetFormat] / [ExportShelfEvent.Finish] 被拒计 rejected；
 * - 判据②：[ExportShelfEvent.SelectAll] 上限 1000，超出不选并计 clamped；
 * - 判据③：author 为 null 导出时写「佚名」计 fallback；
 * - 判据④：[ExportShelfEvent.Finish] 记录 lastPath 并清选择；
 * - 判据⑤：CSV 标题含逗号或引号需转义，转义次数计 escaped；
 * - 判据⑥：Ready / Degraded(有 fallback / escaped) / Empty(无书) / Failed。
 */
class ExportShelfHost {

    private companion object {
        /** 全选上限；判据②。 */
        const val SELECT_ALL_LIMIT: Int = 1000

        /** 作者缺省兜底词；判据③。 */
        const val FALLBACK_AUTHOR: String = "佚名"
    }

    /** 当前导出快照（不可变，外部只读）。 */
    var state: ExportState = ExportState(emptyList(), ExportFormat.TXT, emptySet(), null)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ExportShelfStage = ExportShelfStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ExportShelfMark = ExportShelfMark.PLAIN
        private set

    /** 最近一次导出渲染出的行文本（内存快照，不落地文件）。 */
    var lastExportLines: List<String> = emptyList()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ExportShelfStats = ExportShelfStats.Empty
        private set

    /** 内部书目表。 */
    private val rows: MutableList<ExportRow> = mutableListOf()

    /** 内部已选书号集合。 */
    private val selected: MutableSet<String> = mutableSetOf()

    /** 当前格式。 */
    private var format: ExportFormat = ExportFormat.TXT

    /** 最近导出落点路径。 */
    private var lastPath: String? = null

    /** 降级标记：本次数据集出现过兜底 / 转义即为 true；DataReady / Reset 回落。 */
    private var fallbackSeen: Boolean = false
    private var escapedSeen: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ExportShelfEvent): ExportState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ExportShelfEvent.DataReady -> onDataReady(event.rows)
            is ExportShelfEvent.Select -> onSelect(event.id)
            ExportShelfEvent.SelectAll -> onSelectAll()
            ExportShelfEvent.ClearSelect -> onClearSelect()
            is ExportShelfEvent.SetFormat -> onSetFormat(event.format)
            is ExportShelfEvent.Finish -> onFinish(event.path)
            ExportShelfEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rows: List<ExportRow>): ExportState {
        this.rows.clear()
        this.rows.addAll(rows)
        selected.clear()
        lastPath = null
        lastExportLines = emptyList()
        fallbackSeen = false
        escapedSeen = false
        lastMark = ExportShelfMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        publish()
        return state
    }

    private fun onSelect(id: String): ExportState {
        val row = rows.firstOrNull { it.id == id }
        if (row == null) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ExportShelfMark.REJECTED
            publish()
            return state
        }
        selected.add(id)
        lastMark = ExportShelfMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        publish()
        return state
    }

    private fun onSelectAll(): ExportState {
        val ids = rows.map { it.id }
        if (ids.size > SELECT_ALL_LIMIT) {
            selected.clear()
            selected.addAll(ids.take(SELECT_ALL_LIMIT))
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ExportShelfMark.CLAMPED
        } else {
            selected.clear()
            selected.addAll(ids)
            lastMark = ExportShelfMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        publish()
        return state
    }

    private fun onClearSelect(): ExportState {
        selected.clear()
        lastMark = ExportShelfMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        publish()
        return state
    }

    private fun onSetFormat(target: ExportFormat): ExportState {
        // 判据①：没选就切格式没有意义，拒绝。
        if (selected.isEmpty()) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ExportShelfMark.REJECTED
            publish()
            return state
        }
        format = target
        lastMark = ExportShelfMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        publish()
        return state
    }

    private fun onFinish(path: String): ExportState {
        // 判据①：没选就导没有意义，拒绝。
        if (selected.isEmpty()) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = ExportShelfMark.REJECTED
            publish()
            return state
        }
        val chosen = rows.filter { selected.contains(it.id) }
        val fallback = chosen.count { it.author == null }
        val escCounter = mutableListOf(0)
        val lines = chosen.map { row -> renderRow(row, escCounter) }
        val escaped = escCounter[0]
        if (fallback > 0) {
            fallbackSeen = true
            stats = stats.copy(fallbackCount = stats.fallbackCount + fallback)
        }
        if (escaped > 0) {
            escapedSeen = true
            stats = stats.copy(escapedCount = stats.escapedCount + escaped)
        }
        lastPath = path
        // 判据④：完成导出后清选择。
        selected.clear()
        lastExportLines = lines
        lastMark = when {
            escaped > 0 -> ExportShelfMark.ESCAPED
            fallback > 0 -> ExportShelfMark.FALLBACK
            else -> ExportShelfMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        publish()
        refreshStage()
        return state
    }

    private fun onReset(): ExportState {
        rows.clear()
        selected.clear()
        format = ExportFormat.TXT
        lastPath = null
        lastExportLines = emptyList()
        fallbackSeen = false
        escapedSeen = false
        lastMark = ExportShelfMark.PLAIN
        publish()
        refreshStage()
        return state
    }

    /** 按当前格式渲染一行；CSV 标题转义计数落在 escCounter。 */
    private fun renderRow(row: ExportRow, escCounter: MutableList<Int>): String {
        val author = row.author ?: FALLBACK_AUTHOR
        return when (format) {
            ExportFormat.TXT -> "${row.title} - $author"
            ExportFormat.CSV -> csvTitleField(row.title, escCounter) + "," + author
            ExportFormat.JSON -> "{\"title\":\"${row.title}\",\"author\":\"$author\"}"
        }
    }

    /** CSV 标题字段转义：含逗号或引号则整体加双引号，内部引号翻倍（RFC 4180 口径）。 */
    private fun csvTitleField(raw: String, escCounter: MutableList<Int>): String {
        val needs = raw.contains(',') || raw.contains('"')
        if (needs) {
            escCounter[0] += 1
            return "\"" + raw.replace("\"", "\"\"") + "\""
        }
        return raw
    }

    /** 把内部可变表归约为不可变快照对外发布。 */
    private fun publish() {
        state = ExportState(
            rows = rows.toList(),
            format = format,
            selected = selected.toSet(),
            lastPath = lastPath,
        )
        refreshStage()
    }

    /** 按累计口径刷新宿主状态；Failed 枚举保留供后续扩展，当前无内部触发路径。 */
    private fun refreshStage() {
        if (rows.isEmpty()) {
            stage = ExportShelfStage.Empty
        } else if (fallbackSeen || escapedSeen) {
            stage = ExportShelfStage.Degraded
        } else {
            stage = ExportShelfStage.Ready
        }
    }
}
