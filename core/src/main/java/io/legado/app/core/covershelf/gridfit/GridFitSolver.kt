package io.legado.app.core.covershelf.gridfit
import kotlin.math.abs

/**
 * 封面网格拟合门面 · 架宽 / 槽距 / 格数 → 列数与列宽排布（纯 JVM，零平台依赖）。
 *
 * 职责边界：本件只出列数、整数列宽与行计数；封面裁切归 focuscrop 包，占位配色归
 * placeholder 包，架上绘制不在本件。
 *
 * 口径顺序：非法闸（架宽 / 槽距 / 格数 / 列数区间）→ 可行列数枚举（列宽 ≥ 最小格宽）→
 * 打分选列（相邻列宽差最小优先，余数占比次之，偏好列数兜底）→ 余数摊平列宽 → 行与末行计数。
 * 任一非法维度落 [GridFitResult.InvalidInput]，禁 `null` 兜底、禁静默压窄。
 */
object GridFitSolver {

    /**
     * 求解单套书架排布。
     * @param shelf 输入快照。
     * @return 两态互斥结果：算成 / 数据不足。
     */
    fun fit(shelf: GridFitShelf): GridFitResult {
        // 非法闸：架宽非正说明上层口径错乱；不按零宽静默兜底，交回数据不足分支。
        if (shelf.shelfWidth <= 0) {
            return GridFitResult.InvalidInput(
                "架宽 ${shelf.shelfWidth}（非正），排布口径非法；须上层回传正宽架面",
            )
        }
        // 非法闸：槽距低于下限会把列贴死；不按零槽距静默收窄。
        if (shelf.gutter < GridFitConstants.MIN_GUTTER) {
            return GridFitResult.InvalidInput(
                "槽距 ${shelf.gutter}（< ${GridFitConstants.MIN_GUTTER}），槽距口径非法",
            )
        }
        // 非法闸：待排封面数非正，空架不产行与列。
        if (shelf.itemCount <= 0) {
            return GridFitResult.InvalidInput(
                "封面数 ${shelf.itemCount}（非正），空架不排布；须上层回传正格数",
            )
        }
        // 非法闸：列数下限低于全局底限，区间口径不自洽。
        if (shelf.minColumns < GridFitConstants.MIN_COLUMNS) {
            return GridFitResult.InvalidInput(
                "列数下限 ${shelf.minColumns}（< ${GridFitConstants.MIN_COLUMNS}），列数区间非法",
            )
        }
        // 非法闸：上限低于下限或越过全局顶限，区间口径不自洽。
        if (shelf.maxColumns < shelf.minColumns || shelf.maxColumns > GridFitConstants.MAX_COLUMNS) {
            return GridFitResult.InvalidInput(
                "列数区间 ${shelf.minColumns}..${shelf.maxColumns} 非法；须落在 " +
                    "${GridFitConstants.MIN_COLUMNS}..${GridFitConstants.MAX_COLUMNS} 内且下限 ≤ 上限",
            )
        }

        // 可行列数枚举：k 列时可用宽 = 架宽 - (k-1) 槽距；单列均宽 = 可用宽 / k，
        // 均宽 ≥ 最小格宽才算可行；可用宽为负同样不可行。
        data class Candidate(
            val columns: Int,
            val base: Int,
            val remainder: Int,
            val adjacentDiff: Int,
            val leftoverRatio: Double,
        )
        val candidates: List<Candidate> = (shelf.minColumns..shelf.maxColumns).map { k ->
            val available = shelf.shelfWidth - (k - 1) * shelf.gutter
            val base = if (available >= 0) available / k else 0
            val remainder = available - base * k
            // 余数 >0 时摊平后必有相邻两列差 1；余数 0 时各列等宽，相邻差 0。
            val adjacentDiff = if (remainder > 0) 1 else 0
            Candidate(
                columns = k,
                base = base,
                remainder = remainder,
                adjacentDiff = adjacentDiff,
                leftoverRatio = remainder.toDouble() / k,
            )
        }.filter { it.base >= GridFitConstants.MIN_ITEM_WIDTH }

        // 无可行列数：架宽不足以放下最小格宽；不强行压窄，交回数据不足分支。
        if (candidates.isEmpty()) {
            return GridFitResult.InvalidInput(
                "架宽 ${shelf.shelfWidth} 装不下最小格宽 ${GridFitConstants.MIN_ITEM_WIDTH}，无可行列数",
            )
        }

        // 打分：先压相邻列宽差（等宽优先），再压余数占比（整宽优先），再靠偏好列数；
        // 全并列时取较少列，单格更宽、封面更易辨识。
        val best = candidates.minWith(compareBy(
            { it.adjacentDiff },
            { it.leftoverRatio },
            { abs(it.columns - GridFitConstants.PREFERRED_COLUMNS) },
            { it.columns },
        ))

        // 余数摊平：前 remainder 列各分 1 格，其余列取基宽；相邻差恒 ≤1，总和守恒。
        val columnWidths: List<Int> = (0 until best.columns).map { index ->
            if (index < best.remainder) best.base + 1 else best.base
        }

        // 行数与末行计数：向上取整；末行实占 = 总数 - 前 (rows-1) 行满列。
        val rows = (shelf.itemCount + best.columns - 1) / best.columns
        val lastRowCount = shelf.itemCount - (rows - 1) * best.columns
        val spareSlots = best.columns - lastRowCount

        // 末行补齐不占位：缺槽只计数，不预留占位封面；占位封面策略归 placeholder 包裁决。
        val layout = GridFitLayout(
            columns = best.columns,
            columnWidths = columnWidths,
            rows = rows,
            lastRowCount = lastRowCount,
            spareSlots = spareSlots,
            placeholdersReserved = false,
        )
        return GridFitResult.Computed(layout)
    }
}
