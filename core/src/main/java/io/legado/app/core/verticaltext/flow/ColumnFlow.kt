package io.legado.app.core.verticaltext.flow

import io.legado.app.core.verticaltext.column.ColumnFallback
import io.legado.app.core.verticaltext.column.ColumnPlan

/**
 * 文本按列装填：逐字装入当前列，达到列高换下一列；
 * 最后一列未满也照常返回，全程不丢字。列高非法时按 1 字兜底。
 */
object ColumnFlow {

    fun layout(text: String, plan: ColumnPlan, columnHeight: Int): List<String> {
        if (text.isEmpty()) return emptyList() // 空文本不产生空列，避免空白态
        val safePlan = ColumnFallback.ensure(plan)
        val perColumn = if (columnHeight > 0) columnHeight else 1
        val columns = mutableListOf<String>()
        val current = StringBuilder()
        for (ch in text) {
            current.append(ch)
            if (current.length == perColumn) {
                columns.add(current.toString())
                current.clear()
            }
        }
        if (current.isNotEmpty()) columns.add(current.toString())
        // 超出方案列数的部分不在此裁剪，交由 FlowQuota 按配额处理，保证不丢字。
        return columns
    }
}
