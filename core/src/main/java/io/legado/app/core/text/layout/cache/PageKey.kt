package io.legado.app.core.text.layout.cache

/**
 * 阅读位置引用：章节序号 + 章内页序号。
 *
 * 为什么不带版式指纹：引用只描述「书内第几章第几页」，指纹是排版结果的几何身份，
 * 由 [PageKey] 在缓存键上叠加；预取规划与边界裁剪只按引用做，避免把版式状态漏进导航层。
 */
data class PageRef(val chapterIndex: Int, val pageOrdinal: Int)

/**
 * 版式指纹：决定一页几何结果的全部排版参数快照。
 *
 * 为什么缓存键里必须带指纹：字号、行距、版心宽高、分栏数、竖排标记任一项变化，
 * 同一章同一序号的页都会被重新分页——行数、行界、栏位全部改变；旧页缓存若继续命中，
 * 渲染层会拿到几何已失效的旧结果。指纹拼进缓存键后，新参数下的查询天然匹配不到旧条目，
 * 旧缓存随键不命中而整批失效，不需要上层逐页清理；这也是改字号后旧页必须整批作废的落点。
 *
 * @property fontSizePx 字号（px，渲染层度量归一后注入）。
 * @property lineSpacing 行距系数（与单行高相乘的系数，≥ 0）。
 * @property contentWidth 版心宽（px，扣除边距后可排宽度）。
 * @property contentHeight 版心高（px，扣除边距 / 页眉页脚后可排高度）。
 * @property columnCount 分栏数；1 = 单栏，横竖排共用。
 * @property vertical 是否竖排；竖排走列向填字，页界与横排不同。
 */
data class LayoutFingerprint(
    val fontSizePx: Int,
    val lineSpacing: Float,
    val contentWidth: Int,
    val contentHeight: Int,
    val columnCount: Int,
    val vertical: Boolean,
) {
    /**
     * 稳定指纹串：字段顺序固定，分隔符取数值 / 布尔不会出现的 `|`；
     * 同参数两次拼出同一串，可直接作缓存键分量与失效比对依据。
     */
    fun toFingerprint(): String =
        "$fontSizePx|$lineSpacing|$contentWidth|$contentHeight|$columnCount|$vertical"
}

/**
 * 分页缓存键：章节序号 + 章内页序号 + 版式指纹。
 *
 * @property chapterIndex 章节序号（全书阅读序）。
 * @property pageOrdinal 章内页序号，从 0 起。
 * @property layoutFingerprint [LayoutFingerprint.toFingerprint] 产物。
 */
data class PageKey(
    val chapterIndex: Int,
    val pageOrdinal: Int,
    val layoutFingerprint: String,
) {
    /** 引用部分：去掉指纹后的书内位置，供预取跳过已缓存条目比对。 */
    val ref: PageRef get() = PageRef(chapterIndex, pageOrdinal)

    companion object {
        /** 由排版参数快照直接组装缓存键。 */
        fun of(
            chapterIndex: Int,
            pageOrdinal: Int,
            fingerprint: LayoutFingerprint,
        ): PageKey = PageKey(chapterIndex, pageOrdinal, fingerprint.toFingerprint())
    }
}
