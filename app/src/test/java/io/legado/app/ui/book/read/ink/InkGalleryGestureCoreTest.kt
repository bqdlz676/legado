package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkGalleryGestureCore] 纯 JVM 单测：滑动翻张意图 / 到头阻断 / 单图空图集 / 缩放钳制。
 * 无 android.* / androidx.* import，不 new Android 对象，不用 Robolectric。
 */
class InkGalleryGestureCoreTest {

    private val threshold = InkGalleryGestureCore.DEFAULT_SWIPE_THRESHOLD_PX

    @Test
    fun `右滑过阈值且有上一张 裁决为 Prev`() {
        val intent = InkGalleryGestureCore.swipeIntent(
            accumulatedDx = threshold + 1f,
            thresholdPx = threshold,
            hasPrev = true,
            hasNext = true,
            singleOrEmpty = false,
        )
        assertEquals(GalleryNavIntent.Prev, intent)
    }

    @Test
    fun `左滑过阈值且有下一张 裁决为 Next`() {
        val intent = InkGalleryGestureCore.swipeIntent(
            accumulatedDx = -(threshold + 1f),
            thresholdPx = threshold,
            hasPrev = true,
            hasNext = true,
            singleOrEmpty = false,
        )
        assertEquals(GalleryNavIntent.Next, intent)
    }

    @Test
    fun `位移未过阈值 裁决为 None`() {
        val under = threshold - 1f
        assertEquals(
            GalleryNavIntent.None,
            InkGalleryGestureCore.swipeIntent(under, threshold, true, true, false),
        )
        assertEquals(
            GalleryNavIntent.None,
            InkGalleryGestureCore.swipeIntent(-under, threshold, true, true, false),
        )
    }

    @Test
    fun `位移恰等于阈值 不触发翻张 严格大于才裁决`() {
        // 实读 `swipeIntent`：右滑 `accumulatedDx > thresholdPx`、左滑 `accumulatedDx < -thresholdPx`，
        // 均为严格不等；等号边界落在 None 侧。比较符翻成 `>=` / `<=` 时本例即红。
        assertEquals(
            GalleryNavIntent.None,
            InkGalleryGestureCore.swipeIntent(threshold, threshold, true, true, false),
        )
        assertEquals(
            GalleryNavIntent.None,
            InkGalleryGestureCore.swipeIntent(-threshold, threshold, true, true, false),
        )
    }

    @Test
    fun `首张右滑到头阻断 不出 Prev 序号不回绕`() {
        val intent = InkGalleryGestureCore.swipeIntent(
            accumulatedDx = threshold + 1f,
            thresholdPx = threshold,
            hasPrev = false,
            hasNext = true,
            singleOrEmpty = false,
        )
        assertEquals(GalleryNavIntent.None, intent)
    }

    @Test
    fun `末张左滑到头阻断 不出 Next`() {
        val intent = InkGalleryGestureCore.swipeIntent(
            accumulatedDx = -(threshold + 1f),
            thresholdPx = threshold,
            hasPrev = true,
            hasNext = false,
            singleOrEmpty = false,
        )
        assertEquals(GalleryNavIntent.None, intent)
    }

    @Test
    fun `单图集一律不响应翻张 即便过阈值且有前后`() {
        assertEquals(
            GalleryNavIntent.None,
            InkGalleryGestureCore.swipeIntent(threshold + 1f, threshold, true, true, true),
        )
        assertEquals(
            GalleryNavIntent.None,
            InkGalleryGestureCore.swipeIntent(-(threshold + 1f), threshold, true, true, true),
        )
    }

    @Test
    fun `阈值非正数 不响应翻张`() {
        assertEquals(
            GalleryNavIntent.None,
            InkGalleryGestureCore.swipeIntent(100f, 0f, true, true, false),
        )
        assertEquals(
            GalleryNavIntent.None,
            InkGalleryGestureCore.swipeIntent(-100f, -1f, true, true, false),
        )
    }

    @Test
    fun `缩放叠乘后超上限钳到上限`() {
        val scaled = InkGalleryGestureCore.clampZoom(
            current = 3f,
            zoomChange = 1.5f,
            minScale = InkImageGalleryState.MIN_SCALE,
            maxScale = InkImageGalleryState.MAX_SCALE,
        )
        assertEquals(InkImageGalleryState.MAX_SCALE, scaled, 0.0001f)
    }

