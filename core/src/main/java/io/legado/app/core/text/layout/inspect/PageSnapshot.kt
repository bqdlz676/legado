package io.legado.app.core.text.layout.inspect

/**
 * 一页版面的几何摘要。
 *
 * 为什么自成一体：观感体检要被分页、脚注、图版等多个上游复用；若直接引用上游页模型，
 * 上游一改字段名体检就连坐。故本包只认这组最小几何字段，上游自行折算成 [PageSnapshot] 喂入。
 * 本件不 import 任何兄弟排版包，宽高单位一律像素，不出百分比。
 *
 * @property ordinal 页序（章内从 0 起）。
 * @property empty 空页标记：空页只占位，体检跳过且不计偏差，不抛空指针。
 * @property rect 版心矩形（版边内可印区）。
 * @property firstLineY 首行基线/行顶 y；无正文行记 0。
 * @property lastLineY 末行 y；无正文行记 0。
 * @property lineHeights 逐行高序列（px）；空页给空表。
 * @property marginLeft 版心左留白（px）。
 * @property marginRight 版心右留白（px）。
 * @property marginTop 版心上留白（px）。
 * @property marginBottom 版心底留白（px）。
 * @property noteAreaHeight 注区占用高（px）；无注记 0。
 * @property figures 本页图块列表。
 * @property fontSizes 本页出现过的字号集合（px）。
 */
data class PageSnapshot(
    val ordinal: Int,
    val empty: Boolean,
    val rect: Rect,
    val firstLineY: Float,
    val lastLineY: Float,
    val lineHeights: List<Float>,
    val marginLeft: Float,
    val marginRight: Float,
    val marginTop: Float,
    val marginBottom: Float,
    val noteAreaHeight: Float,
    val figures: List<FigureBlock>,
    val fontSizes: Set<Float>,
) {

    init {
        require(ordinal >= 0) { "ordinal 不可为负" }
        require(marginLeft >= 0f && marginRight >= 0f && marginTop >= 0f && marginBottom >= 0f) {
            "留白不可为负"
        }
        require(noteAreaHeight >= 0f) { "注区高不可为负" }
    }

    companion object {

        /**
         * 空页占位：几何全零、序列全空，[empty] 置 true。
         *
         * 为什么空页不抛：章末留白页、插页前的空白页是正常排面；体检链路不该因一页无内容
         * 整体崩掉，跳过责任在 [Inspector]。
         */
        fun empty(ordinal: Int): PageSnapshot = PageSnapshot(
            ordinal = ordinal,
            empty = true,
            rect = Rect(0f, 0f, 0f, 0f),
            firstLineY = 0f,
            lastLineY = 0f,
            lineHeights = emptyList(),
            marginLeft = 0f,
            marginRight = 0f,
            marginTop = 0f,
            marginBottom = 0f,
            noteAreaHeight = 0f,
            figures = emptyList(),
            fontSizes = emptySet(),
        )
    }
}

/** 版心矩形：左上原点 + 宽高，单位像素。 */
data class Rect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)

/** 单块图版在版心内的占位。 */
data class FigureBlock(
    val id: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
)
