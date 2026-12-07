package io.legado.app.core.battleformation.formation

import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * 列位生成器：给定兵力、间距与形制，生成逐格格位（纯 JVM 纯函数，不持运行时状态）。
 *
 * 〔口径与兜底〕
 * - 兵力 ≤ 0：空阵，行列格位全零，不参与后续战力折算。
 * - 间距 ≤ 0 或非有限值（NaN / ±∞）：取默认间距；正常间距钳到 [MIN_SPACING, MAX_SPACING]，
 *   避免负间距 / 超大间距把格位推出战场几何范围。
 * - 兵力少于形制 [FormationKind.minSoldiers]：降级单列纵队，[FormationLayout.degraded] 置位；
 *   降级不砍兵，全部兵力仍入列，只是不再按原形制展开。
 * - 间距均分：同行相邻格位横距恒为 spacing；相邻行纵距恒为 spacing；错牙偏移只叠加在横位上，
 *   不缩小主间距。坐标不掺随机抖动，同输入必出同格位。
 *
 * 〔浮点容差〕坐标比较只在测试侧按 ε=1e-9 容差判等；本件内部只做钳制与四则，不读系统钟、
 * 不调随机数。
 */
object FormationPlanner {

    /** 合法间距下限（单位长度）；小于此值格位挤叠，无展开意义。 */
    const val MIN_SPACING: Double = 0.5

    /** 合法间距上限；大于此值正面过宽，超出常规战场推演口径。 */
    const val MAX_SPACING: Double = 10.0

    /** 非法间距（≤0 / 非有限）回退到的默认间距。 */
    const val DEFAULT_SPACING: Double = 1.0

    /**
     * 生成一次列位。
     *
     * @param soldiers 兵力人数；负数按 0 计。
     * @param spacing 格位间距；非有限或越界按钳制 / 兜底口径处理。
     * @param kind 请求形制；空阵时仍原样记入快照。
     */
    fun plan(soldiers: Int, spacing: Double, kind: FormationKind): FormationLayout {
        val men = if (soldiers > 0) soldiers else 0
        val gap = normalizeSpacing(spacing)
        if (men == 0) {
            return FormationLayout(
                kind = kind,
                soldiers = 0,
                spacing = gap,
                slots = emptyList(),
                rows = 0,
                cols = 0,
                degraded = false,
                reason = "兵力为零",
            )
        }
        if (men < kind.minSoldiers) {
            return degradeToColumn(men, gap, kind)
        }
        return when (kind) {
            FormationKind.SQUARE -> planSquare(men, gap, kind)
            FormationKind.WILD_GOOSE -> planWildGoose(men, gap, kind)
            FormationKind.SPEARHEAD -> planSpearhead(men, gap, kind)
        }
    }

    /** 间距归一：非有限值回默认；有限值钳到上下限。 */
    private fun normalizeSpacing(spacing: Double): Double {
        if (!spacing.isFinite()) return DEFAULT_SPACING
        if (spacing <= 0.0) return DEFAULT_SPACING
        return spacing.coerceIn(MIN_SPACING, MAX_SPACING)
    }

    /** 人数不足降级：单列纵队，逐人纵排，保留全部兵力。 */
    private fun degradeToColumn(men: Int, gap: Double, kind: FormationKind): FormationLayout {
        val slots = (0 until men).map { i ->
            RankSlot(index = i, row = i, col = 0, x = 0.0, y = i * gap)
        }
        return FormationLayout(
            kind = kind,
            soldiers = men,
            spacing = gap,
            slots = slots,
            rows = men,
            cols = 1,
            degraded = true,
            reason = "人数不足降级为单列纵队",
        )
    }

    /** 方阵：行列齐平，列数取 √n 上取整，行数按列数回填。 */
    private fun planSquare(men: Int, gap: Double, kind: FormationKind): FormationLayout {
        val cols = ceil(sqrt(men.toDouble())).toInt().coerceAtLeast(1)
        val rows = ceil(men.toDouble() / cols).toInt()
        val slots = buildSlots(men, cols) { row, col -> col * gap to row * gap }
        return FormationLayout(kind, men, gap, slots, rows, cols, degraded = false, reason = "")
    }

    /** 雁行：列数比方阵宽一列；奇数行横位错半间距，形成前后斜列。 */
    private fun planWildGoose(men: Int, gap: Double, kind: FormationKind): FormationLayout {
        val cols = ceil(sqrt(men.toDouble())).toInt().coerceAtLeast(1) + 1
        val rows = ceil(men.toDouble() / cols).toInt()
        val slots = buildSlots(men, cols) { row, col ->
            val stagger = if (row % 2 == 1) gap / 2.0 else 0.0
            (col * gap + stagger) to row * gap
        }
        return FormationLayout(kind, men, gap, slots, rows, cols, degraded = false, reason = "")
    }

    /** 锋矢：首行一人为前锋，第 i 行展开 2i+1 人，横向居中成楔形。 */
    private fun planSpearhead(men: Int, gap: Double, kind: FormationKind): FormationLayout {
        val slots = mutableListOf<RankSlot>()
        var remaining = men
        var row = 0
        while (remaining > 0) {
            val rowLen = (2 * row + 1).coerceAtMost(remaining)
            val centerOffset = (rowLen - 1) / 2.0
            for (col in 0 until rowLen) {
                val x = (col - centerOffset) * gap
                slots.add(
                    RankSlot(
                        index = slots.size,
                        row = row,
                        col = col,
                        x = x,
                        y = row * gap,
                    ),
                )
            }
            remaining -= rowLen
            row += 1
        }
        val cols = slots.maxOfOrNull { it.col + 1 } ?: 0
        return FormationLayout(kind, men, gap, slots, row, cols, degraded = false, reason = "")
    }

    /** 按行优先顺序铺格位；坐标由 [coords] 回调按行 / 列给出。 */
    private fun buildSlots(
        men: Int,
        cols: Int,
        coords: (row: Int, col: Int) -> Pair<Double, Double>,
    ): List<RankSlot> {
        val slots = mutableListOf<RankSlot>()
        var index = 0
        var row = 0
        while (index < men) {
            val rowStart = index
            for (col in 0 until cols) {
                if (index >= men) break
                val (x, y) = coords(row, col)
                slots.add(RankSlot(index = index, row = row, col = col, x = x, y = y))
                index += 1
            }
            if (index == rowStart) break // 防死循环：列数非法时兜底退出
            row += 1
        }
        return slots
    }
}
