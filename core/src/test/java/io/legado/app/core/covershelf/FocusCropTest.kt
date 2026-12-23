package io.legado.app.core.covershelf

import io.legado.app.core.covershelf.focuscrop.FocusCropConstants
import io.legado.app.core.covershelf.focuscrop.FocusCropImage
import io.legado.app.core.covershelf.focuscrop.FocusCropResult
import io.legado.app.core.covershelf.focuscrop.FocusCropper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FocusCropper] 封面焦点裁切单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件 KDoc 口径：同纵横比满幅、宽源裁横 / 窄源裁竖、人像偏上、边距钳制、
 * 裁窗不超源图、三类非法闸、确定性。相对坐标比较带容差 1e-6；取整只断言区间，不断言半值落点。
 */
class FocusCropTest {

    /** 夹具快捷快照；默认 300×400 竖源、0.75 目标纵横比、无显式焦点、非人像。 */
    private fun image(
        srcWidth: Int = 300,
        srcHeight: Int = 400,
        focusX: Double? = null,
        focusY: Double? = null,
        personPresent: Boolean = false,
        targetAspect: Double = 0.75,
    ) = FocusCropImage(srcWidth, srcHeight, focusX, focusY, personPresent, targetAspect)

    private fun computed(result: FocusCropResult) = result as FocusCropResult.Computed

    @Test
    fun `matching aspect fills the whole source`() {
        // 红点：同纵横比仍裁出窄窗，裁窗宽高断言会红。
        val result = FocusCropper.crop(image())
        assertTrue(result is FocusCropResult.Computed)
        val rect = computed(result).rect
        assertEquals(300, rect.width)
        assertEquals(400, rect.height)
        assertEquals(0, rect.x)
        assertEquals(0, rect.y)
    }

    @Test
    fun `wide source keeps full height and crops horizontal width`() {
        // 红点：宽源裁高口径错位，裁窗宽 / 高断言会红。
        val result = FocusCropper.crop(image(srcWidth = 400, srcHeight = 300))
        val rect = computed(result).rect
        assertEquals(300, rect.height)
        assertEquals(225, rect.width)
        assertTrue(rect.x >= 0)
        assertTrue(rect.x <= 400 - rect.width)
    }

    @Test
    fun `narrow source keeps full width and crops vertical height`() {
        // 红点：窄源裁宽口径错位，裁窗宽 / 高断言会红。
        val result = FocusCropper.crop(image(srcWidth = 300, srcHeight = 500))
        val rect = computed(result).rect
        assertEquals(300, rect.width)
        assertEquals(400, rect.height)
        assertTrue(rect.y >= 0)
        assertTrue(rect.y <= 500 - rect.height)
    }

    @Test
    fun `person present shifts focus upward by bias share`() {
        // 红点：人像未上移或上移份额被改，焦点纵坐标断言会红。
        val plain = computed(FocusCropper.crop(image(personPresent = false)))
        val portrait = computed(FocusCropper.crop(image(personPresent = true)))
        assertEquals(0.5, plain.focus.y, 1e-6)
        assertTrue(portrait.focus.y < plain.focus.y)
        assertEquals(0.5 - FocusCropConstants.PERSON_BIAS_UP, portrait.focus.y, 1e-6)
    }

    @Test
    fun `upward biased focus is clamped inside focus margin`() {
        // 红点：偏上后焦点贴边切空，边距断言会红。
        val result = FocusCropper.crop(image(focusY = 0.05, personPresent = true))
        val focus = computed(result).focus
        assertTrue(focus.y >= FocusCropConstants.FOCUS_MARGIN - 1e-6)
        assertTrue(focus.y <= 1.0 - FocusCropConstants.FOCUS_MARGIN + 1e-6)
    }

    @Test
    fun `focus side point shifts origin toward that edge without leaving source`() {
        // 红点：横焦点偏右时原点未跟随或越出源图，原点区间断言会红。
        val result = FocusCropper.crop(image(srcWidth = 400, srcHeight = 300, focusX = 0.9))
        val rect = computed(result).rect
        assertTrue(rect.x >= 0)
        assertTrue(rect.x + rect.width <= 400)
    }

    @Test
    fun `non positive source size goes to invalid input branch`() {
        // 红点：零尺寸源图被静默兜底，分支断言会红。
        val result = FocusCropper.crop(image(srcWidth = 0))
        assertTrue(result is FocusCropResult.InvalidInput)
    }

    @Test
    fun `non positive target aspect goes to invalid input branch`() {
        // 红点：负纵横比被钳成默认值静默出窗，分支断言会红。
        val result = FocusCropper.crop(image(targetAspect = 0.0))
        assertTrue(result is FocusCropResult.InvalidInput)
    }

    @Test
    fun `out of range focus x goes to invalid input branch`() {
        // 红点：越界焦点被钳成 0.5 静默兜底，分支断言会红。
        val result = FocusCropper.crop(image(focusX = 1.4))
        assertTrue(result is FocusCropResult.InvalidInput)
    }

    @Test
    fun `computed crop rect always stays inside source bounds`() {
        // 红点：钳制失效导致裁窗越出源图，四边区间断言会红。
        val samples = listOf(
            image(srcWidth = 320, srcHeight = 280, targetAspect = 1.0),
            image(srcWidth = 200, srcHeight = 600, targetAspect = 0.6),
            image(srcWidth = 600, srcHeight = 200, targetAspect = 1.6),
        )
        samples.forEach { input ->
            val rect = computed(FocusCropper.crop(input)).rect
            assertTrue(rect.x >= 0)
            assertTrue(rect.y >= 0)
            assertTrue(rect.x + rect.width <= input.srcWidth)
            assertTrue(rect.y + rect.height <= input.srcHeight)
        }
    }

    @Test
    fun `same image twice yields bitwise identical result deterministically`() {
        // 红点：推演混入随机 / 时间抖动导致两次结果发散，相等断言会红。
        val input = image(personPresent = true, focusY = 0.3)
        assertEquals(FocusCropper.crop(input), FocusCropper.crop(input))
    }

    @Test
    fun `explicit focus y is preserved when person flag off`() {
        // 红点：非人像时纵轴被误偏移，焦点纵坐标断言会红。
        val result = FocusCropper.crop(image(focusY = 0.7, personPresent = false))
        assertEquals(0.7, computed(result).focus.y, 1e-6)
    }
}
