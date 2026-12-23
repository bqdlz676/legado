package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 出厂页眉页脚预设单测（阶段三 W96，判据 X25，离线 JVM，不触 Android / 配置 / ReadBook）。
 *
 * 覆盖：
 *  - 三套预设 × 六槽模板非空 / 精确串（18 条）；
 *  - 占位符集合与六槽模板抽取一致，且全部在 12 个在册占位符之内（3 条）；
 *  - 违规检测：未知占位符 / 同槽重复占位符 / 启用槽空模板（3 条）；
 *  - 模板列表槽位顺序、三套出厂预设校验全通过、关闭槽空模板不误伤（4 条）。
 *
 * 口径实读自主体：在册占位符清单见 `ReaderInfoTemplate.placeholders`
 * （`ReaderInfoTemplate.kt:35-39`）；六槽顺序见 `InkChromeSix.slots`
 * （`InkChromeSix.kt:110-117`）。本件不接线、不改 `InkChromeSix`。
 */
class InkChromePresetTest {

    // ------------------------------------------------------------------
    // 一、极简 MINIMAL：页眉中 {章节}，页脚中 {阅读进度}，其余槽关闭
    // ------------------------------------------------------------------

    @Test
    fun `极简 页眉左槽关闭 模板为空`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.MINIMAL)
        assertFalse(plan.headerLeft.enabled)
        assertEquals("", plan.headerLeft.template)
    }

    @Test
    fun `极简 页眉中槽启用 模板为章节`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.MINIMAL)
        assertTrue(plan.headerMiddle.enabled)
        assertEquals(ReaderInfoTemplate.CHAPTER_TITLE, plan.headerMiddle.template)
    }

    @Test
    fun `极简 页眉右槽关闭 模板为空`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.MINIMAL)
        assertFalse(plan.headerRight.enabled)
        assertEquals("", plan.headerRight.template)
    }

    @Test
    fun `极简 页脚左槽关闭 模板为空`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.MINIMAL)
        assertFalse(plan.footerLeft.enabled)
        assertEquals("", plan.footerLeft.template)
    }

    @Test
    fun `极简 页脚中槽启用 模板为阅读进度`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.MINIMAL)
        assertTrue(plan.footerMiddle.enabled)
        assertEquals(ReaderInfoTemplate.READ_PROGRESS, plan.footerMiddle.template)
    }

    @Test
    fun `极简 页脚右槽关闭 模板为空`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.MINIMAL)
        assertFalse(plan.footerRight.enabled)
        assertEquals("", plan.footerRight.template)
    }

    // ------------------------------------------------------------------
    // 二、标准 STANDARD：页眉 书名/章节/时间，页脚 页码总页数/进度/剩余时长
    // ------------------------------------------------------------------

    @Test
    fun `标准 页眉左槽启用 模板为书名`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.STANDARD)
        assertTrue(plan.headerLeft.enabled)
        assertEquals(ReaderInfoTemplate.BOOK_NAME, plan.headerLeft.template)
    }

    @Test
    fun `标准 页眉中槽启用 模板为章节`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.STANDARD)
        assertTrue(plan.headerMiddle.enabled)
        assertEquals(ReaderInfoTemplate.CHAPTER_TITLE, plan.headerMiddle.template)
    }

    @Test
    fun `标准 页眉右槽启用 模板为时间`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.STANDARD)
        assertTrue(plan.headerRight.enabled)
        assertEquals(ReaderInfoTemplate.TIME, plan.headerRight.template)
    }

    @Test
    fun `标准 页脚左槽启用 模板为页码斜杠总页数`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.STANDARD)
        assertTrue(plan.footerLeft.enabled)
        assertEquals(
            "${ReaderInfoTemplate.PAGE}/${ReaderInfoTemplate.TOTAL_PAGES}",
            plan.footerLeft.template,
        )
    }

    @Test
    fun `标准 页脚中槽启用 模板为阅读进度`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.STANDARD)
        assertTrue(plan.footerMiddle.enabled)
        assertEquals(ReaderInfoTemplate.READ_PROGRESS, plan.footerMiddle.template)
    }

    @Test
    fun `标准 页脚右槽启用 模板为剩余时长`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.STANDARD)
        assertTrue(plan.footerRight.enabled)
        assertEquals(ReaderInfoTemplate.REMAIN, plan.footerRight.template)
    }

    // ------------------------------------------------------------------
    // 三、信息全 FULL：页眉左 书名·章序/章总数，页脚中 进度（章序/章总数）
    // ------------------------------------------------------------------

    @Test
    fun `信息全 页眉左槽启用 模板为书名点章序斜杠章总数`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.FULL)
        assertTrue(plan.headerLeft.enabled)
        assertEquals(
            "${ReaderInfoTemplate.BOOK_NAME}·" +
                "${ReaderInfoTemplate.CHAPTER}/${ReaderInfoTemplate.TOTAL_CHAPTERS}",
            plan.headerLeft.template,
        )
    }

    @Test
    fun `信息全 页眉中槽启用 模板为章节`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.FULL)
        assertTrue(plan.headerMiddle.enabled)
        assertEquals(ReaderInfoTemplate.CHAPTER_TITLE, plan.headerMiddle.template)
    }

    @Test
    fun `信息全 页眉右槽启用 模板为时间`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.FULL)
        assertTrue(plan.headerRight.enabled)
        assertEquals(ReaderInfoTemplate.TIME, plan.headerRight.template)
    }

    @Test
    fun `信息全 页脚左槽启用 模板为页码斜杠总页数`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.FULL)
        assertTrue(plan.footerLeft.enabled)
        assertEquals(
            "${ReaderInfoTemplate.PAGE}/${ReaderInfoTemplate.TOTAL_PAGES}",
            plan.footerLeft.template,
        )
    }

    @Test
    fun `信息全 页脚中槽启用 模板为进度括号章序斜杠章总数`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.FULL)
        assertTrue(plan.footerMiddle.enabled)
        assertEquals(
            "${ReaderInfoTemplate.READ_PROGRESS}（" +
                "${ReaderInfoTemplate.CHAPTER}/${ReaderInfoTemplate.TOTAL_CHAPTERS}）",
            plan.footerMiddle.template,
        )
    }

    @Test
    fun `信息全 页脚右槽启用 模板为剩余时长`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.FULL)
        assertTrue(plan.footerRight.enabled)
        assertEquals(ReaderInfoTemplate.REMAIN, plan.footerRight.template)
    }

    // ------------------------------------------------------------------
    // 四、占位符集合与模板一致性（3 条）
    // ------------------------------------------------------------------

    @Test
    fun `极简 占位符集合与六槽模板抽取一致且全部在册`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.MINIMAL)
        val expected = InkChromePreset.placeholdersOf(plan)
        assertEquals(expected, InkChromePreset.presetExtraPlaceholders(ChromePreset.MINIMAL))
        assertTrue(expected.all { it in ReaderInfoTemplate.placeholders })
        assertEquals(2, expected.size)
    }

    @Test
    fun `标准 占位符集合与六槽模板抽取一致且全部在册`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.STANDARD)
        val expected = InkChromePreset.placeholdersOf(plan)
        assertEquals(expected, InkChromePreset.presetExtraPlaceholders(ChromePreset.STANDARD))
        assertTrue(expected.all { it in ReaderInfoTemplate.placeholders })
        assertEquals(7, expected.size)
    }

    @Test
    fun `信息全 占位符集合与六槽模板抽取一致且全部在册`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.FULL)
        val expected = InkChromePreset.placeholdersOf(plan)
        assertEquals(expected, InkChromePreset.presetExtraPlaceholders(ChromePreset.FULL))
        assertTrue(expected.all { it in ReaderInfoTemplate.placeholders })
        assertEquals(9, expected.size)
    }

    // ------------------------------------------------------------------
    // 五、违规检测：未知占位符 / 同槽重复 / 启用槽空模板
    // ------------------------------------------------------------------

    @Test
    fun `未知占位符 校验判 Invalid 并标出 UNKNOWN_PLACEHOLDER`() {
        val result = InkChromePreset.validate(singleSlotPlan("{电量百分比}", enabled = true))
        assertTrue(result is PresetValidation.Invalid)
        val issues = (result as PresetValidation.Invalid).issues
        assertEquals(listOf(PresetIssue.UNKNOWN_PLACEHOLDER), issues)
    }

    @Test
    fun `同槽重复占位符 校验判 Invalid 并标出 DUPLICATE_PLACEHOLDER`() {
        val result = InkChromePreset.validate(singleSlotPlan("{章节}/{章节}", enabled = true))
        assertTrue(result is PresetValidation.Invalid)
        val issues = (result as PresetValidation.Invalid).issues
        assertEquals(listOf(PresetIssue.DUPLICATE_PLACEHOLDER), issues)
    }

    @Test
    fun `启用槽空模板 校验判 Invalid 并标出 EMPTY_TEMPLATE`() {
        val result = InkChromePreset.validate(singleSlotPlan("", enabled = true))
        assertTrue(result is PresetValidation.Invalid)
        val issues = (result as PresetValidation.Invalid).issues
        assertEquals(listOf(PresetIssue.EMPTY_TEMPLATE), issues)
    }

    // ------------------------------------------------------------------
    // 六、顺序 / 出厂有效性 / 关闭槽不误伤
    // ------------------------------------------------------------------

    @Test
    fun `模板列表按页眉左中右页脚左中右顺序与方案一致`() {
        val plan = InkChromePreset.presetSlots(ChromePreset.STANDARD)
        val templates = InkChromePreset.presetToTemplates(ChromePreset.STANDARD)
        assertEquals(plan.templates(), templates)
        assertEquals(6, templates.size)
    }

    @Test
    fun `三套出厂预设校验全部通过`() {
        ChromePreset.values().forEach { preset ->
            val result = InkChromePreset.validate(InkChromePreset.presetSlots(preset))
            assertEquals(PresetValidation.Valid, result)
        }
    }

    @Test
    fun `关闭槽空模板不判空模板问题`() {
        val result = InkChromePreset.validate(singleSlotPlan("", enabled = false))
        assertEquals(PresetValidation.Valid, result)
    }

    /** 构造只有页眉左槽启用、其余五槽关闭的方案，用于违规分支夹具。 */
    private fun singleSlotPlan(template: String, enabled: Boolean): PresetSlotPlan =
        PresetSlotPlan(
            headerLeft = PresetSlot(template, enabled),
            headerMiddle = PresetSlot("", enabled = false),
            headerRight = PresetSlot("", enabled = false),
            footerLeft = PresetSlot("", enabled = false),
            footerMiddle = PresetSlot("", enabled = false),
            footerRight = PresetSlot("", enabled = false),
        )
}
