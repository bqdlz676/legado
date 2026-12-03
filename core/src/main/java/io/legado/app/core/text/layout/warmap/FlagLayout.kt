package io.legado.app.core.text.layout.warmap

import kotlin.math.abs
import kotlin.math.maxOf

/**
 * 待避让旗标矩形。
 *
 * @property priority 数值越大越先落位；同优先级按输入序处理。
 */
data class FlagBox(
    val x: Double,
    val y: Double,
    val widthPx: Double,
    val heightPx: Double,
    val priority: Int,
)

/**
 * 避让后的单枚旗标。
 *
 * @property box 原始旗标（只读回源）。
 * @property y 落位纵坐标；[piled] 为真时保留原始纵坐标。
 * @property shifted 相对原位发生过纵向顺移。
 * @property piled 顺移上限用尽仍冲突，原位保留如实报告。
 */
data class LaidFlag(
    val box: FlagBox,
    val x: Double,
    val y: Double,
    val shifted: Boolean,
    val piled: Boolean,
)

/**
 * 一趟旗标避让结果。
 *
 * @property flags 落位旗标，按输入序返回便于对账。
 * @property piledCount 上限用尽仍冲突的旗标数。
 * @property shiftedCount 被顺移的旗标数。
 * @property maxShift 最大纵向顺移距离（px）；无顺移记 0。
 * @property clamped 顺移轮次无效，已钳回默认值。
 */
data class LayoutResult(
    val flags: List<LaidFlag>,
    val piledCount: Int,
    val shiftedCount: Int,
    val maxShift: Double,
    val clamped: Boolean,
)

/**
 * 旗标矩形避让：按优先级定序，冲突者沿 y 向下顺移一行高直到不压。
 *
 * 〔定序口径〕priority 降序；同 priority 严格保持输入序（稳定排序），避免每帧
 * 顺序翻转导致旗标上下跳动。
 * 〔顺移口径〕每轮下移一个自身行高；[maxRounds] 轮内仍压不住即判 piled，
 * 回退原位保留，不硬塞一个重叠位置。
 * 〔间隙口径〕矩形间除自身宽高外再留 [minGapPx] 纵向 / 横向间隙；区间半开，
 * 贴边相接不算重叠。
 */
object FlagLayout {

    /** 顺移轮次无效时的默认轮数。 */
    const val DEFAULT_MAX_ROUNDS: Int = 8

    private const val SHIFT_EPS: Double = 1e-9

    /**
     * 排布一批旗标。
     *
     * @param flags 原始旗标清单，不改入参。
     * @param minGapPx 旗标之间最小间隙（px）。
     * @param maxRounds 顺移轮次上限；≤0 钳到 [DEFAULT_MAX_ROUNDS] 并标 [LayoutResult.clamped]。
     */
    fun layout(
        flags: List<FlagBox>,
        minGapPx: Double,
        maxRounds: Int = DEFAULT_MAX_ROUNDS,
    ): LayoutResult {
        val clamped = maxRounds <= 0
        val rounds = if (clamped) DEFAULT_MAX_ROUNDS else maxRounds

        // 稳定排序：优先级高的先落；同优先级按原下标，顺序可复现。
        val order = flags.indices
            .sortedWith(compareByDescending<Int> { flags[it].priority }.thenBy { it })

        val placed = ArrayList<LaidFlag>(flags.size)
        var piledCount = 0
        var shiftedCount = 0
        var maxShift = 0.0

        for (idx in order) {
            val flag = flags[idx]
            var y = flag.y
            var settled = false
            for (round in 0..rounds) {
                if (!conflicts(placed, flag, y, minGapPx)) {
                    settled = true
                    break
                }
                if (round < rounds) y += flag.heightPx
            }

            if (settled) {
                val dy = abs(y - flag.y)
                val shifted = dy > SHIFT_EPS
                if (shifted) {
                    shiftedCount += 1
                    maxShift = maxOf(maxShift, dy)
                }
                placed.add(LaidFlag(flag, flag.x, y, shifted = shifted, piled = false))
            } else {
                // 上限用尽：回退原位，如实标记 piled，不保留被挤出去的位置。
                piledCount += 1
                placed.add(LaidFlag(flag, flag.x, flag.y, shifted = false, piled = true))
            }
        }

        // 按输入原序输出：回写原始下标再排序，避免落位序污染上层对账。
        val indexed = placed.mapIndexed { i, laid ->
            order[i] to laid
        }.sortedBy { it.first }
        return LayoutResult(
            flags = indexed.map { it.second },
            piledCount = piledCount,
            shiftedCount = shiftedCount,
            maxShift = maxShift,
            clamped = clamped,
        )
    }

    /** 与已落位旗标逐一判重叠。 */
    private fun conflicts(
        placed: List<LaidFlag>,
        flag: FlagBox,
        y: Double,
        gap: Double,
    ): Boolean {
        for (p in placed) {
            if (rectOverlap(
                    ax = p.box.x, ay = p.y, aw = p.box.widthPx, ah = p.box.heightPx,
                    bx = flag.x, by = y, bw = flag.widthPx, bh = flag.heightPx,
                    gap = gap,
                )
            ) return true
        }
        return false
    }

    /** 半开区间 + 间隙判矩形相交；横向或纵向任一不交即不冲突。 */
    private fun rectOverlap(
        ax: Double, ay: Double, aw: Double, ah: Double,
        bx: Double, by: Double, bw: Double, bh: Double,
        gap: Double,
    ): Boolean {
        if (bx >= ax + aw + gap || ax >= bx + bw + gap) return false
        if (by >= ay + ah + gap || ay >= by + bh + gap) return false
        return true
    }
}
