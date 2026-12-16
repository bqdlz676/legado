package io.legado.app.core.text.layout.prefetch

/**
 * 预取定位键：章序号 + 章内页序号。
 *
 * 为什么独立成键：预取、预算、取消、淘汰四处都要按同一身份去重与比对；身份只由两个序号构成，
 * 不挂章节对象或页面对象，避免在跨章迁移时引用漂移。任一序号 <0 即 [invalid]，上层应先过滤
 * 再参与预算。
 *
 * @property chapterIndex 章序号；<0 视为非法键。
 * @property pageOrdinal 章内页序号；<0 视为非法键。
 */
data class PrefetchKey(
    val chapterIndex: Int,
    val pageOrdinal: Int,
) {

    /** 任一序号为负即非法；合法键的比较与去重才允许进入调度。 */
    val invalid: Boolean get() = chapterIndex < 0 || pageOrdinal < 0

    /**
     * 是否与 other 同章。
     *
     * 为什么双端都判非法：非法键的章序号可能只是占位，拿占位序号去撞同章会误加成；
     * 任一端非法即视为不同章。
     */
    fun sameChapterAs(other: PrefetchKey): Boolean =
        !invalid && !other.invalid && chapterIndex == other.chapterIndex

    /** 去重稳定串：形如 "c:p"。只作集合键与日志，不参与排序，显示文案归上层。 */
    fun stableString(): String = "$chapterIndex:$pageOrdinal"
}
