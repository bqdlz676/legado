package io.legado.app.core.text.layout.transition

import kotlin.math.floor

/**
 * 落位单字：竖排一列，逐字给格心坐标。
 *
 * @property index 字在标题中的序号（自 0 起）。
 * @property char 原字。
 * @property centerX 字格心 x（px）：整列居中于版心宽。
 * @property centerY 字格心 y（px）：自块顶向下累加。
 */
data class PlacedTitleChar(
    val index: Int,
    val char: Char,
    val centerX: Float,
    val centerY: Float,
)

/**
 * 章节名竖排落位结果。
 *
 * @property chars 落位单字（截断后只含保留字）。
 * @property charSizePx 最终字号（px）：输入钳底 / 缩号 / 截断后所用药字号。
 * @property clamped 输入字号 ≤0 被钳到默认字号时为 true。
 * @property shrunk 字高总和超可用高、按比例缩过字号时为 true。
 * @property truncated 缩到字号下限仍放不下、截断尾部字数时为 true。
 * @property truncatedCount 被截掉的字数。
 * @property blockCenterX 竖列格心 x（px）。
 * @property blockTopY 字块顶沿 y（px）。
 */
data class TitlePlacement(
    val chars: List<PlacedTitleChar>,
    val charSizePx: Float,
    val clamped: Boolean,
    val shrunk: Boolean,
    val truncated: Boolean,
    val truncatedCount: Int,
    val blockCenterX: Float,
    val blockTopY: Float,
)

/**
 * 章节名落位核算：标题在过场页居中竖排；只算字格坐标与字号收口，不绘制、不接 Paint。
 *
 * 〔竖排口径〕单字一列自上而下；列水平居中于 pageW；整字块垂直居中于 pageH；
 * 步距 = 字号（本层不另加字距，气口由上层版式在字高外另留）。
 * 〔字宽口径〕表内按等身全宽估算；西文 / 标点真实比例宽由上层测量器回灌，本层不混半宽。
 * 〔收口顺序〕字号 ≤0 → 钳默认 18 标 clamped；超可用高 → 按比例缩号标 shrunk；
 * 缩到下限仍放不下 → 截尾标 truncated，截去字数记 [TitlePlacement.truncatedCount]。
 */
object TitlePlace {

    /** 输入字号非法时的默认字号（px）。 */
    const val DEFAULT_CHAR_SIZE_PX: Float = 18f

    /** 字号下限（px）：缩到此值仍放不下即截断，不再往下压。 */
    const val DEFAULT_MIN_SIZE_PX: Float = 10f

    /**
     * 落位核算。
     *
     * @param title 章节名；空串出空字块。
     * @param pageW 版心宽（px）。
     * @param pageH 版心高（px）：竖列可用高。
     * @param charSizePx 起始字号（px）；≤0 钳默认。
     * @param minSizePx 字号下限（px），可注入；默认 [DEFAULT_MIN_SIZE_PX]。
     */
    fun place(
        title: String,
        pageW: Float,
        pageH: Float,
        charSizePx: Float,
        minSizePx: Float = DEFAULT_MIN_SIZE_PX,
    ): TitlePlacement {
        var clamped = false
        var size = charSizePx
        if (!size.isFinite() || size <= 0f) {
            size = DEFAULT_CHAR_SIZE_PX
            clamped = true
        }
        val minSize = if (!minSizePx.isFinite() || minSizePx <= 0f) DEFAULT_MIN_SIZE_PX else minSizePx

        val availableH = if (pageH.isFinite() && pageH > 0f) pageH else 0f
        val width = if (pageW.isFinite() && pageW > 0f) pageW else 0f
        val centerX = width / 2f

        val all = title.toList()
        if (all.isEmpty()) {
            return TitlePlacement(
                chars = emptyList(),
                charSizePx = size,
                clamped = clamped,
                shrunk = false,
                truncated = false,
                truncatedCount = 0,
                blockCenterX = centerX,
                blockTopY = availableH / 2f,
            )
        }

        var shrunk = false
        var truncated = false
        var truncatedCount = 0

        // 超可用高：按「可用高 / 需求高」比例整体缩号，保持字块不出血。
        val neededH = all.size * size
        if (neededH > availableH) {
            val ratio = if (availableH > 0f) availableH / neededH else 0f
            size = size * ratio
            shrunk = true
        }

        // 缩号后仍低于下限：钳到下限；下限只管缩号路径，初始字号低于下限且放得下时原样保留。
        if (shrunk && size < minSize) {
            size = minSize
        }

        val capacity = if (availableH > 0f) floor(availableH / size).toInt().coerceAtLeast(0) else 0
        var kept = all
        if (capacity < all.size) {
            kept = all.take(capacity)
            truncated = true
            truncatedCount = all.size - kept.size
        }

        val blockH = kept.size * size
        val blockTopY = (availableH - blockH) / 2f
        val chars = kept.mapIndexed { i, ch ->
            PlacedTitleChar(
                index = i,
                char = ch,
                centerX = centerX,
                centerY = blockTopY + (i + 0.5f) * size,
            )
        }
        return TitlePlacement(
            chars = chars,
            charSizePx = size,
            clamped = clamped,
            shrunk = shrunk,
            truncated = truncated,
            truncatedCount = truncatedCount,
            blockCenterX = centerX,
            blockTopY = blockTopY,
        )
    }
}
