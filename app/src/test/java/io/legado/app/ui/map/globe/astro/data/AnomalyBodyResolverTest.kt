package io.legado.app.ui.map.globe.astro.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 异象 body id → 星点投影通道 [AnomalyBodyResolver] 单测（纯 JVM；内存成员表与坐标闭包）。
 *
 * 覆盖：星官锚点天体解析到成员星分组、历表 / 占位天体落未收录、重复键去重保序、
 * 成员表缺 code 落未收录、未投影星点逐颗跳过、前缀剥离口径。不读盘 / 时钟 / 随机。
 */
class AnomalyBodyResolverTest {

    private val membersByCode: Map<String, List<Long>> = mapOf(
        "xin" to listOf(1L, 2L),
        "beidou" to listOf(3L),
    )

    @Test
    fun `心宿北斗解析到成员星分组历表天体落未收录`() {
        val projection = AnomalyBodyResolver.resolve(
            listOf("body:xinsu", "body:beidou", "body:mars"),
            membersByCode,
        )
        assertEquals(2, projection.resolved.size)
        assertEquals(listOf(1L, 2L), projection.resolved.first { it.bodyId == "body:xinsu" }.starIds)
        assertEquals(listOf(3L), projection.resolved.first { it.bodyId == "body:beidou" }.starIds)
        assertEquals(listOf("body:mars"), projection.unresolved)
    }

    @Test
    fun `重复天体键去重保序不产重复分组`() {
        val projection = AnomalyBodyResolver.resolve(
            listOf("body:xinsu", "body:xinsu", "body:beidou"),
            membersByCode,
        )
        assertEquals(2, projection.resolved.size)
        assertEquals(1, projection.resolved.count { it.bodyId == "body:xinsu" })
        assertTrue(projection.unresolved.isEmpty())
    }

    @Test
    fun `成员表缺 code 时锚点天体落未收录不补默认星点`() {
        val projection = AnomalyBodyResolver.resolve(
            listOf("body:xinsu", "body:beidou"),
            emptyMap(),
        )
        assertTrue(projection.resolved.isEmpty())
        assertEquals(listOf("body:xinsu", "body:beidou"), projection.unresolved)
    }

    @Test
    fun `投影收集跳过未定位星点不造默认坐标`() {
        val projection = AnomalyBodyResolver.resolve(
            listOf("body:xinsu", "body:beidou"),
            membersByCode,
        )
        val points = AnomalyBodyResolver.project(projection.resolved) { starId ->
            when (starId) {
                1L -> Pair(10f, 20f)
                3L -> Pair(4f, 5f)
                else -> null
            }
        }
        assertEquals(2, points.size)
        val xin = points.first { it.bodyId == "body:xinsu" }
        assertEquals(1L, xin.starId)
        assertEquals(10f, xin.x, 0.0f)
        assertEquals(20f, xin.y, 0.0f)
        val bei = points.first { it.bodyId == "body:beidou" }
        assertEquals(3L, bei.starId)
        // 2L 未进本帧投影，逐颗跳过；不留残点。
        assertFalse(points.any { it.starId == 2L })
    }

    @Test
    fun `前缀剥离只去 body: 字面量`() {
        assertEquals("mars", AnomalyBodyResolver.stripPrefix("body:mars"))
        assertEquals("mars", AnomalyBodyResolver.stripPrefix("mars"))
    }
}
