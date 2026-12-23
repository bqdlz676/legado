package io.legado.app.core.timeline.label

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * 标签避让布局器（纯计算对象，纯 JVM）。
 *
 * 为什么归 core：标签左右交错、上下推移、边界钳位、失败降级隐藏，是给定锚点、文案尺寸与
 * 画布尺寸后的纯几何判定；不接视图、不读时钟、不做动画。
 *
 * 〔避让口径〕
 * - 左右交错：排序后偶数位优先 RIGHT、奇数位优先 LEFT；另一侧水平方位作兜底，再退上下
 *   方位。方位尝试顺序固定，保证同输入两次摆放逐字一致。
 * - 上下推移：同一方位若与已摆放矩形相交，沿竖直方向逐行推移（先向下再向上），行高 =
 *   标签高 + 间距；推移后钳回画布内，仍相交才换下一方位。
 * - 边界钳位：盒子越界时左上角钳到 [0, 画布宽 - 盒宽] / [0, 画布高 - 盒高]；盒宽或盒高
 *   超过画布则无法容纳，直接降级隐藏并记原因。
 * - 绝不重叠：placed 内任意两盒矩形不相交（边相接不算相交）；避让全部失败的标签入 hidden，
 *   附可回源原因，不静默丢弃。
 */
object LabelPlacer {

    /** 竖直推移最大行数上限：防止窄画布下逐行试探空转，超出后按避让失败处理。 */
    const val MAX_ROW_SHIFTS: Int = 128

    /**
     * 主入口：标签表 + 字号 + 画布尺寸 + 间距 → 封闭布局结果。
     *
     * 校验顺序：空表 → [LabelLayoutResult.Empty]；字号 / 画布 / 间距非法、空 id / 重复 id →
     * [LabelLayoutResult.Invalid]；通过后排序、逐标签避让出 [LabelLayoutResult.Success]。
     *
     * @param specs 标签表；入参不被修改
     * @param fontSize 估算字号（像素），须 > 0
     * @param canvasWidth 画布宽度（像素），须 > 0
     * @param canvasHeight 画布高度（像素），须 > 0
     * @param gapPx 标签与锚点、行间间距（像素），须 ≥ 0
     */
    fun place(
        specs: List<LabelSpec>,
        fontSize: Double,
        canvasWidth: Double,
        canvasHeight: Double,
        gapPx: Double,
    ): LabelLayoutResult {
        if (specs.isEmpty()) {
            return LabelLayoutResult.Empty("入参标签表为空，出空布局结果而非崩溃")
        }
        if (fontSize <= 0.0) {
            return LabelLayoutResult.Invalid("字号 $fontSize 非法，须 > 0", emptyList())
        }
        if (canvasWidth <= 0.0 || canvasHeight <= 0.0) {
            return LabelLayoutResult.Invalid(
                "画布尺寸 ${canvasWidth}×$canvasHeight 非法，宽高均须 > 0",
                emptyList(),
            )
        }
        if (gapPx < 0.0) {
            return LabelLayoutResult.Invalid("间距 $gapPx 为负数，须 ≥ 0", emptyList())
        }

        val badIds = collectBadIds(specs)
        if (badIds.isNotEmpty()) {
            return LabelLayoutResult.Invalid(
                reason = "存在空 id 或重复 id，无法确定性回查，未进入避让",
                badIds = badIds,
            )
        }

        val ordered = specs.sortedWith(compareBy({ it.anchorY }, { it.anchorX }, { it.id }))
        val placed = mutableListOf<PlacedLabel>()
        val hidden = mutableListOf<HiddenLabel>()

        ordered.forEachIndexed { index, spec ->
            val box = LabelMetrics.estimateBox(spec.text, fontSize)
            when {
                box.width > canvasWidth -> hidden.add(
                    HiddenLabel(spec.id, "标签宽于画布（${box.width} > $canvasWidth），降级隐藏"),
                )
                box.height > canvasHeight -> hidden.add(
                    HiddenLabel(spec.id, "标签高于画布（${box.height} > $canvasHeight），降级隐藏"),
                )
                else -> tryPlace(
                    spec = spec,
                    box = box,
                    index = index,
                    canvasWidth = canvasWidth,
                    canvasHeight = canvasHeight,
                    gapPx = gapPx,
                    placed = placed,
                    hidden = hidden,
                )
            }
        }

        return LabelLayoutResult.Success(
            placed = placed.toList(),
            hidden = hidden.toList(),
            canvasWidth = canvasWidth,
            canvasHeight = canvasHeight,
        )
    }

