package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationThread.AnnotationPost
import io.legado.app.core.annotate.AnnotationThread.InsufficientData
import io.legado.app.core.annotate.AnnotationThread.MERGE_WINDOW_MILLIS
import io.legado.app.core.annotate.AnnotationThread.Merged
import io.legado.app.core.annotate.AnnotationThread.Orphaned
import io.legado.app.core.annotate.AnnotationThread.ThreadReply
import io.legado.app.core.annotate.AnnotationThread.Threaded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationThread] 回归 pin2 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [AnnotationThread] 既有公开入口未被既有 [AnnotationThreadTest]
 * 钉死的决策分支逐条钉住；类名前缀 AnnotatePin2 与 WB203 的 AnnotatePin 系列区分。每条断言注释标注
 * 被 pin 的源码文件与行号；阈值沿用源码当前取值，源码常量无注释处注明「沿用既有实现，不新增口径」。
 *
 * 〔既有覆盖（普通单测，本件不重复）〕根挂接、三层嵌套、时间升序、同时间按标识兜底、窗内同作者折叠、
 * 异作者不并、超窗另起、按作者过滤、未读定位（含负值 / 越界）、悬空父孤儿、时间倒退、回复作者空、
 * 回复数 0、负时间戳、标识重复、幂等、摘要首末条目。
 *
 * 〔本件补钉〕自指父孤儿、父链成环孤儿、批注作者空、批注时间负、时间窗等值边界、折叠不改摘要、
 * 数据不足态回复清单为空、冻结时间窗常量、跨入参序确定一致。
 */
class AnnotatePin2ThreadContractTest {

    /** 夹具快捷构造回复；默认作者「砚秋」、时间 1000。 */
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

    // ---- 拒绝分支：自指父 ----

    /** 回复引用自身为父挂接成环，落孤儿态并保留原值；自指被猜挂到批注下会让类型断言红。 */
    @Test
    fun pin_selfReferenceParent_orphaned() {
        // AnnotationThread.kt:235-237 parentId == id 落 Orphaned「引用自身为父，挂接成环」
        val outcome = AnnotationThread.build(
            annotation(),
            listOf(reply("r1", parentId = "r1", timestamp = 1_000L)),
        )
        val orphaned = outcome as Orphaned
        assertEquals(1, orphaned.allReplies.size)
        assertTrue(orphaned.reason.contains("自身"))
    }

    // ---- 拒绝分支：父链成环 ----

    /** 两条回复互指成环，落孤儿态并带环路原因；成环被排成树会让类型断言红。 */
    @Test
    fun pin_parentCycle_orphanedCycleReason() {
        // AnnotationThread.kt:238-240 hasCycle 命中落 Orphaned「父标识链存在环路」
        // AnnotationThread.kt:259-269 沿父链走，再次遇到访问过的标识即成环
        val outcome = AnnotationThread.build(
            annotation(),
            listOf(
                reply("r1", parentId = "r2", timestamp = 1_000L),
                reply("r2", parentId = "r1", timestamp = 1_000L),
            ),
        )
        val orphaned = outcome as Orphaned
        assertEquals(2, orphaned.allReplies.size)
        assertTrue(orphaned.reason.contains("环路"))
    }

    // ---- 拒绝分支：批注自身脏数据 ----

    /** 首条批注作者为空落数据不足；批注身份缺失被当合法批注放行会让类型断言红。 */
    @Test
    fun pin_annotationBlankAuthor_insufficientData() {
        // AnnotationThread.kt:215-217 annotation.author.isBlank() 落 InsufficientData
        val outcome = AnnotationThread.build(
            annotation(author = "   "),
            listOf(reply("r1", timestamp = 1_000L)),
        )
        val insufficient = outcome as InsufficientData
        assertTrue(insufficient.reason.contains("批注作者为空"))
    }

    /** 首条批注时间戳为负落数据不足；负时间被参与排序会让类型断言红。 */
    @Test
    fun pin_annotationNegativeTimestamp_insufficientData() {
        // AnnotationThread.kt:218-221 annotation.timestamp < 0 落 InsufficientData
        val outcome = AnnotationThread.build(
            annotation(timestamp = -1L),
            listOf(reply("r1", timestamp = 1_000L)),
        )
        val insufficient = outcome as InsufficientData
        assertTrue(insufficient.reason.contains("为负"))
    }

    // ---- 边界值：折叠时间窗等值 ----

    /** 相邻同作者间隔恰为时间窗上限并入同一段；窗判成 < 上限会把等值连发拆成两段而红。 */
    @Test
    fun pin_windowBoundaryExactlyWithinMerged() {
        // AnnotationThread.kt:279 reply.timestamp - last.timestamp <= MERGE_WINDOW_MILLIS 并入同段
        // AnnotationThread.kt:30 MERGE_WINDOW_MILLIS = 5 * 60_000L（沿用既有实现，不新增口径）
        val replies = listOf(
            reply("r1", timestamp = 0L),
            reply("r2", timestamp = MERGE_WINDOW_MILLIS),
        )
        val merged = AnnotationThread.build(annotation(), replies) as Merged
        assertEquals(1, merged.merged.size)
        assertEquals(2, merged.merged.first().memberCount)
    }

    // ---- 折叠不改摘要 ----

    /** 折叠态与原始树态摘要一致：首条批注、末条回复与条数不因连发折叠改变。 */
    @Test
    fun pin_mergedSummaryUnchangedByFolding() {
        // AnnotationThread.kt:130-135 Merged.summary 口径与 Threaded.summary 一致，折叠不改首末条目
        // AnnotationThread.kt:112-117 Threaded.summary 取 nodes.last() 与 nodes.size
        val replies = listOf(
            reply("r1", timestamp = 1_000L),
            reply("r2", timestamp = 2_000L),
        )
        val threaded = AnnotationThread.build(annotation(), replies, merge = false) as Threaded
        val merged = AnnotationThread.build(annotation(), replies) as Merged
        assertEquals(threaded.summary, merged.summary)
        assertEquals("r2", merged.summary.lastReply.id)
        assertEquals(2, merged.summary.replyCount)
    }

    // ---- 数据不足态：回复清单为空 ----

    /** 数据不足态 allReplies 为空表；无效态回带原始回复会让清单断言红。 */
    @Test
    fun pin_insufficientDataRepliesEmpty() {
        // AnnotationThread.kt:155 InsufficientData.allReplies = emptyList()
        val outcome = AnnotationThread.build(annotation(), emptyList()) as InsufficientData
        assertTrue(outcome.allReplies.isEmpty())
    }

    // ---- 冻结常量 ----

    /** 连发折叠时间窗沿用既有实现，钉当前取值防漂移。 */
    @Test
    fun pin_frozenMergeWindowConstant() {
        // AnnotationThread.kt:30 MERGE_WINDOW_MILLIS = 5 * 60_000L（沿用既有实现，不新增口径）
        assertEquals(5 * 60_000L, MERGE_WINDOW_MILLIS)
    }

    // ---- 幂等与确定序 ----

    /** 同输入逆序两次组建，节点序列与根清单一致；定序不依赖入参原序或内部可变状态。 */
    @Test
    fun pin_idempotentDeterministicAcrossInputOrder() {
        // AnnotationThread.kt:179 sortedWith(compareBy({ it.timestamp }, { it.id })) 确定定序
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
}
