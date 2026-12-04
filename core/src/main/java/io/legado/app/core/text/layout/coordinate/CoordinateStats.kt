package io.legado.app.core.text.layout.coordinate

/**
 * 坐标系一趟使用的计数回放：转换次数、钳制次数、换位次数、检查项数、问题数。
 *
 * 只计数不裁决；快照口径与输入逐项对账，便于验收层回放操作序列独立复算核对。
 * 计数器由调用方喂值：纯坐标件自身不持有统计句柄，保持内核可纯 JVM 复用。
 */
class CoordinateStats {

    private var conversions: Int = 0
    private var clamped: Int = 0
    private var swapped: Int = 0
    private var checkedItems: Int = 0
    private var issues: Int = 0

    /** 记录一次三段式 ↔ 全局序号转换。 */
    fun recordConversion() {
        conversions += 1
    }

    /** 记录一次越界钳制（clamped）。 */
    fun recordClamped() {
        clamped += 1
    }

    /** 记录一次起止颠倒换位（swapped）。 */
    fun recordSwapped() {
        swapped += 1
    }

    /** 累加一趟检查核对的条目数（锚点 + 区间）。 */
    fun recordCheck(items: Int) {
        checkedItems += items
    }

    /** 累加一趟检查记录的问题数。 */
    fun recordIssues(count: Int) {
        issues += count
    }

    /** 取当前计数快照；返回值与内部计数脱钩，后续累加不回改快照。 */
    fun snapshot(): Snapshot = Snapshot(conversions, clamped, swapped, checkedItems, issues)

    /** 计数快照：五口径与喂入序列一一对应。 */
    data class Snapshot(
        val conversions: Int,
        val clamped: Int,
        val swapped: Int,
        val checkedItems: Int,
        val issues: Int,
    )
}
