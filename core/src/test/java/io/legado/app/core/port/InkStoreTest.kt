package io.legado.app.core.port

import io.legado.app.core.port.InkStore.Companion.ALERT_CORRUPT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkStore] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住损坏数据口径、告警码与坐标 / 字段顺序；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class InkStoreTest {

    /** 内存桩：pageId → 笔迹列表；可注入某页为损坏数据以验证告警口径。 */
    private class FakeInkStore : InkStore {
        val pages = LinkedHashMap<String, List<InkStroke>>()
        var corruptPage: String? = null
        private var lastAlert: String? = null
        var lastSavedPage: String? = null

        override fun save(pageId: String, strokes: List<InkStroke>) {
            lastSavedPage = pageId
            pages[pageId] = strokes
        }

        override fun load(pageId: String): List<InkStroke> {
            if (corruptPage == pageId) {
                lastAlert = ALERT_CORRUPT
                return emptyList()
            }
            return pages[pageId].orEmpty()
        }

        override fun alertCode(): String? = lastAlert
    }

    private fun sampleStroke(id: String) = InkStroke(
        id = id,
        color = 0xFF0000,
        width = 3f,
        points = listOf(InkDot(0f, 0f), InkDot(1f, 1f)),
    )

    // ---- 正常口径 ----

    @Test
    fun `save then load returns stored strokes`() {
        val store = FakeInkStore()
        store.save("page-1", listOf(sampleStroke("s1")))
        assertEquals(1, store.load("page-1").size)
    }

    @Test
    fun `stroke id roundtrips`() {
        val store = FakeInkStore()
        store.save("page-2", listOf(sampleStroke("alpha")))
        assertEquals("alpha", store.load("page-2").first().id)
    }

    @Test
    fun `stroke color and width roundtrip`() {
        val store = FakeInkStore()
        store.save("page-3", listOf(sampleStroke("s2")))
        val stroke = store.load("page-3").first()
        assertEquals(0xFF0000, stroke.color)
        assertEquals(3f, stroke.width, 0f)
    }

    @Test
    fun `stroke points roundtrip with coordinates`() {
        val store = FakeInkStore()
        store.save("page-4", listOf(sampleStroke("s3")))
        val point = store.load("page-4").first().points.first()
        assertEquals(0f, point.x, 0f)
        assertEquals(0f, point.y, 0f)
    }

    @Test
    fun `strokes are isolated per pageId`() {
        val store = FakeInkStore()
        store.save("page-A", listOf(sampleStroke("a")))
        store.save("page-B", listOf(sampleStroke("b"), sampleStroke("c")))
        assertEquals(1, store.load("page-A").size)
        assertEquals(2, store.load("page-B").size)
    }

    // ---- 边界口径 ----

    @Test
    fun `load missing page yields empty list`() {
        val store = FakeInkStore()
        assertTrue(store.load("ghost-page").isEmpty())
    }

    @Test
    fun `load corrupt page yields empty list`() {
        val store = FakeInkStore()
        store.corruptPage = "broken"
        assertTrue(store.load("broken").isEmpty())
    }

    @Test
    fun `corrupt load leaves a non blank alert code`() {
        val store = FakeInkStore()
        store.corruptPage = "broken"
        store.load("broken")
        assertNotNull(store.alertCode())
        assertTrue(store.alertCode()!!.isNotBlank())
    }

    @Test
    fun `corrupt alert code matches the declared corrupt constant`() {
        val store = FakeInkStore()
        store.corruptPage = "broken"
        store.load("broken")
        assertEquals(ALERT_CORRUPT, store.alertCode())
    }

    @Test
    fun `saving an empty list stores an empty page`() {
        val store = FakeInkStore()
        store.save("page-5", emptyList())
        assertTrue(store.load("page-5").isEmpty())
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `save argument order is pageId then strokes`() {
        val store = FakeInkStore()
        store.save("page-6", listOf(sampleStroke("s4")))
        assertEquals("page-6", store.lastSavedPage)
    }

    @Test
    fun `InkStroke positional order is id color width points`() {
        val stroke = InkStroke("x", 123, 2.5f, listOf(InkDot(2f, 3f)))
        assertEquals("x", stroke.id)
        assertEquals(123, stroke.color)
        assertEquals(2.5f, stroke.width, 0f)
        assertEquals(1, stroke.points.size)
    }

    @Test
    fun `InkDot positional order is x then y`() {
        val dot = InkDot(7f, 9f)
        assertEquals(7f, dot.x, 0f)
        assertEquals(9f, dot.y, 0f)
    }

    @Test
    fun `point sequence keeps insertion order`() {
        val store = FakeInkStore()
        val stroke = InkStroke(
            id = "s5",
            color = 1,
            width = 1f,
            points = listOf(InkDot(0f, 0f), InkDot(5f, 5f), InkDot(9f, 9f)),
        )
        store.save("page-7", listOf(stroke))
        val points = store.load("page-7").first().points
        assertEquals(0f, points[0].x, 0f)
        assertEquals(5f, points[1].x, 0f)
        assertEquals(9f, points[2].x, 0f)
    }

    @Test
    fun `stroke width is a scalar width independent of point count`() {
        val store = FakeInkStore()
        val stroke = InkStroke("s6", 2, 4f, listOf(InkDot(0f, 0f), InkDot(1f, 1f), InkDot(2f, 2f)))
        store.save("page-8", listOf(stroke))
        val saved = store.load("page-8").first()
        assertEquals(4f, saved.width, 0f)
        assertEquals(3, saved.points.size)
    }
}
