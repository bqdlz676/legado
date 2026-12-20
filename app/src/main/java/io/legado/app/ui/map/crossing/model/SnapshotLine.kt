package io.legado.app.ui.map.crossing.model

/**
 * 增量追加的不可变快照链（纯 JVM）。
 *
 * 为什么需要它：壳层历史链原先每回合 `history + next` 整表拷贝追加，长局累计 O(n²) 列表分配。
 * 本类型对外仍是只读 [List]，消费端（分支对比装配、结算弹层、反馈提示）按列表口径取值不受影响；
 * 追加只新建一个尾部节点指向前序节点，不拷贝旧链。
 *
 * 不变量：节点不可变，旧链实例在新链替换后不再被后续追加改写——对比装配在开面板时拿到的
 * 是冻结快照线，后续回合不会长进这条对照线。随机访问沿链回退取节点（链长上限即战役回合数，
 * 规模可控）；迭代器一次收集成表后回序，不在调用方逐节点回退。
 */
class SnapshotLine private constructor(
    private val tail: Node?,
    override val size: Int,
) : List<TurnSnapshot> {

    private class Node(val snapshot: TurnSnapshot, val prev: Node?)

    constructor(first: TurnSnapshot) : this(Node(first, null), 1)

    /** 尾部追加一份新快照：新节点指向前序节点，旧链不被改写。 */
    fun append(next: TurnSnapshot): SnapshotLine = SnapshotLine(Node(next, tail), size + 1)

    /** 换仗 / 重置：清掉旧链，以首份快照另起一条新链。 */
    fun reset(first: TurnSnapshot): SnapshotLine = SnapshotLine(Node(first, null), 1)

    private fun nodeAt(index: Int): Node {
        var node = tail ?: throw IndexOutOfBoundsException("empty snapshot line")
        var steps = size - 1 - index
        while (steps-- > 0) {
            node = node.prev ?: throw IndexOutOfBoundsException(index)
        }
        return node
    }

    override fun get(index: Int): TurnSnapshot {
        if (index < 0 || index >= size) throw IndexOutOfBoundsException(index)
        return nodeAt(index).snapshot
    }

    override fun iterator(): Iterator<TurnSnapshot> {
        val collected = ArrayList<TurnSnapshot>(size)
        var node = tail
        while (node != null) {
            collected += node.snapshot
            node = node.prev
        }
        collected.reverse()
        return collected.iterator()
    }

    // Kotlin 的 List 接口把这些查询成员声明为抽象（不走 java.util.List 默认实现），必须逐个补全；
    // 只读查询统一走 get/iterator，语义与 ArrayList 等价（含越界与包含判定），不引入第二份存储。
    override fun isEmpty(): Boolean = size == 0

    override fun contains(element: TurnSnapshot): Boolean = indexOf(element) >= 0

    override fun containsAll(elements: Collection<TurnSnapshot>): Boolean = elements.all { contains(it) }

    override fun indexOf(element: TurnSnapshot): Int {
        for (i in 0 until size) if (get(i) == element) return i
        return -1
    }

    override fun lastIndexOf(element: TurnSnapshot): Int {
        for (i in size - 1 downTo 0) if (get(i) == element) return i
        return -1
    }

    // 按 List 语义判等：与任一 List 实现同为 List 且逐位相等即相等；hashCode 沿用 List 口径
    // （1 起始，逐元素 31 乘加），等值实例进哈希表 / Compose 状态容器时口径一致。
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is List<*>) return false
        if (size != other.size) return false
        for (i in 0 until size) {
            if (this[i] != other[i]) return false
        }
        return true
    }

    override fun hashCode(): Int {
        var hash = 1
        for (element in this) {
            hash = 31 * hash + element.hashCode()
        }
        return hash
    }

    override fun listIterator(): ListIterator<TurnSnapshot> = subList(0, size).listIterator()

    override fun listIterator(index: Int): ListIterator<TurnSnapshot> = subList(0, size).listIterator(index)

    override fun subList(fromIndex: Int, toIndex: Int): List<TurnSnapshot> {
        if (fromIndex < 0 || toIndex > size || fromIndex > toIndex) {
            throw IndexOutOfBoundsException("fromIndex: $fromIndex, toIndex: $toIndex, size: $size")
        }
        return (fromIndex until toIndex).map { get(it) }
    }

    override fun toString(): String = joinToString { it.turn.toString() }
}
