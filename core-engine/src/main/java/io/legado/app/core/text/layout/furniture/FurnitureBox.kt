package io.legado.app.core.text.layout.furniture

/**
 * 家具矩形：页面坐标系 x 向右、y 向下，纯数值不可变；宽高只做几何结算，不绑字体。
 */
data class FurnitureRect(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    /** 右沿 = x + 宽。 */
    val right: Float get() = x + width

    /** 下沿 = y + 高。 */
    val bottom: Float get() = y + height

    /** 水平中线。 */
    val centerX: Float get() = x + width / 2f

    /** 垂直中线。 */
    val centerY: Float get() = y + height / 2f
}

/**
 * 对齐方位。
 *
 * 〔口径〕LEFT / CENTER / RIGHT 是页面绝对位；OUTER / INNER 随对开页侧别解析——
 * 奇数页（右页）外侧在右、内侧在左，偶数页（左页）反之；解析责任在页码落位与镜像件。
 */
enum class FurnitureAlign {
    LEFT, CENTER, RIGHT, OUTER, INNER
}

/**
 * 家具内容：章名 / 书名 / 页码 / 自定义文字。
 *
 * 〔为什么分密封类〕内容类别决定上层取什么文案回填；自定义文字自带原文，其余三类
 * 由排版层注入解析后文字，盒子本身不查数据源。
 */
sealed class FurnitureContent {

    /** 章名（书眉常用）。 */
    object ChapterName : FurnitureContent()

    /** 书名（书眉常用）。 */
    object BookTitle : FurnitureContent()

    /** 页码（页脚常用）。 */
    object PageNumber : FurnitureContent()

    /** 自定义文案；空白文案视同空盒，不占位。 */
    data class Custom(val text: String) : FurnitureContent()
}

/**
 * 书眉 / 页脚盒子：所在矩形、对齐方位、内容类别与解析后文字。
 *
 * 〔空盒口径〕内容缺解析文字或自定义文案为空白即视为空盒；空盒不占天头 / 地脚位置，
 * 版心行数不被它挤掉（见 [FurnitureSet.headerHeight] / [FurnitureSet.footerHeight]）。
 */
data class FurnitureBox(
    val rect: FurnitureRect,
    val align: FurnitureAlign,
    val content: FurnitureContent,
    val resolvedText: String? = null,
) {

    /** 是否空盒：空盒不占位、不参与镜像与统计。 */
    val isEmpty: Boolean
        get() = when (content) {
            is FurnitureContent.Custom -> content.text.isBlank()
            else -> resolvedText.isNullOrBlank()
        }

    companion object {

        /** 构造书眉盒。 */
        fun header(
            rect: FurnitureRect,
            align: FurnitureAlign,
            content: FurnitureContent,
            resolvedText: String? = null,
        ): FurnitureBox = FurnitureBox(rect, align, content, resolvedText)

        /** 构造页脚盒。 */
        fun footer(
            rect: FurnitureRect,
            align: FurnitureAlign,
            content: FurnitureContent,
            resolvedText: String? = null,
        ): FurnitureBox = FurnitureBox(rect, align, content, resolvedText)
    }
}

/**
 * 页面家具总成：书眉盒、页脚盒、书眉线；[pageRect] 供对开镜像翻转定位。
 *
 * 〔口径〕本件只持有几何与类别，不做绘制；header / footer 为 null 或空盒时对应带
 * 高度计 0，版心按剩余天头 / 地脚排正文。
 */
data class FurnitureSet(
    val pageRect: FurnitureRect,
    val header: FurnitureBox? = null,
    val footer: FurnitureBox? = null,
    val line: HeaderLine? = null,
) {

    /** 天头占位高：空书眉不占位。 */
    val headerHeight: Float
        get() = header?.takeUnless { it.isEmpty }?.rect?.height ?: 0f

    /** 地脚占位高：空页脚不占位。 */
    val footerHeight: Float
        get() = footer?.takeUnless { it.isEmpty }?.rect?.height ?: 0f
}
