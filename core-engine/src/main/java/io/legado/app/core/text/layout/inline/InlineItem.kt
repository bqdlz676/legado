package io.legado.app.core.text.layout.inline

/**
 * 行内元素分类：正文串 / 图占位 / 表格占位 / 注锚 / 空白 / 分隔线。
 *
 * 为什么分六档：切片与续接按档裁决——正文可按字宽再切，占位整块不切；
 * 空白与分隔线不排实字，但要在覆盖校验里占住自己的序号槽，不能被当成漏字。
 */
enum class InlineKind {
    BODY,
    IMAGE,
    TABLE,
    NOTE_ANCHOR,
    SPACE,
    DIVIDER,
}

/**
 * 一个行内元素（不可变）。
 *
 * @property kind 分类，决定能否再切、占几行高。
 * @property startOrdinal 覆盖区间起点（含）。区间取半开口径 [startOrdinal, endOrdinal)：
 *   端点相接不算重叠，覆盖校验按半开区间比对，省掉端点 ±1 的二义性。
 * @property endOrdinal 覆盖区间终点（不含）。
 * @property rows 占行数；正文恒为 1，占位按自身高度折算成正文行的倍数。
 * @property text 正文原文；占位 / 空白 / 分隔线为空串。绘图素材、链接键、注号
 *   都不在本件存，归上层接线模型。
 */
data class InlineItem(
    val kind: InlineKind,
    val startOrdinal: Int,
    val endOrdinal: Int,
    val rows: Int = 1,
    val text: String = "",
) {

    /** 覆盖槽数（半开区间长）；占位在序号轴上各占 1 槽，真实宽度折算归度量层。 */
    val length: Int get() = endOrdinal - startOrdinal

    /** 是否允许按字宽续切：只有正文串可再切，占位整块不动。 */
    val splittable: Boolean get() = kind == InlineKind.BODY

    companion object {

        /** 正文串条目；rows 固定 1，避免调用方把正文误标成多行高。 */
        fun body(text: String, startOrdinal: Int, endOrdinal: Int): InlineItem =
            InlineItem(InlineKind.BODY, startOrdinal, endOrdinal, rows = 1, text = text)

        /** 占位条目（图 / 表 / 注锚 / 空白 / 分隔线）；rows 至少 1，不允许零行占位。 */
        fun placeholder(
            kind: InlineKind,
            startOrdinal: Int,
            endOrdinal: Int,
            rows: Int,
        ): InlineItem =
            InlineItem(kind, startOrdinal, endOrdinal, rows = rows.coerceAtLeast(1), text = "")
    }
}
