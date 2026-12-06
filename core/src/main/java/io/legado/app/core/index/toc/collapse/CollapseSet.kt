package io.legado.app.core.index.toc.collapse

/**
 * 折叠节点章序集合（不可变）：add / remove / toggle 均返回新集合，不就地改动原集合。
 *
 * 为什么归 core/index：折叠态是「哪些章序的子树隐藏」的纯集合裁决，可在纯 JVM 下单测；
 * 本件不读时钟 / 网络、不持久化、不持有视图状态，不引用平台包与视觉层包。持久化编解码归
 * [CollapsePersist]，可见行折叠裁决归上层展平件。
 *
 * 〔口径冻结〕章序 < 0 视为非法回源键：add 忽略、remove 视为本就不在集合内、toggle 不翻转，
 * 不抛运行时异常；空集合由 [empty] 给出，禁 `null` 兜底。
 */
class CollapseSet private constructor(val collapsedChapterNos: Set<Int>) {

    /** 章序是否在折叠集合内；非法章序恒为 false。 */
    fun isCollapsed(chapterNo: Int): Boolean = chapterNo >= 0 && chapterNo in collapsedChapterNos

    /** 加入折叠；已在集合内或章序非法时返回原集合（幂等）。 */
    fun add(chapterNo: Int): CollapseSet {
        if (chapterNo < 0 || chapterNo in collapsedChapterNos) return this
        return CollapseSet(collapsedChapterNos + chapterNo)
    }

    /** 移出折叠；本就不在集合内或章序非法时返回原集合（幂等）。 */
    fun remove(chapterNo: Int): CollapseSet {
        if (chapterNo < 0 || chapterNo !in collapsedChapterNos) return this
        return CollapseSet(collapsedChapterNos - chapterNo)
    }

    /** 翻转折叠态：在则移出，不在则加入；非法章序返回原集合。 */
    fun toggle(chapterNo: Int): CollapseSet =
        if (isCollapsed(chapterNo)) remove(chapterNo) else add(chapterNo)

    /** 有序章序列表：供持久化编解码与展示计数，顺序固定升序，避免哈希序漂移。 */
    fun toSortedList(): List<Int> = collapsedChapterNos.sorted()

    /** 集合是否为空。 */
    fun isEmpty(): Boolean = collapsedChapterNos.isEmpty()

    companion object {
        /** 空折叠集合。 */
        fun empty(): CollapseSet = CollapseSet(emptySet())

        /** 由章序列表构造；负数过滤、去重，顺序不影响集合语义。 */
        fun of(vararg chapterNos: Int): CollapseSet =
            CollapseSet(chapterNos.filter { it >= 0 }.toSet())
    }
}
