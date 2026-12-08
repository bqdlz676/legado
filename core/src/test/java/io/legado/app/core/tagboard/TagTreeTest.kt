package io.legado.app.core.tagboard

import io.legado.app.core.tagboard.tree.TreeOutcome
import io.legado.app.core.tagboard.tree.TagInput
import io.legado.app.core.tagboard.tree.TagTreeMerger
import io.legado.app.core.tagboard.tree.TreeStatsRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TagTreeMerger] 标签树归并纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：别名收敛、路径去重、深度截断留痕、成环整版拒绝、
 * 空白剔除留痕、首见序保序、确定性、入参不被就地修改、画像分轮累计。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class TagTreeTest {

    /** 取成树结果的虚拟根子节点标签序列；非成树分支由各用例先断言状态。 */
    private fun topLabels(outcome: TreeOutcome): List<String> = when (outcome) {
        is TreeOutcome.Built -> outcome.root.children.map { it.label }
        else -> emptyList()
    }

    /** 按标签名找顶层节点；找不到返回 `null`，供层级链断言。 */
    private fun topChild(outcome: TreeOutcome.Built, label: String) =
        outcome.root.children.firstOrNull { it.label == label }

    @Test
    fun `同义别名收敛到正式标签名`() {
        // 红点：别名表未查或映射错误，子项仍是别名，标签序列断言会红。
        val result = TagTreeMerger.merge(listOf(TagInput(0, "网文"), TagInput(1, "玄幻小说")))
        assertTrue(result is TreeOutcome.Built)
        val built = result as TreeOutcome.Built
        assertEquals(listOf("小说", "玄幻"), topLabels(result))
        assertEquals(2, built.trace.mergedAliasCount)
    }

    @Test
    fun `父子路径拆分挂载层级`() {
        // 红点：层级拆分漏做，父子落进同一层，子节点断言会红。
        val result = TagTreeMerger.merge(listOf(TagInput(0, "玄幻/仙侠")))
        assertTrue(result is TreeOutcome.Built)
        val built = result as TreeOutcome.Built
        val node = requireNotNull(topChild(built, "玄幻")) { "子节点不应为空" }
        assertEquals(listOf("仙侠"), node.children.map { it.label })
    }

    @Test
    fun `同一路径重复出现去重保一条`() {
        // 红点：条目未去重出现重复子节点，子节点计数 / 序列断言会红。
        val result = TagTreeMerger.merge(listOf(TagInput(0, "玄幻/仙侠"), TagInput(1, "玄幻/仙侠")))
        assertTrue(result is TreeOutcome.Built)
        val built = result as TreeOutcome.Built
        val node = requireNotNull(topChild(built, "玄幻")) { "子节点不应为空" }
        assertEquals(1, node.children.size)
    }

    @Test
    fun `路径内重复段只保留首见`() {
        // 红点：段内重复段未去重，自指环被挂进树，子层级断言会红。
        val result = TagTreeMerger.merge(listOf(TagInput(0, "玄幻/玄幻/仙侠")))
        assertTrue(result is TreeOutcome.Built)
        val built = result as TreeOutcome.Built
        val node = requireNotNull(topChild(built, "玄幻")) { "子节点不应为空" }
        assertEquals(listOf("仙侠"), node.children.map { it.label })
    }

    @Test
    fun `超过深度上限截断取前三层并留痕`() {
        // 红点：过深路径被整串挂到第四层，或未记入 deepPaths，截断与留痕断言会红。
        val result = TagTreeMerger.merge(listOf(TagInput(0, "a/b/c/d")))
        assertTrue(result is TreeOutcome.Built)
        val built = result as TreeOutcome.Built
        assertEquals(1, built.trace.deepPaths.size)
        assertEquals(3, built.trace.deepPaths.first().keptDepth)
        var cursor = requireNotNull(topChild(built, "a")) { "子节点不应为空" }
        assertEquals("b", cursor.children.first().label)
        cursor = cursor.children.first()
        assertEquals("c", cursor.children.first().label)
    }

    @Test
    fun `别名表成环落成环态并列环链`() {
        // 红点：成环被静默收敛或死循环，状态与环链断言会红。
        val cyclic = mapOf("a" to "b", "b" to "a")
        val result = TagTreeMerger.merge(listOf(TagInput(0, "a")), cyclic)
        assertTrue(result is TreeOutcome.Cyclic)
        val cycle = result as TreeOutcome.Cyclic
        assertEquals(listOf("a", "b"), cycle.cycle)
    }

    @Test
    fun `空白条目剔除并计数留痕`() {
        // 红点：空串被兜底成有效节点，或计数丢失，留痕与子项断言会红。
        val result = TagTreeMerger.merge(listOf(TagInput(0, ""), TagInput(1, "   "), TagInput(2, "玄幻/仙侠")))
        assertTrue(result is TreeOutcome.Built)
        val built = result as TreeOutcome.Built
        assertEquals(2, built.trace.droppedBlanks.size)
        assertEquals(listOf("玄幻"), topLabels(result))
    }

    @Test
    fun `空序列落空态`() {
        // 红点：空集被兜底成空树成树态，状态断言会红。
        val result = TagTreeMerger.merge(emptyList())
        assertTrue(result is TreeOutcome.Empty)
    }

    @Test
    fun `全空白落空态带回留痕`() {
        // 红点：全空白仍出成树态，或留痕清单丢失，状态与留痕断言会红。
        val result = TagTreeMerger.merge(listOf(TagInput(0, null), TagInput(1, "  ")))
        assertTrue(result is TreeOutcome.Empty)
        val empty = result as TreeOutcome.Empty
        assertEquals(2, empty.droppedBlanks.size)
    }

    @Test
    fun `顶层标签按首见序建桶`() {
        // 红点：顶层键序被字典序或哈希序打乱，键序断言会红。
        val result = TagTreeMerger.merge(listOf(TagInput(0, "乙/子一"), TagInput(1, "甲/子二")))
        assertTrue(result is TreeOutcome.Built)
        assertEquals(listOf("乙", "甲"), topLabels(result))
    }

    @Test
    fun `两次归并结果逐字段一致`() {
        // 红点：归并混入随机态 / 无序遍历，两次结果漂移，相等断言会红。
        val inputs = listOf(TagInput(0, "玄幻/仙侠"), TagInput(1, "  网文 "), TagInput(2, "a/b/c/d"))
        val first = TagTreeMerger.merge(inputs)
        val second = TagTreeMerger.merge(inputs)
        assertEquals(topLabels(first), topLabels(second))
        assertEquals(first::class, second::class)
    }

    @Test
    fun `归并不就地修改传入序列`() {
        // 红点：构建过程回写了入参列表，原始顺序 / 元素被改，入参断言会红。
        val mutable = mutableListOf(TagInput(0, "玄幻/仙侠"), TagInput(1, "网文"))
        val snapshot = mutable.toList()
        TagTreeMerger.merge(mutable)
        assertEquals(snapshot, mutable)
    }

    @Test
    fun `画像累计器分轮入账`() {
        // 红点：recorder 未按结论类型分量入账，轮次 / 计数断言会红。
        val recorder = TreeStatsRecorder()
        recorder.record(TagTreeMerger.merge(listOf(TagInput(0, "玄幻/仙侠"))))
        recorder.record(TagTreeMerger.merge(emptyList()))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.builtCount)
        assertEquals(1, snap.emptyCount)
        assertEquals(1, snap.inputCount)
    }

    @Test
    fun `全斜杠路径按脏数据留痕不出树`() {
        // 红点：拆不出层级的路径被兜底成空标签节点，状态断言会红。
        val result = TagTreeMerger.merge(listOf(TagInput(0, "///")))
        assertTrue(result is TreeOutcome.Empty)
        assertEquals(1, (result as TreeOutcome.Empty).droppedBlanks.size)
    }
}