    @Test
    fun `缩放叠乘后低于下限钳到下限`() {
        val scaled = InkGalleryGestureCore.clampZoom(
            current = 1f,
            zoomChange = 0.5f,
            minScale = InkImageGalleryState.MIN_SCALE,
            maxScale = InkImageGalleryState.MAX_SCALE,
        )
        assertEquals(InkImageGalleryState.MIN_SCALE, scaled, 0.0001f)
    }

    @Test
    fun `缩放倍率区间内 按增量叠乘`() {
        val scaled = InkGalleryGestureCore.clampZoom(
            current = 2f,
            zoomChange = 1.25f,
            minScale = InkImageGalleryState.MIN_SCALE,
            maxScale = InkImageGalleryState.MAX_SCALE,
        )
        assertEquals(2.5f, scaled, 0.0001f)
    }

    @Test
    fun `非正捏合倍率兜底保持当前档`() {
        val zero = InkGalleryGestureCore.clampZoom(2f, 0f, 1f, 3f)
        assertEquals(2f, zero, 0.0001f)
        val negative = InkGalleryGestureCore.clampZoom(2f, -0.5f, 1f, 3f)
        assertEquals(2f, negative, 0.0001f)
    }

    @Test
    fun `当前倍率越界先夹取再叠乘`() {
        val over = InkGalleryGestureCore.clampZoom(9f, 1f, 1f, 3f)
        assertEquals(3f, over, 0.0001f)
        val under = InkGalleryGestureCore.clampZoom(0.2f, 1f, 1f, 3f)
        assertEquals(1f, under, 0.0001f)
    }

    @Test
    fun `状态机缩放常量区间 下限为 1 上限不低于 1`() {
        assertTrue(InkImageGalleryState.MIN_SCALE >= 1f)
        assertTrue(InkImageGalleryState.MAX_SCALE >= InkImageGalleryState.MIN_SCALE)
        assertFalse(InkImageGalleryState.MAX_SCALE < 1f)
    }

    // ---- 放大态平移（panOffset）：对齐「双指放大后能拖着看细节，松手不飞出屏幕」 ----

    @Test
    fun `未放大时平移一律归零`() {
        assertEquals(0f, InkGalleryGestureCore.panOffset(120f, 40f, 1080f, 1f), 0f)
    }

    @Test
    fun `视口为零时不可平移`() {
        assertEquals(0f, InkGalleryGestureCore.panOffset(0f, 40f, 0f, 2f), 0f)
    }

    @Test
    fun `两倍放大单轴余量为半个视口`() {
        // 1080 视口、2 倍：图片溢出 1080，两侧各半 → ±540
        assertEquals(540f, InkGalleryGestureCore.panOffset(0f, 9999f, 1080f, 2f), 0.01f)
        assertEquals(-540f, InkGalleryGestureCore.panOffset(0f, -9999f, 1080f, 2f), 0.01f)
    }

    @Test
    fun `三倍放大余量按公式放大`() {
        // 1080 × (3 − 1) / 2 = 1080
        assertEquals(1080f, InkGalleryGestureCore.panOffset(500f, 9999f, 1080f, 3f), 0.01f)
    }

    @Test
    fun `余量内位移按增量累加`() {
        assertEquals(60f, InkGalleryGestureCore.panOffset(20f, 40f, 1080f, 2f), 0.01f)
    }

    @Test
    fun `回拖到反方向仍被钳在余量内`() {
        assertEquals(-540f, InkGalleryGestureCore.panOffset(540f, -4000f, 1080f, 2f), 0.01f)
    }
    // ---- 双击切换倍率 ----

    @Test
    fun `未放大时双击放大到目标倍率`() {
        assertEquals(2.5f, InkGalleryGestureCore.doubleTapTarget(1f, 2.5f), 0f)
    }

    @Test
    fun `已放大时双击回到原始尺寸`() {
        assertEquals(1f, InkGalleryGestureCore.doubleTapTarget(2.5f, 2.5f), 0f)
        assertEquals(1f, InkGalleryGestureCore.doubleTapTarget(1.2f, 2.5f), 0f)
    }

    @Test
    fun `双击目标倍率只在未放大时生效`() {
        assertEquals(3f, InkGalleryGestureCore.doubleTapTarget(0.5f, 3f), 0f)
    }
}
