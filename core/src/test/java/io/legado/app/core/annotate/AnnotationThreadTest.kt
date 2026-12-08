package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationThread.AnnotationPost
import io.legado.app.core.annotate.AnnotationThread.InsufficientData
import io.legado.app.core.annotate.AnnotationThread.Merged
import io.legado.app.core.annotate.AnnotationThread.Orphaned
import io.legado.app.core.annotate.AnnotationThread.ThreadReply
import io.legado.app.core.annotate.AnnotationThread.Threaded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationThread] 批注讨论线程组建单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：时间升序定序、同作者窗内连发折叠、异作者不合并、父标识悬空成孤儿、
 * 时间倒退 / 作者空 / 回复 0 / 标识重复落数据不足；每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnnotationThreadTest {

    /** 夹具快捷构造回复；默认作者「砚秋」、时间 1000，便于逐条覆盖边界字段。 */
    private fun reply(
        id: String,
        parentId: String? = null,
        author: String = "砚秋",
        timestamp: Long = 1_000L,
        text: String = "跟帖 $id",
    ): ThreadReply = ThreadReply(
        id = id,
        parentId = parentId,
        author = author,
        timestamp = timestamp,
        text = text,
    )

    /** 夹具快捷构造首条批注。 */
    private fun annotation(
        author: String = "砚秋",
        timestamp: Long = 0L,
        text: String = "原批注",
    ): AnnotationPost = AnnotationPost(author = author, timestamp = timestamp, text = text)

    @Test
    fun `单条批注下一条回复成原始树`() {
        // 红点：根节点漏挂、条数取错、或默认走折叠态，roots / 类型断言会红。
        val outcome = AnnotationThread.build(
            annotation(),
            listOf(reply("r1", timestamp = 1_000L)),
            merge = false,
        )
        val threaded = outcome as Threaded
        assertEquals(1, threaded.nodes.size)
        assertEquals(listOf("r1"), threaded.roots)
    }

    @Test
    fun `三层嵌套挂树根节点仅顶层回复`() {
        // 红点：二层三层被误判为根、或父子挂接关系丢失，roots 断言会红。
        val replies = listOf(
            reply("r1", null, timestamp = 1_000L),
            reply("r2", "r1", timestamp = 2_000L),
            reply("r3", "r2", timestamp = 3_000L),
        )
        val threaded = AnnotationThread.build(annotation(), replies, merge = false) as Threaded
        assertEquals(listOf("r1"), threaded.roots)
        assertEquals(3, threaded.nodes.size)
        assertEquals("r1", threaded.nodes[1].parentId)
        assertEquals("r2", threaded.nodes[2].parentId)
    }

    @Test
    fun `回复按时间升序排列`() {
        // 红点：入参乱序后未重排，次序断言会红。
        val replies = listOf(
            reply("晚", timestamp = 3_000L),
            reply("早", timestamp = 1_000L),
            reply("中", timestamp = 2_000L),
        )
        val threaded = AnnotationThread.build(annotation(), replies, merge = false) as Threaded
        assertEquals(listOf("早", "中", "晚"), threaded.nodes.map { it.id })
    }

    @Test
    fun `同时间戳按标识升序兜底定序`() {
        // 红点：同时间戳次序不定或随入参漂移，确定性断言会红。
        val replies = listOf(
            reply("b", timestamp = 1_000L),
            reply("a", timestamp = 1_000L),
        )
        val threaded = AnnotationThread.build(annotation(), replies, merge = false) as Threaded
        assertEquals(listOf("a", "b"), threaded.nodes.map { it.id })
    }

    @Test
    fun `同作者窗内连发合并为一段并保留原始条目`() {
        // 红点：连发未折叠、或合并段丢成员 / 丢原文，段数与成员断言会红。
        val replies = listOf(
            reply("r1", author = "砚秋", timestamp = 1_000L, text = "第一句"),
            reply("r2", author = "砚秋", timestamp = 2_000L, text = "第二句"),
            reply("r3", author = "砚秋", timestamp = 3_000L, text = "第三句"),
        )
        val merged = AnnotationThread.build(annotation(), replies) as Merged
        assertEquals(1, merged.merged.size)
        assertEquals(3, merged.merged.first().memberCount)
        assertEquals(listOf("r1", "r2", "r3"), merged.merged.first().members.map { it.id })
        assertEquals("第一句\n第二句\n第三句", merged.merged.first().combinedText)
    }

    @Test
    fun `不同作者相邻回复不合并`() {
        // 红点：跨作者被折进同一段，段数断言会红。
        val replies = listOf(
            reply("r1", author = "砚秋", timestamp = 1_000L),
            reply("r2", author = "白鹤", timestamp = 2_000L),
        )
        val merged = AnnotationThread.build(annotation(), replies) as Merged
        assertEquals(2, merged.merged.size)
        assertEquals("砚秋", merged.merged[0].author)
        assertEquals("白鹤", merged.merged[1].author)
    }

    @Test
    fun `跨时间窗连发另起一段不合并`() {
        // 红点：超窗间隔仍被并入一段，段数断言会红；窗值口径见 MERGE_WINDOW_MILLIS。
        val replies = listOf(
            reply("r1", author = "砚秋", timestamp = 0L),
            reply("r2", author = "砚秋", timestamp = AnnotationThread.MERGE_WINDOW_MILLIS + 1L),
        )
        val merged = AnnotationThread.build(annotation(), replies) as Merged
        assertEquals(2, merged.merged.size)
    }

    @Test
    fun `按作者过滤只留同一发言者`() {
        // 红点：过滤漏条目 / 混入他人，留下的标识断言会红；空白作者不得当通配。
        val replies = listOf(
            reply("r1", author = "砚秋", timestamp = 1_000L),
            reply("r2", author = "白鹤", timestamp = 2_000L),
            reply("r3", author = "砚秋", timestamp = 3_000L),
        )
        val threaded = AnnotationThread.build(annotation(), replies, merge = false) as Threaded
        assertEquals(listOf("r1", "r3"), threaded.filterByAuthor("砚秋").map { it.id })
        assertEquals(0, threaded.filterByAuthor("").size)
    }

    @Test
    fun `未读定位取已读序号之后条目`() {
        // 红点：已读条目被算成未读 / 未读越界，标识断言会红；序号按排序后 0 起始。
        val replies = listOf(
            reply("r1", timestamp = 1_000L),
            reply("r2", timestamp = 2_000L),
            reply("r3", timestamp = 3_000L),
            reply("r4", timestamp = 4_000L),
        )
        val threaded = AnnotationThread.build(annotation(), replies, merge = false) as Threaded
        assertEquals(listOf("r3", "r4"), threaded.unreadAfter(1).map { it.id })
        assertEquals(4, threaded.unreadAfter(-1).size)
        assertEquals(0, threaded.unreadAfter(10).size)
    }

    @Test
    fun `父标识悬空成孤儿并保留原值`() {
        // 红点：悬空父标识被猜挂到批注下、或回复被静默丢弃，类型 / 条数 / 原因断言会红。
        val replies = listOf(
            reply("r1", parentId = "不存在的父", timestamp = 1_000L),
            reply("r2", timestamp = 2_000L),
        )
        val orphaned = AnnotationThread.build(annotation(), replies) as Orphaned
        assertEquals(2, orphaned.allReplies.size)
        assertTrue(orphaned.reason.contains("不存在的父"))
    }

    @Test
    fun `子回复早于父回复时间倒退拒绝组建`() {
        // 红点：因果时间倒挂仍出树态，类型与原因断言会红。
        val replies = listOf(
            reply("r1", null, timestamp = 2_000L),
            reply("r2", "r1", timestamp = 1_000L),
        )
        val insufficient = AnnotationThread.build(annotation(), replies) as InsufficientData
        assertTrue(insufficient.reason.contains("倒退"))
    }

    @Test
    fun `回复作者为空拒绝组建`() {
        // 红点：空白作者被当成合法发言者，类型与原因断言会红。
        val replies = listOf(reply("r1", author = "   ", timestamp = 1_000L))
        val insufficient = AnnotationThread.build(annotation(), replies) as InsufficientData
        assertTrue(insufficient.reason.contains("作者为空"))
    }

    @Test
    fun `回复数为 0 落数据不足`() {
        // 红点：空回复列表仍出空树态，类型与原因断言会红。
        val insufficient = AnnotationThread.build(annotation(), emptyList()) as InsufficientData
        assertTrue(insufficient.reason.contains("回复数为 0"))
    }

    @Test
    fun `时间戳为负拒绝组建`() {
        // 红点：负时间戳被参与排序，类型与原因断言会红。
        val replies = listOf(reply("r1", timestamp = -1L))
        val insufficient = AnnotationThread.build(annotation(), replies) as InsufficientData
        assertTrue(insufficient.reason.contains("为负"))
    }

    @Test
    fun `重复标识无法定序落数据不足`() {
        // 红点：重复标识被静默覆盖或默认排序，类型与原因断言会红。
        val replies = listOf(
            reply("r1", timestamp = 1_000L),
            reply("r1", timestamp = 2_000L),
        )
        val insufficient = AnnotationThread.build(annotation(), replies) as InsufficientData
        assertTrue(insufficient.reason.contains("重复"))
    }

    @Test
    fun `同输入两次组建结果确定一致`() {
        // 红点：组建次序受入参顺序 / 内部遍历影响而漂移，两次节点序列断言会红。
        val replies = listOf(
            reply("晚", timestamp = 3_000L),
            reply("早", timestamp = 1_000L),
            reply("中", timestamp = 2_000L),
        )
        val first = AnnotationThread.build(annotation(), replies, merge = false) as Threaded
        val second = AnnotationThread.build(annotation(), replies.reversed(), merge = false) as Threaded
        assertEquals(first.nodes.map { it.id }, second.nodes.map { it.id })
        assertEquals(first.roots, second.roots)
    }

    @Test
    fun `摘要取首条批注与末条回复及条数`() {
        // 红点：摘要取错首末条目或条数，批注 / 末回复 / 计数断言会红。
        val ann = annotation(author = "主人", timestamp = 0L, text = "原批注")
        val replies = listOf(
            reply("r1", timestamp = 1_000L),
            reply("r2", timestamp = 2_000L),
        )
        val threaded = AnnotationThread.build(ann, replies, merge = false) as Threaded
        val summary = threaded.summary
        assertEquals(ann, summary.annotation)
        assertEquals("r2", summary.lastReply.id)
        assertEquals(2, summary.replyCount)
    }
}
