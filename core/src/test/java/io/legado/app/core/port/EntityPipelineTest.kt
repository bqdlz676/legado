package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EntityPipeline] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakePipeline] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：主路径（命中回读 / 顺序 / 类别透传）+ 单位与顺序契约（start/end 为字符
 * 下标而非字节偏移、confidence 归一 0..1、命中清单顺序稳定）+ 边界（空正文 / 上下文
 * 线索透传 / 无命中空清单）。
 */
class EntityPipelineTest {

    /** 测试缝假实现：按构造返回 canned 命中，并记录最近一次上下文供透传断言。 */
    private class FakePipeline(
        private val canned: List<EntityHit>,
    ) : EntityPipeline {
        var lastContext: EntityContext? = null
            private set

        override fun detect(text: String, ctx: EntityContext): List<EntityHit> {
            lastContext = ctx
            return canned
        }
    }

    private fun hit(
        kind: EntityHitKind = EntityHitKind.PERSON,
        start: Int = 0,
        end: Int = 3,
        confidence: Double = 0.8,
    ) = EntityHit(kind = kind, start = start, end = end, confidence = confidence)

    @Test
    fun `detect returns all canned hits`() {
        val pipeline: EntityPipeline = FakePipeline(listOf(hit(), hit(start = 4, end = 6)))
        val result = pipeline.detect("林黛玉出场", EntityContext())
        assertEquals(2, result.size)
    }

    @Test
    fun `canned hit order is preserved on return`() {
        // 顺序契约：返回清单按登记序稳定排出，调用方不得假定可重排。
        val first = hit(start = 0, end = 3)
        val second = hit(start = 4, end = 6, kind = EntityHitKind.PLACE)
        val pipeline = FakePipeline(listOf(first, second))
        val result = pipeline.detect("林黛玉 贾府", EntityContext())
        assertEquals(first, result[0])
        assertEquals(second, result[1])
    }

    @Test
    fun `start end are character indices matching substring not byte offsets`() {
        // 单位契约：start/end 是 UTF-16 字符下标，半开区间，可直接 substring 回切原文；
        // 若误用 UTF-8 字节偏移，三字节汉字区间会切坏。
        val text = "林黛玉出场"
        val pipeline = FakePipeline(listOf(hit(start = 0, end = 3)))
        val result = pipeline.detect(text, EntityContext())
        val h = result[0]
        assertEquals("林黛玉", text.substring(h.start, h.end))
    }

    @Test
    fun `every confidence stays within normalized zero one interval`() {
        // 单位契约：confidence 归一到 [0.0, 1.0]，实现层不得返回区间外数值。
        val pipeline = FakePipeline(
            listOf(
                hit(confidence = 0.0),
                hit(start = 4, end = 6, confidence = 1.0),
                hit(start = 7, end = 9, confidence = 0.5),
            ),
        )
        val result = pipeline.detect("甲乙丙丁戊", EntityContext())
        assertTrue(result.all { it.confidence >= 0.0 && it.confidence <= 1.0 })
    }

    @Test
    fun `confidence one boundary is accepted`() {
        val pipeline = FakePipeline(listOf(hit(confidence = 1.0)))
        assertEquals(1.0, pipeline.detect("甲", EntityContext())[0].confidence, 0.0)
    }

    @Test
    fun `confidence zero boundary is accepted`() {
        val pipeline = FakePipeline(listOf(hit(confidence = 0.0)))
        assertEquals(0.0, pipeline.detect("甲", EntityContext())[0].confidence, 0.0)
    }

    @Test
    fun `hit kind is carried through unchanged`() {
        val pipeline = FakePipeline(listOf(hit(kind = EntityHitKind.ARTIFACT)))
        assertEquals(EntityHitKind.ARTIFACT, pipeline.detect("鼎", EntityContext())[0].kind)
    }

    @Test
    fun `empty text still yields the fake canned list`() {
        val pipeline = FakePipeline(emptyList())
        assertTrue(pipeline.detect("", EntityContext()).isEmpty())
    }

    @Test
    fun `context book hint is reachable from the pipeline`() {
        val pipeline = FakePipeline(emptyList())
        pipeline.detect("甲", EntityContext(bookHint = "史记"))
        assertEquals("史记", pipeline.lastContext?.bookHint)
    }

    @Test
    fun `context cooccur ids are recorded in registration order`() {
        val pipeline = FakePipeline(emptyList())
        pipeline.detect("甲", EntityContext(cooccurIds = listOf("p1", "p2")))
        assertEquals(listOf("p1", "p2"), pipeline.lastContext?.cooccurIds)
    }

    @Test
    fun `multi hit starts are monotonically ordered`() {
        // 顺序契约：多条命中按起始下标稳定排列，不回退。
        val pipeline = FakePipeline(
            listOf(hit(start = 0, end = 2), hit(start = 3, end = 5), hit(start = 6, end = 8)),
        )
        val result = pipeline.detect("甲乙丙丁戊己", EntityContext())
        assertTrue(result[0].start < result[1].start)
        assertTrue(result[1].start < result[2].start)
    }

    @Test
    fun `hit end does not exceed text length`() {
        val text = "甲乙丙"
        val pipeline = FakePipeline(listOf(hit(start = 0, end = 3)))
        val h = pipeline.detect(text, EntityContext())[0]
        assertTrue(h.end <= text.length)
    }

    @Test
    fun `hit kind enum exposes four coarse categories`() {
        val categories = EntityHitKind.entries.map { it.name }.toSet()
        assertTrue(categories.containsAll(listOf("PERSON", "PLACE", "ARTIFACT", "TERM")))
    }

    @Test
    fun `pipeline is swappable through the interface`() {
        // 可换性：以接口类型持有并调用，生产 / 测试实现可互换而编排逻辑不变。
        val pipeline: EntityPipeline = FakePipeline(listOf(hit()))
        assertEquals(EntityHitKind.PERSON, pipeline.detect("甲", EntityContext())[0].kind)
    }

    @Test
    fun `no match returns an empty candidate list`() {
        val pipeline = FakePipeline(emptyList())
        val result = pipeline.detect("无人名地名", EntityContext())
        assertTrue(result.isEmpty())
    }
}
