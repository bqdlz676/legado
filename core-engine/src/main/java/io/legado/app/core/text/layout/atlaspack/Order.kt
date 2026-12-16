package io.legado.app.core.text.layout.atlaspack

/**
 * 图集装箱前的字形排序：频率优先，常用字进首页；同频按高度降序、再按宽度
 * 降序、最后按 id 升序兜底。
 *
 * 〔全序口径〕四级键逐级比较，末级 id 升序保证同集合不同输入序排出的结果
 * 逐项相同；排序不依赖输入顺序，也不保留稳定排序的残余次序。
 */
object Order {

    /** 排序副本：返回新列表，不改入参。 */
    fun order(boxes: List<GlyphBox>): List<GlyphBox> =
        boxes.sortedWith(
            compareByDescending<GlyphBox> { it.freq }
                .thenByDescending { it.h }
                .thenByDescending { it.w }
                .thenBy { it.id },
        )
}