    /** 逐方位尝试摆放；全部方位失败入 hidden。 */
    private fun tryPlace(
        spec: LabelSpec,
        box: LabelBox,
        index: Int,
        canvasWidth: Double,
        canvasHeight: Double,
        gapPx: Double,
        placed: MutableList<PlacedLabel>,
        hidden: MutableList<HiddenLabel>,
    ) {
        val preferred = if (index % 2 == 0) LabelSide.RIGHT else LabelSide.LEFT
        val fallbackHorizontal = if (preferred == LabelSide.RIGHT) LabelSide.LEFT else LabelSide.RIGHT
        val sideOrder = listOf(preferred, fallbackHorizontal, LabelSide.BELOW, LabelSide.ABOVE)

        for (side in sideOrder) {
            val base = baseRect(spec.anchorX, spec.anchorY, box.width, box.height, side, gapPx)
            val free = findFreeRect(base, box, canvasWidth, canvasHeight, gapPx, placed)
            if (free != null) {
                placed.add(
                    PlacedLabel(
                        id = spec.id,
                        x = free.first,
                        y = free.second,
                        side = side,
                        width = box.width,
                        height = box.height,
                    ),
                )
                return
            }
        }
        hidden.add(HiddenLabel(spec.id, "画布内无可避让位置，标签隐藏"))
    }

    /** 按方位算未钳位的基线盒子左上角。 */
    private fun baseRect(
        anchorX: Double,
        anchorY: Double,
        width: Double,
        height: Double,
        side: LabelSide,
        gapPx: Double,
    ): Pair<Double, Double> = when (side) {
        LabelSide.RIGHT -> anchorX + gapPx to anchorY - height / 2.0
        LabelSide.LEFT -> anchorX - gapPx - width to anchorY - height / 2.0
        LabelSide.BELOW -> anchorX - width / 2.0 to anchorY + gapPx
        LabelSide.ABOVE -> anchorX - width / 2.0 to anchorY - gapPx - height
    }

    /**
     * 在基线附近逐行推移找一个不与已摆放矩形相交的位置；找不到返回 null。
     *
     * 行偏移顺序：0 → +1 行 → -1 行 → +2 行 → -2 行……；每个候选位置先钳边再判相交。
     */
    private fun findFreeRect(
        base: Pair<Double, Double>,
        box: LabelBox,
        canvasWidth: Double,
        canvasHeight: Double,
        gapPx: Double,
        placed: List<PlacedLabel>,
    ): Pair<Double, Double>? {
        val rowStep = box.height + gapPx
        val maxRows = if (rowStep <= 0.0) 1 else {
            min(MAX_ROW_SHIFTS, ceil(canvasHeight / rowStep).toInt() + 1)
        }
        val candidates = mutableListOf<Pair<Double, Double>>()
        candidates.add(base)
        for (row in 1..maxRows) {
            candidates.add(base.first to base.second + row * rowStep)
            candidates.add(base.first to base.second - row * rowStep)
        }
        for (raw in candidates) {
            val x = raw.first.coerceIn(0.0, max(0.0, canvasWidth - box.width))
            val y = raw.second.coerceIn(0.0, max(0.0, canvasHeight - box.height))
            var hit = false
            for (other in placed) {
                if (intersects(x, y, box.width, box.height, other)) {
                    hit = true
                    break
                }
            }
            if (!hit) return x to y
        }
        return null
    }

    /** 轴对齐矩形相交判据：边相接（等号）不算相交，允许贴边排布。 */
    private fun intersects(
        x: Double,
        y: Double,
        width: Double,
        height: Double,
        other: PlacedLabel,
    ): Boolean = x < other.x + other.width &&
        x + width > other.x &&
        y < other.y + other.height &&
        y + height > other.y

    /** 收集坏 id：空串与重复串，去重字典序升序。 */
    private fun collectBadIds(specs: List<LabelSpec>): List<String> {
        val seen = mutableMapOf<String, Int>()
        val bad = mutableSetOf<String>()
        for (spec in specs) {
            if (spec.id.isBlank()) {
                bad.add("<空id>")
                continue
            }
            val count = seen[spec.id] ?: 0
            seen[spec.id] = count + 1
            if (count == 1) bad.add(spec.id)
        }
        return bad.sorted()
    }
}
