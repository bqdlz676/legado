package io.legado.app.core.host.bookdetailpane

import io.legado.app.core.host.bookdetailpane.BookDetailPaneStats
import io.legado.app.core.host.bookdetailpane.DetailEvent
import io.legado.app.core.host.bookdetailpane.DetailField
import io.legado.app.core.host.bookdetailpane.DetailMark
import io.legado.app.core.host.bookdetailpane.DetailStage
import io.legado.app.core.host.bookdetailpane.DetailState

/**
 * 书籍详情面板迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - [DetailEvent.DataReady] 按 key 去重，重复 key 后写覆盖，计 overwrite；
 *   value 为 null 或纯空白时展示「未知」占位，计 fallback；
 * - [DetailEvent.ToggleCollapse] 只翻 collapsed，字段内容不丢；
 * - [DetailEvent.CopyField] 对不存在或值为占位的字段拒绝，计 rejected；
 * - 折叠态 [visibleFields] 最多回显 [MAX_VISIBLE_COLLAPSED] 行，展开回显全部，不改 fields；
 * - Ready / Degraded（有 fallback 或 overwrite）/ Empty（无字段）/ Failed（数据缺失且已有数据）显式落态。
 */
class BookDetailPaneHost {

    /** 当前面板状态（不可变，外部只读）。 */
    var state: DetailState = DetailState(title = "", fields = emptyList(), coverPath = null, collapsed = false)
        private set

    /** 宿主显式状态。 */
    var stage: DetailStage = DetailStage.Empty
        private set

    /** Failed / 拒绝携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DetailMark = DetailMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 最近一次复制成功的字段 key；无则 null。 */
    var lastCopiedKey: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BookDetailPaneStats = BookDetailPaneStats.Empty
        private set

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部状态，去重与占位口径只此一处。 */
    fun dispatch(event: DetailEvent): DetailState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DetailEvent.DataReady -> onDataReady(event.title, event.fields, event.coverPath)
            is DetailEvent.DataMissing -> onDataMissing(event.reason)
            is DetailEvent.ToggleCollapse -> onToggleCollapse()
            is DetailEvent.CopyField -> onCopyField(event.key)
            is DetailEvent.Reset -> onReset()
        }
    }

    /** 折叠态截取前 [MAX_VISIBLE_COLLAPSED] 行；展开态回显全部。供界面读取，不改 fields。 */
    fun visibleFields(): List<DetailField> =
        if (state.collapsed) state.fields.take(MAX_VISIBLE_COLLAPSED) else state.fields

    /** 字段展示值：null 或纯空白返回 [UNKNOWN_PLACEHOLDER]，否则返回原值。 */
    fun displayValue(field: DetailField): String =
        if (field.value.isNullOrBlank()) UNKNOWN_PLACEHOLDER else field.value ?: UNKNOWN_PLACEHOLDER

    private fun onDataReady(title: String, fields: List<DetailField>, coverPath: String?): DetailState {
        val normalized = dedupe(fields)
        val overwrite = fields.size - normalized.size
        val fallback = normalized.count { it.value.isNullOrBlank() }
        stats = stats.copy(
            fallbackCount = stats.fallbackCount + fallback,
            overwriteCount = stats.overwriteCount + overwrite,
        )
        state = DetailState(title = title, fields = normalized, coverPath = coverPath, collapsed = false)
        reason = null
        lastHint = null
        lastCopiedKey = null
        when {
            normalized.isEmpty() -> stage = DetailStage.Empty
            fallback > 0 || overwrite > 0 -> stage = DetailStage.Degraded
            else -> stage = DetailStage.Ready
        }
        lastMark = when {
            overwrite > 0 -> DetailMark.OVERWRITE
            fallback > 0 -> DetailMark.FALLBACK
            else -> DetailMark.PLAIN
        }
        return state
    }

    private fun onDataMissing(reason: String): DetailState {
        lastHint = "DATA_MISSING"
        stage = if (state.fields.isEmpty()) DetailStage.Empty else DetailStage.Failed
        this.reason = reason
        lastMark = DetailMark.PLAIN
        return state
    }

    private fun onToggleCollapse(): DetailState {
        state = state.copy(collapsed = !state.collapsed)
        lastMark = DetailMark.PLAIN
        lastHint = null
        reason = null
        return state
    }

    private fun onCopyField(key: String): DetailState {
        val target = state.fields.firstOrNull { it.key == key }
        if (target == null || target.value.isNullOrBlank()) {
            reject("COPY_UNAVAILABLE", "copy unavailable field: $key")
            return state
        }
        lastCopiedKey = target.key
        lastMark = DetailMark.PLAIN
        lastHint = "COPIED"
        reason = null
        return state
    }

    private fun onReset(): DetailState {
        state = DetailState(title = "", fields = emptyList(), coverPath = null, collapsed = false)
        stage = DetailStage.Empty
        reason = null
        lastMark = DetailMark.PLAIN
        lastHint = null
        lastCopiedKey = null
        return state
    }

    /** 按 key 去重：重复 key 后写覆盖，保留首次出现的相对顺序。 */
    private fun dedupe(input: List<DetailField>): List<DetailField> {
        val ordered = LinkedHashMap<String, DetailField>()
        for (field in input) {
            ordered[field.key] = field
        }
        return ordered.values.toList()
    }

    private fun reject(hint: String, why: String) {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        lastMark = DetailMark.REJECTED
        lastHint = hint
        reason = why
    }
}
