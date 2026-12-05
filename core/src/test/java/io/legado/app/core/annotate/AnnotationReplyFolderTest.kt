package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.CycleRejected
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.DuplicateFloorRejected
import io.legado.app.core.annotate.AnnotationReplyState.MAX_DEPTH
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.MissingParentRejected
import io.legado.app.core.annotate.AnnotationReplyState.MissingParentRef
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.NegativeCountRejected
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.OverDepthRejected
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState
import io.legado.app.core.annotate.AnnotationReplyState.ReplyInput
import io.legado.app.core.annotate.AnnotationReplyState.ReplyNode
import io.legado.app.core.annotate.AnnotationReplyState.ReplyFoldState.RootOnly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationReplyFolder] 批注回复楼层折叠单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按父楼层构树、最深 N 层全显、更早层折叠并回报条数、父悬空 / 楼层重复 /
 * 成环 / 超深 / 负条数整树拒绝、输出按楼层升序稳定、同输入幂等；每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnnotationReplyFolderTest {

    /** 夹具快捷构造回复；默认作者 author、时刻 1_000，便于逐条覆盖父楼层与层级。 */
    private fun reply(
        floor: Int,
        parentFloor: Int? = null,
        author: String = "author",
        text: String = "正文",
        timestamp: Long = 1_000L,
    ): ReplyInput = ReplyInput(
        floor = floor,
        parentFloor = parentFloor,
        author = author,
        text = text,
        timestamp = timestamp,
    )

    /** 前序摊平整树楼层序列，用于树同构与定序比对。 */
    private fun flatten(node: ReplyNode): List<Int> =
        listOf(node.floor) + node.children.flatMap { flatten(it) }

    /** 摊平多棵根树的楼层序列。 */
    private fun flattenAll(roots: List<ReplyNode>): List<Int> =
        roots.flatMap { flatten(it) }

    @Test
    fun `单根单层回复全显且折叠条数为零`() {
        // 红点：根判定错位、唯一回复被误折叠，或折叠计数 > 0。
        val state = AnnotationReplyFolder.fold(listOf(reply(floor = 1)))
        val expanded = state as ReplyFoldState.Expanded
        assertEquals(0, expanded.maxDepth)
        assertEquals(0, expanded.collapsedCount)
        assertEquals(listOf(1), expanded.visibleFloors)
        assertEquals(listOf(1), flattenAll(expanded.roots))
    }

    @Test
    fun `两层链全部可见零折叠`() {
        // 红点：二层回复被折进折叠清单，或可见楼层集漏二层。
        val state = AnnotationReplyFolder.fold(
            listOf(
                reply(floor = 1),
                reply(floor = 2, parentFloor = 1),
            ),
        )
        val expanded = state as ReplyFoldState.Expanded
        assertEquals(1, expanded.maxDepth)
        assertEquals(0, expanded.collapsedCount)
        assertEquals(listOf(1, 2), expanded.visibleFloors)
        assertTrue(expanded.collapsedReplies.isEmpty())
    }

    @Test
    fun `三层链更早一层折叠并回报折叠条数`() {
        // 红点：根层被误留可见、折叠条数少算，或折叠层节点混进可见清单。
        val state = AnnotationReplyFolder.fold(
            listOf(
                reply(floor = 1),
                reply(floor = 2, parentFloor = 1),
                reply(floor = 3, parentFloor = 2),
            ),
        )
        val expanded = state as ReplyFoldState.Expanded
        assertEquals(2, expanded.maxDepth)
        assertEquals(1, expanded.collapsedCount)
        assertEquals(listOf(2, 3), expanded.visibleFloors)
        assertEquals(listOf(1), expanded.collapsedReplies.map { it.floor })
    }

    @Test
    fun `五层链更早三层折叠并回报折叠条数`() {
        // 红点：深层可见集合偏移、折叠条数与折叠清单条数不一致。
        val chain = (1..5).map { floor ->
            reply(floor = floor, parentFloor = if (floor == 1) null else floor - 1)
        }
        val state = AnnotationReplyFolder.fold(chain)
        val expanded = state as ReplyFoldState.Expanded
        assertEquals(4, expanded.maxDepth)
        assertEquals(3, expanded.collapsedCount)
        assertEquals(listOf(4, 5), expanded.visibleFloors)
        assertEquals(listOf(1, 2, 3), expanded.collapsedReplies.map { it.floor })
    }

    @Test
    fun `多根单层回复全部可见`() {
        // 红点：多根漏挂、根间次序错乱，或任意根被误折叠。
        val state = AnnotationReplyFolder.fold(
            listOf(
                reply(floor = 3),
                reply(floor = 1),
                reply(floor = 2),
            ),
        )
        val expanded = state as ReplyFoldState.Expanded
        assertEquals(0, expanded.maxDepth)
        assertEquals(0, expanded.collapsedCount)
        assertEquals(listOf(1, 2, 3), flattenAll(expanded.roots))
    }

    @Test
    fun `父楼层缺失整树拒绝并列出涉事回复`() {
        // 红点：悬空回复被静默丢弃、猜挂到某棵根树下，或拒绝态不带缺失父楼层。
        val state = AnnotationReplyFolder.fold(
            listOf(
                reply(floor = 1),
                reply(floor = 2, parentFloor = 9),
            ),
        )
        val rejected = state as MissingParentRejected
        assertEquals(listOf(MissingParentRef(floor = 2, parentFloor = 9)), rejected.missing)
        assertTrue(rejected.reason.contains("2"))
    }

    @Test
    fun `楼层重复整树拒绝并列出重复楼层号`() {
        // 红点：重复楼层被并入同一节点、后一条覆盖前一条，或拒绝态不列重复号。
        val state = AnnotationReplyFolder.fold(
            listOf(
                reply(floor = 1),
                reply(floor = 1, parentFloor = null, author = "other"),
            ),
        )
        val rejected = state as DuplicateFloorRejected
        assertEquals(listOf(1), rejected.duplicateFloors)
        assertTrue(rejected.reason.contains("1"))
    }

    @Test
    fun `深度超上限整树拒绝并带回触限楼层与实测层级`() {
        // 红点：超深链被静默截断成浅树，或拒绝态不带实测层级 / 上限值。
        val chain = (1..MAX_DEPTH + 2).map { floor ->
            reply(floor = floor, parentFloor = if (floor == 1) null else floor - 1)
        }
        val state = AnnotationReplyFolder.fold(chain)
        val rejected = state as OverDepthRejected
        assertEquals(MAX_DEPTH + 2, rejected.offendingFloor)
        assertEquals(MAX_DEPTH + 1, rejected.depth)
        assertEquals(MAX_DEPTH, rejected.limit)
        assertTrue(rejected.reason.isNotBlank())
    }

    @Test
    fun `父楼层链成环拒绝并携带环路径`() {
        // 红点：成环节点被并入孤儿桶或挂进树，拒绝态不带完整环路径。
        val state = AnnotationReplyFolder.fold(
            listOf(
                reply(floor = 1, parentFloor = 3),
                reply(floor = 2, parentFloor = 1),
                reply(floor = 3, parentFloor = 2),
            ),
        )
        val rejected = state as CycleRejected
        assertEquals(listOf(1, 3, 2, 1), rejected.cyclePath)
        assertTrue(rejected.reason.contains("环"))
    }

    @Test
    fun `自指父楼层按成环拒绝`() {
        // 红点：自指被当成普通根回复挂树，或环路径缺失自指节点。
        val state = AnnotationReplyFolder.fold(listOf(reply(floor = 1, parentFloor = 1)))
        val rejected = state as CycleRejected
        assertEquals(listOf(1, 1), rejected.cyclePath)
    }

    @Test
    fun `零回复落仅根楼层态`() {
        // 红点：空输入被解释为已展开树，或落拒绝态。
        val state = AnnotationReplyFolder.fold(emptyList())
        assertTrue(state is RootOnly)
    }

    @Test
    fun `声明回复数为负整树拒绝`() {
        // 红点：负条数被当成零条数走空树分支，或拒绝态不带声明值。
        val state = AnnotationReplyFolder.fold(emptyList(), declaredCount = -1)
        val rejected = state as NegativeCountRejected
        assertEquals(-1, rejected.declaredCount)
        assertTrue(rejected.reason.contains("负"))
    }

    @Test
    fun `同输入两次折叠结果幂等一致`() {
        // 红点：两次调用可见集合 / 折叠条数 / 树结构漂移，存在输入原序或 hash 序依赖。
        val input = listOf(
            reply(floor = 5, parentFloor = 4),
            reply(floor = 1),
            reply(floor = 3, parentFloor = 2),
            reply(floor = 2, parentFloor = 1),
            reply(floor = 4, parentFloor = 3),
        )
        val first = AnnotationReplyFolder.fold(input) as ReplyFoldState.Expanded
        val second = AnnotationReplyFolder.fold(input) as ReplyFoldState.Expanded
        assertEquals(first.visibleFloors, second.visibleFloors)
        assertEquals(first.collapsedCount, second.collapsedCount)
        assertEquals(first.maxDepth, second.maxDepth)
        assertEquals(flattenAll(first.roots), flattenAll(second.roots))
    }

    @Test
    fun `折叠清单条数与折叠计数一致且可见层不含折叠节点`() {
        // 红点：collapsedCount 与 collapsedReplies 条数脱节，或折叠楼层混进 visibleFloors。
        val state = AnnotationReplyFolder.fold(
            listOf(
                reply(floor = 1),
                reply(floor = 2, parentFloor = 1),
                reply(floor = 3, parentFloor = 2),
                reply(floor = 4, parentFloor = 3),
            ),
        )
        val expanded = state as ReplyFoldState.Expanded
        assertEquals(expanded.collapsedReplies.size, expanded.collapsedCount)
        assertTrue(expanded.visibleFloors.none { it in expanded.collapsedReplies.map { node -> node.floor } })
    }

    @Test
    fun `乱序输入输出按楼层号升序稳定`() {
        // 红点：同级子节点按输入原序或 hash 序排出，输出楼层序列非升序。
        val state = AnnotationReplyFolder.fold(
            listOf(
                reply(floor = 4, parentFloor = 1),
                reply(floor = 2, parentFloor = 1),
                reply(floor = 3),
                reply(floor = 1),
            ),
        )
        val expanded = state as ReplyFoldState.Expanded
        assertEquals(listOf(1, 2, 4, 3), flattenAll(expanded.roots))
        assertEquals(listOf(1, 2, 3, 4), expanded.visibleFloors.sorted())
    }

    @Test
    fun `大样本分层与折叠条数确定可复核`() {
        // 红点：批量样本下层级带偏移、折叠条数随遍历次序变化。
        val inputs = mutableListOf<ReplyInput>()
        for (root in 1..10) {
            inputs += reply(floor = root)
            inputs += reply(floor = 100 + root, parentFloor = root)
        }
        inputs += reply(floor = 201, parentFloor = 1)
        val state = AnnotationReplyFolder.fold(inputs)
        val expanded = state as ReplyFoldState.Expanded
        assertEquals(1, expanded.maxDepth)
        assertEquals(0, expanded.collapsedCount)
        assertEquals(21, expanded.visibleReplies.size)
        assertEquals(emptyList<Int>(), expanded.collapsedReplies.map { it.floor })
    }

    @Test
    fun `同输入两次展开字段一致不依赖 hash 序`() {
        // 红点：Map / Set 遍历序泄漏到输出，两次运行节点序列不同。
        val input = (1..8).map { floor ->
            reply(floor = floor, parentFloor = if (floor <= 2) null else floor - 2)
        }
        val first = AnnotationReplyFolder.fold(input) as ReplyFoldState.Expanded
        val second = AnnotationReplyFolder.fold(input) as ReplyFoldState.Expanded
        assertEquals(flattenAll(first.roots), flattenAll(second.roots))
        assertEquals(first.collapsedReplies.map { it.floor }, second.collapsedReplies.map { it.floor })
    }

    @Test
    fun `悬空父回复及其子孙不被猜挂进树`() {
        // 红点：父缺失的回复被挂到任意根下，其子孙也被顺带组装进可见树。
        val state = AnnotationReplyFolder.fold(
            listOf(
                reply(floor = 1),
                reply(floor = 2, parentFloor = 9),
                reply(floor = 3, parentFloor = 2),
            ),
        )
        val rejected = state as MissingParentRejected
        assertEquals(listOf(MissingParentRef(floor = 2, parentFloor = 9)), rejected.missing)
    }

    @Test
    fun `全显场景折叠清单为空且计数为零`() {
        // 红点：浅树也预留空折叠段之外的隐形丢弃，或折叠清单残留节点。
        val state = AnnotationReplyFolder.fold(
            listOf(
                reply(floor = 1),
                reply(floor = 2, parentFloor = 1),
            ),
        )
        val expanded = state as ReplyFoldState.Expanded
        assertTrue(expanded.collapsedReplies.isEmpty())
        assertEquals(0, expanded.collapsedCount)
    }

    @Test
    fun `各拒绝态均携带非空原因短句`() {
        // 红点：拒绝分支只抛类型不带原因，上层无法核对脏数据出处。
        val negative = AnnotationReplyFolder.fold(emptyList(), declaredCount = -1) as ReplyFoldState.Rejected
        val duplicate = AnnotationReplyFolder.fold(
            listOf(reply(floor = 1), reply(floor = 1)),
        ) as ReplyFoldState.Rejected
        val orphan = AnnotationReplyFolder.fold(
            listOf(reply(floor = 1), reply(floor = 2, parentFloor = 9)),
        ) as ReplyFoldState.Rejected
        val cycle = AnnotationReplyFolder.fold(
            listOf(reply(floor = 1, parentFloor = 1)),
        ) as ReplyFoldState.Rejected
        val overDepth = AnnotationReplyFolder.fold(
            (1..MAX_DEPTH + 2).map { floor ->
                reply(floor = floor, parentFloor = if (floor == 1) null else floor - 1)
            },
        ) as ReplyFoldState.Rejected
        listOf(negative, duplicate, orphan, cycle, overDepth).forEach {
            assertTrue(it.reason.isNotBlank())
        }
    }
}
