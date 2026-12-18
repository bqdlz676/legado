package io.legado.app.ui.map.sandbox.atlas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图集装箱器单测（纯 JVM，不引 Android）。
 *
 * 装箱正确性最容易「看着排得下就行」，这里逐条断言：成功路径坐标在图集内、
 * 失败路径返回 Failure 不抛异常、两两不重叠、同输入两次结果一致、占用率数值准确。
 */
class MeshAtlasPackerTest {

    @Test
    fun `全部条目装入成功且坐标落在图集内`() {
        val entries = listOf(
            AtlasEntry("a", 30, 40),
            AtlasEntry("b", 50, 20),
            AtlasEntry("c", 20, 20),
        )
        val result = MeshAtlasPacker.pack(entries, atlasSize = 100, gapPx = 0)

        assertTrue(result is AtlasPackResult.Success)
        val success = (result as AtlasPackResult.Success).success
        assertEquals(3, success.placed.size)
        success.placed.forEach { entry ->
            assertTrue(entry.rect.x >= 0)
            assertTrue(entry.rect.y >= 0)
            assertTrue(entry.rect.right <= 100)
            assertTrue(entry.rect.bottom <= 100)
        }
    }

    @Test
    fun `装不下返回失败并保留已装部分`() {
        val entries = listOf(
            AtlasEntry("a", 60, 60),
            AtlasEntry("b", 60, 60),
            AtlasEntry("c", 60, 60),
        )
        val result = MeshAtlasPacker.pack(entries, atlasSize = 100, gapPx = 0)

        assertTrue(result is AtlasPackResult.Failed)
        val failure = (result as AtlasPackResult.Failed).failure
        assertEquals(AtlasPackFailure.OVERFLOW, failure.reason)
        assertEquals("c", failure.culpritId)
        assertEquals(2, failure.placed.size)
    }

    @Test
    fun `单边超图集边长返回 ENTRY_TOO_LARGE`() {
        val entries = listOf(AtlasEntry("big", 120, 10))
        val result = MeshAtlasPacker.pack(entries, atlasSize = 100, gapPx = 0)

        assertTrue(result is AtlasPackResult.Failed)
        val failure = (result as AtlasPackResult.Failed).failure
        assertEquals(AtlasPackFailure.ENTRY_TOO_LARGE, failure.reason)
        assertEquals("big", failure.culpritId)
    }

    @Test
    fun `已装条目两两矩形不重叠`() {
        val entries = listOf(
            AtlasEntry("a", 30, 30),
            AtlasEntry("b", 25, 40),
            AtlasEntry("c", 40, 20),
            AtlasEntry("d", 15, 15),
        )
        val result = MeshAtlasPacker.pack(entries, atlasSize = 100, gapPx = 1)
        val placed = (result as AtlasPackResult.Success).success.placed

        for (i in placed.indices) {
            for (j in i + 1 until placed.size) {
                assertFalse(
                    "${placed[i].id} 与 ${placed[j].id} 重叠",
                    placed[i].rect.intersects(placed[j].rect)
                )
            }
        }
    }

    @Test
    fun `同输入两次装箱结果一致`() {
        val entries = listOf(
            AtlasEntry("a", 30, 40),
            AtlasEntry("b", 50, 20),
            AtlasEntry("c", 20, 20),
            AtlasEntry("d", 15, 15),
        )
        val first = MeshAtlasPacker.pack(entries, atlasSize = 100, gapPx = 1)
        val second = MeshAtlasPacker.pack(entries, atlasSize = 100, gapPx = 1)

        val a = (first as AtlasPackResult.Success).success.placed
        val b = (second as AtlasPackResult.Success).success.placed
        assertEquals(a.size, b.size)
        a.zip(b).forEach { (x, y) ->
            assertEquals(x.id, y.id)
            assertEquals(x.rect, y.rect)
        }
    }

    @Test
    fun `占用率等于装入面积除以图集面积`() {
        val entries = listOf(
            AtlasEntry("a", 50, 50),
            AtlasEntry("b", 50, 50),
        )
        val result = MeshAtlasPacker.pack(entries, atlasSize = 100, gapPx = 0)
        val success = (result as AtlasPackResult.Success).success

        assertEquals(0.5, success.occupancyRatio, 1e-9)
    }

    @Test
    fun `空输入返回 EMPTY_INPUT 失败`() {
        val result = MeshAtlasPacker.pack(emptyList(), atlasSize = 100, gapPx = 0)
        val failure = (result as AtlasPackResult.Failed).failure
        assertEquals(AtlasPackFailure.EMPTY_INPUT, failure.reason)
        assertTrue(failure.placed.isEmpty())
    }
}
