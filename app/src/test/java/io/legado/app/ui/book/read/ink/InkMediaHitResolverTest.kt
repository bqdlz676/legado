package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 媒体命中裁决纯 JVM 单测（对账 I-2、E-2、E-3、E-4、E-5）。
 *
 * 覆盖：空态、越界、缩放平移后坐标反解、双栏左右半剔除、竖排内容坐标命中。
 */
class InkMediaHitResolverTest {

    private fun target(
        kind: InkMediaKind,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        src: String? = null,
    ) = InkMediaTarget(
        kind = kind,
        rect = InkMediaRect(left, top, right, bottom),
        src = src,
    )

    @Test
    fun `空目标表 任意坐标返回 null`() {
        val transform = InkHitTransform(contentWidth = 100f, contentHeight = 100f)
        assertNull(InkMediaHitResolver.resolve(50f, 50f, emptyList(), transform))
    }

    @Test
    fun `坐标越出内容边界 返回 null`() {
        val transform = InkHitTransform(contentWidth = 100f, contentHeight = 100f)
        val target = target(InkMediaKind.Image, 10f, 10f, 30f, 30f, src = "img.png")

        assertNull(InkMediaHitResolver.resolve(-5f, 20f, listOf(target), transform))
        assertNull(InkMediaHitResolver.resolve(20f, 120f, listOf(target), transform))
        assertNull(InkMediaHitResolver.resolve(120f, 20f, listOf(target), transform))
    }

    @Test
    fun `缩放平移后 屏幕坐标反解回内容坐标命中`() {
        // 倍率 2，平移 x=10、y=20；内容点 (20, 15) 对应屏幕点 (50, 50)。
        val transform = InkHitTransform(
            scale = 2f,
            panX = 10f,
            panY = 20f,
            contentWidth = 100f,
            contentHeight = 100f,
        )
        val target = target(InkMediaKind.Image, 15f, 10f, 30f, 25f, src = "zoom.png")

        val hit = InkMediaHitResolver.resolve(50f, 50f, listOf(target), transform)
        assertEquals("zoom.png", hit?.src)
    }

    @Test
    fun `缩放后越界内容坐标 不命中`() {
        val transform = InkHitTransform(scale = 2f, panX = 0f, panY = 0f, contentWidth = 100f, contentHeight = 100f)
        val target = target(InkMediaKind.Image, 10f, 10f, 30f, 30f)
        // 屏幕 x=250 → 内容 x=125，越界。
        assertNull(InkMediaHitResolver.resolve(250f, 20f, listOf(target), transform))
    }

    @Test
    fun `双栏 左行不被右半点击命中 右行不被左半点击命中`() {
        val transform = InkHitTransform(
            contentWidth = 200f,
            contentHeight = 100f,
            doublePage = true,
            halfWidth = 100f,
        )
        val left = target(InkMediaKind.Link, 10f, 10f, 80f, 30f, src = "left")
        val right = target(InkMediaKind.Link, 120f, 10f, 180f, 30f, src = "right")

        assertEquals("left", InkMediaHitResolver.resolve(50f, 20f, listOf(left, right), transform)?.src)
        assertEquals("right", InkMediaHitResolver.resolve(150f, 20f, listOf(left, right), transform)?.src)
        // 左半点击落在右行内容区：半栏剔除，不命中右行。
        assertNull(InkMediaHitResolver.resolve(50f, 20f, listOf(right), transform))
    }

    @Test
    fun `竖排 目标按内容坐标命中`() {
        val transform = InkHitTransform(
            contentWidth = 100f,
            contentHeight = 200f,
            vertical = true,
        )
        val target = target(InkMediaKind.Image, 60f, 120f, 90f, 180f, src = "vertical.png")

        val hit = InkMediaHitResolver.resolve(60f, 120f, listOf(target), transform)
        assertEquals("vertical.png", hit?.src)
        assertNull(InkMediaHitResolver.resolve(20f, 120f, listOf(target), transform))
    }
}
