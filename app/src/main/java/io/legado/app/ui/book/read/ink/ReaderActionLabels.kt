package io.legado.app.ui.book.read.ink

/**
 * 阅读页单件动作槽位 → 读屏播报标签（纯 JVM，与 [ReaderActionIcons] 一一对应）。
 *
 * 图标矢量归 [ReaderActionIcons]；本件只出 TalkBack 文本替代：图标型控件无可见文字时，
 * 由语义树播报本标签。标签不进视觉绘制，枚举封闭四枚一一对应，不收尾兜底。
 *
 * 二阶影响：
 *  - 图标换肤 / 换矢量不改播报口径，标签与图标槽位在同一枚举上映射；
 *  - 标签互异非空，避免同一控件被念成空白或槽位代号。
 */
object ReaderActionLabels {

    /** 槽位 → 读屏标签；枚举封闭，四枚一一对应。 */
    fun labelFor(action: ReaderAction): String = when (action) {
        ReaderAction.ANNOTATE -> "批注"
        ReaderAction.THEME_SWATCH -> "主题色块"
        ReaderAction.TOGGLE_LAYOUT -> "古今排版切换"
        ReaderAction.PAINT -> "画板"
    }

    /** 四槽位按枚举顺序陈列的标签清单，供单测断言枚数与互异。 */
    val ordered: List<String> = ReaderAction.entries.map { labelFor(it) }
}
