package io.legado.app.core.text.layout.gloss

/**
 * 级联裁决后的注疏条目：嵌套父子关系、裁决层级、绝对缩进、回退留痕。
 *
 * @property block 原始块；坏块原样保留，不进父子链。
 * @property depth 裁决后层级（1..3）；孤父块回退为 1。
 * @property parentIndex 父块在裁决后列表中的序号；顶层或坏块为 null。
 * @property indentPx 绝对缩进（px）= (depth - 1) * 每级缩进增量。
 * @property reparented 父块缺失被退到 1 级；true 表示输入层级链断了一截。
 * @property invalid 透传块自身坏块标记。
 */
data class CascadeEntry(
    val block: GlossBlock,
    val depth: Int,
    val parentIndex: Int?,
    val indentPx: Int,
    val reparented: Boolean,
    val invalid: Boolean,
)

/**
 * 注疏级联：按区间嵌套排序，累加每块绝对缩进；父块未关闭时子块缩进基于父块，
 * 父链断裂的孤块退到 1 级并留痕。
 *
 * 为什么用区间栈而不是裸层级号：同层注疏在书里前后并列，只看 level 会把并列块误判成
 * 父子；区间 [charStart, charEnd) 包含关系才是嵌套的唯一事实源。
 */
object Cascade {

    /**
     * @param blocks 输入块列表；顺序不做要求，内部按起点排序。
     * @param indentPerLevelPx 每级缩进增量（px）。
     */
    fun cascade(blocks: List<GlossBlock>, indentPerLevelPx: Int): List<CascadeEntry> {
        val ordered = blocks.withIndex()
            .sortedWith(compareBy({ it.value.charStart }, { -it.value.charEnd }, { it.index }))
            .map { it.value }

        val entries = ArrayList<CascadeEntry>(ordered.size)
        // 栈：当前仍未关闭的有效条目在 entries 中的下标；父块未关闭前子块挂在其下。
        val open = ArrayList<Int>()

        ordered.forEach { block ->
            if (block.invalid) {
                entries += CascadeEntry(
                    block = block,
                    depth = GlossLevel.MIN_DEPTH,
                    parentIndex = null,
                    indentPx = 0,
                    reparented = false,
                    invalid = true,
                )
                return@forEach
            }

            // 闭栈：终点不晚于本块起点的父块已收束，不再是本块祖先。
            while (open.isNotEmpty() && entries[open.last()].block.charEnd <= block.charStart) {
                open.removeAt(open.lastIndex)
            }

            val requestedDepth = block.level.coerceIn(GlossLevel.MIN_DEPTH, GlossLevel.MAX_DEPTH)
            val parent = open.lastOrNull()?.let { entries[it] }

            var depth = requestedDepth
            var parentIndex: Int? = parent?.let { open.last() }
            var reparented = false

            when {
                parent == null -> {
                    // 无开放父块：请求层级 >1 即父链断裂，退到 1 级。
                    if (requestedDepth > GlossLevel.MIN_DEPTH) {
                        depth = GlossLevel.MIN_DEPTH
                        reparented = true
                        parentIndex = null
                    }
                }

                requestedDepth == parent.depth + 1 -> {
                    // 正常嵌套：子块紧贴父块下一级，缩进基于父块累加。
                }

                requestedDepth <= parent.depth -> {
                    // 回到祖先层：弹栈到匹配层级，挂到对应祖先名下；找不到则退 1 级。
                    while (open.isNotEmpty() && entries[open.last()].depth >= requestedDepth) {
                        open.removeAt(open.lastIndex)
                    }
                    val ancestor = open.lastOrNull()?.let { entries[it] }
                    parentIndex = ancestor?.let { open.last() }
                    if (ancestor == null && requestedDepth > GlossLevel.MIN_DEPTH) {
                        depth = GlossLevel.MIN_DEPTH
                        reparented = true
                    }
                }

                else -> {
                    // 跳级嵌套（如父 1、子直标 3）：缺中间父块，按孤父块退 1 级。
                    depth = GlossLevel.MIN_DEPTH
                    reparented = true
                    parentIndex = null
                }
            }

            val indent = (depth - 1) * indentPerLevelPx
            entries += CascadeEntry(block, depth, parentIndex, indent, reparented, invalid = false)
            open += entries.lastIndex
        }
        return entries
    }
}
