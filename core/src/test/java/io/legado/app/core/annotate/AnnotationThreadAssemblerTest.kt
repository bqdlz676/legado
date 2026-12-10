package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.Assembled
import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.CycleRejected
import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.Failed
import io.legado.app.core.annotate.AnnotationThreadState.MAX_DEPTH
import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.OverDepthRejected
import io.legado.app.core.annotate.AnnotationThreadState.ThreadInput
import io.legado.app.core.annotate.AnnotationThreadState.ThreadNode
import io.legado.app.core.annotate.AnnotationThreadState.ThreadAssemblyState.WithOrphans
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationThreadAssembler] 批注回复线程装配单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按父引用挂树、悬空父进孤儿清单不丢弃、环引用带路径拒绝、超深整树
 * 拒绝、同级时间升序（同时间标识升序）、重复 / 空白标识失败、空输入返回空树；每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class AnnotationThreadAssemblerTest {

    /** 夹具快捷构造输入节点；默认时间 1_000，便于逐条覆盖父引用与时间排序。 */
    private fun input(
        id: String,
        parentId: String? = null,
        timestamp: Long = 1_000L,
    ): ThreadInput = ThreadInput(id = id, parentId = parentId, timestamp = timestamp)

    /** 递归摊平树内标识序列（前序），用于两棵树是否同构的次序比对。 */
    private fun flatten(node: ThreadNode): List<String> =
        listOf(node.id) + node.children.flatMap { flatten(it) }

    /** 摊平多棵根树的标识序列。 */
    private fun flattenAll(roots: List<ThreadNode>): List<String> =
        roots.flatMap { flatten(it) }

    @Test
    fun `正常建树根节点与子节点挂接正确`() {
        // 红点：父引用挂错、根判定错位、或子节点丢失，roots 条数 / 层级断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(
                input("r1", null, timestamp = 1_000L),
                input("r2", "r1", timestamp = 1_100L),
                input("r3", "r1", timestamp = 1_200L),
            ),
        )
        val assembled = state as Assembled
        assertEquals(1, assembled.rootCount)
        assertEquals(1, assembled.maxDepth)
        assertEquals(listOf("r1"), assembled.roots.map { it.id })
        val root = assembled.roots.first()
        assertEquals(0, root.level)
        assertEquals(listOf("r2", "r3"), root.children.map { it.id })
    }

    @Test
    fun `父缺失回复及其子孙进孤儿清单保留不丢弃`() {
        // 红点：悬空回复被静默丢弃、或被猜挂到某棵根树下；父为孤儿的子孙若漏进孤儿清单也算红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(
                input("r1", null, timestamp = 1_000L),
                input("x1", "missing", timestamp = 1_100L),
                input("y1", "x1", timestamp = 1_200L),
            ),
        )
        val orphaned = state as WithOrphans
        assertEquals(listOf("x1", "y1"), orphaned.orphans.map { it.id })
        assertEquals(1, orphaned.roots.size)
        assertEquals("r1", orphaned.roots.first().id)
    }

    @Test
    fun `环引用拒绝并携带完整环路径`() {
        // 红点：成环被并入孤儿桶、或环路径截断缺首尾重复节点，类型与路径断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(
                input("a", null, timestamp = 1_000L),
                input("b", "d", timestamp = 1_100L),
                input("c", "b", timestamp = 1_200L),
                input("d", "c", timestamp = 1_300L),
            ),
        )
        val rejected = state as CycleRejected
        assertEquals(listOf("b", "d", "c", "b"), rejected.cyclePath)
        assertTrue(rejected.reason.isNotBlank())
        assertTrue(state !is WithOrphans)
    }

    @Test
    fun `自指环按环引用拒绝路径回写自身两次`() {
        // 红点：自指被当成孤儿、或路径只回写一个标识，类型 / 路径断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(input("s", "s", timestamp = 1_000L)),
        )
        val rejected = state as CycleRejected
        assertEquals(listOf("s", "s"), rejected.cyclePath)
    }

    @Test
    fun `层级超过上限整树落超深拒绝`() {
        // 红点：超限深层被静默截断挂树、或上限常量被改，类型 / 实测层级断言会红。
        val chain = (0..MAX_DEPTH + 1).map { n ->
            val id = "d$n"
            val parent = if (n == 0) null else "d${n - 1}"
            input(id, parent, timestamp = 1_000L + n)
        }
        val state = AnnotationThreadAssembler.assemble(chain)
        val rejected = state as OverDepthRejected
        assertEquals("d${MAX_DEPTH + 1}", rejected.offendingId)
        assertEquals(MAX_DEPTH + 1, rejected.depth)
        assertEquals(MAX_DEPTH, rejected.limit)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `同级子节点按发言时间升序排列`() {
        // 红点：同级按输入原序或时间倒序排，children 次序断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(
                input("root", null, timestamp = 1_000L),
                input("late", "root", timestamp = 1_300L),
                input("early", "root", timestamp = 1_100L),
                input("mid", "root", timestamp = 1_200L),
            ),
        )
        val assembled = state as Assembled
        assertEquals(listOf("early", "mid", "late"), assembled.roots.first().children.map { it.id })
    }

    @Test
    fun `重复标识拒绝落失败态`() {
        // 红点：重复 id 被静默去重挂树，类型 / 原因断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(
                input("dup", null, timestamp = 1_000L),
                input("dup", "dup", timestamp = 1_100L),
            ),
        )
        val failed = state as Failed
        assertTrue(failed.reason.contains("dup"))
    }

    @Test
    fun `空输入返回空树`() {
        // 红点：空输入落失败态或非空根树，rootCount / maxDepth 断言会红。
        val state = AnnotationThreadAssembler.assemble(emptyList())
        val assembled = state as Assembled
        assertEquals(0, assembled.rootCount)
        assertEquals(-1, assembled.maxDepth)
        assertTrue(assembled.roots.isEmpty())
    }

    @Test
    fun `单条回复为零层级根节点`() {
        // 红点：单节点被错判为子节点或层级计成 1，层级 / 根判定断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(input("only", null, timestamp = 1_000L)),
        )
        val assembled = state as Assembled
        assertEquals(1, assembled.rootCount)
        assertEquals(0, assembled.maxDepth)
        assertEquals(0, assembled.roots.first().level)
        assertTrue(assembled.roots.first().children.isEmpty())
    }

    @Test
    fun `父子跨越两层以上层级逐层递增`() {
        // 红点：跨层挂接丢失中间层、或层级未逐层 +1，层级断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(
                input("g1", null, timestamp = 1_000L),
                input("g2", "g1", timestamp = 1_100L),
                input("g3", "g2", timestamp = 1_200L),
            ),
        )
        val assembled = state as Assembled
        assertEquals(2, assembled.maxDepth)
        val root = assembled.roots.first()
        val child = root.children.first()
        val grandchild = child.children.first()
        assertEquals(0, root.level)
        assertEquals(1, child.level)
        assertEquals(2, grandchild.level)
    }

    @Test
    fun `孤儿后续补齐父节点可重新挂树`() {
        // 红点：补齐父后旧孤儿仍滞留孤儿清单、或父未成为根，孤儿数 / 树结构断言会红。
        val first = AnnotationThreadAssembler.assemble(
            listOf(input("child", "parent", timestamp = 1_000L)),
        )
        val firstOrphan = first as WithOrphans
        assertEquals(1, firstOrphan.orphans.size)

        val second = AnnotationThreadAssembler.assemble(
            listOf(
                input("parent", null, timestamp = 900L),
                input("child", "parent", timestamp = 1_000L),
            ),
        )
        val assembled = second as Assembled
        assertEquals(1, assembled.rootCount)
        assertEquals(listOf("parent", "child"), flattenAll(assembled.roots))
    }

    @Test
    fun `乱序输入装配结果与有序输入同构`() {
        // 红点：装配依赖输入顺序（排序未在入口内完成），两组摊平序列断言会红。
        val ordered = AnnotationThreadAssembler.assemble(
            listOf(
                input("r1", null, timestamp = 1_000L),
                input("r2", "r1", timestamp = 1_100L),
                input("r3", "r1", timestamp = 1_200L),
            ),
        )
        val shuffled = AnnotationThreadAssembler.assemble(
            listOf(
                input("r3", "r1", timestamp = 1_200L),
                input("r1", null, timestamp = 1_000L),
                input("r2", "r1", timestamp = 1_100L),
            ),
        )
        assertEquals(flattenAll((ordered as Assembled).roots), flattenAll((shuffled as Assembled).roots))
    }

    @Test
    fun `同一输入重复装配结果幂等一致`() {
        // 红点：装配就地改动入参或引入时钟 / 随机次序，两次结果摊平序列断言会红。
        val inputs = listOf(
            input("r1", null, timestamp = 1_000L),
            input("r2", "r1", timestamp = 1_100L),
            input("r3", null, timestamp = 1_200L),
        )
        val first = AnnotationThreadAssembler.assemble(inputs) as Assembled
        val second = AnnotationThreadAssembler.assemble(inputs) as Assembled
        assertEquals(first.rootCount, second.rootCount)
        assertEquals(first.maxDepth, second.maxDepth)
        assertEquals(flattenAll(first.roots), flattenAll(second.roots))
    }

    @Test
    fun `空白标识拒绝落失败态`() {
        // 红点：空白标识被赋默认身份挂树，类型断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(input("  ", null, timestamp = 1_000L)),
        )
        assertTrue(state is Failed)
    }

    @Test
    fun `成环回复不进入孤儿清单`() {
        // 红点：环引用与悬空父口径混为一桶，状态类型断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(
                input("p", "q", timestamp = 1_000L),
                input("q", "p", timestamp = 1_100L),
            ),
        )
        assertTrue(state is CycleRejected)
        assertTrue(state !is WithOrphans)
    }

    @Test
    fun `同时间同级按标识升序兜底定序`() {
        // 红点：同时间戳保留输入原序，children 次序断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(
                input("root", null, timestamp = 1_000L),
                input("b", "root", timestamp = 1_000L),
                input("a", "root", timestamp = 1_000L),
            ),
        )
        val assembled = state as Assembled
        assertEquals(listOf("a", "b"), assembled.roots.first().children.map { it.id })
    }

    @Test
    fun `多棵根树分别计数并取最大深度`() {
        // 红点：多根被串成一棵树、或最大深度取错枝，rootCount / maxDepth 断言会红。
        val state = AnnotationThreadAssembler.assemble(
            listOf(
                input("t1", null, timestamp = 1_000L),
                input("t2", null, timestamp = 900L),
                input("t1c", "t1", timestamp = 1_100L),
                input("t1cc", "t1c", timestamp = 1_200L),
            ),
        )
        val assembled = state as Assembled
        assertEquals(2, assembled.rootCount)
        assertEquals(2, assembled.maxDepth)
        assertEquals(listOf("t2", "t1"), assembled.roots.map { it.id })
    }

    @Test
    fun `一棵枝超深整树拒绝不保留其余浅枝`() {
        // 红点：超深枝被单独裁掉而其余浅枝照常挂树（违背整树退出口径），状态类型断言会红。
        val longChain = (0..MAX_DEPTH + 1).map { n ->
            val id = "h$n"
            val parent = if (n == 0) null else "h${n - 1}"
            input(id, parent, timestamp = 1_000L + n)
        }
        val shallow = listOf(
            input("keep", null, timestamp = 2_000L),
            input("keep-c", "keep", timestamp = 2_100L),
        )
        val state = AnnotationThreadAssembler.assemble(longChain + shallow)
        assertTrue(state is OverDepthRejected)
        assertTrue(state !is Assembled)
    }
}
