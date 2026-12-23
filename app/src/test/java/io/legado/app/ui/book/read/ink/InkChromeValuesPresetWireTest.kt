package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoTemplate
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 出厂预设接线单测（阶段三 W99，判据 X31，离线 JVM，不触 Android / ReadTipConfig /
 * ReadBook / ReadBookConfig / Compose）。
 *
 * 覆盖：
 *  - 三套预设 × 六槽绑定（18 条）：槽位归属 / 顺序 / 旧类型编号 / 自定义模板串逐字钉死；
 *  - STANDARD 与今日 `bindings()` 默认口径逐字节对齐（3 条）：缺省实参等价 STANDARD、
 *    六槽模板与预设方案逐字一致、槽位顺序与既有六槽顺序一致且类型编号全 0；
 *  - `PresetValidation.Invalid` 方案门禁（3 条）：未知占位符 / 同槽重复 / 启用槽空模板
 *    一律返回空绑定列表，不进入装配。
 *
 * 口径实读自主体：六槽顺序见 `InkChromeSix.slots`；模板常量见 `ReaderInfoTemplate`；
 * 预设方案见 `InkChromePreset`；绑定工厂 `InkChromeSix.bindingsOf` 与 `InkChromeValues.bindings()`
 * 同一入口。本件不接线到配置层。
 */
class InkChromeValuesPresetWireTest {

    private val pageTotalPages =
        "${ReaderInfoTemplate.PAGE}/${ReaderInfoTemplate.TOTAL_PAGES}"
    private val fullHeaderLeft =
        "${ReaderInfoTemplate.BOOK_NAME}·" +
            "${ReaderInfoTemplate.CHAPTER}/${ReaderInfoTemplate.TOTAL_CHAPTERS}"
    private val fullFooterMiddle =
        "${ReaderInfoTemplate.READ_PROGRESS}（" +
            "${ReaderInfoTemplate.CHAPTER}/${ReaderInfoTemplate.TOTAL_CHAPTERS}）"

    /** 六槽固定顺序：页眉左 / 中 / 右 → 页脚左 / 中 / 右（对齐 `InkChromeSix.slots`）。 */
    private val slotPairs = listOf(
        ChromeRegion.Header to ChromeSlot.Left,
        ChromeRegion.Header to ChromeSlot.Middle,
        ChromeRegion.Header to ChromeSlot.Right,
        ChromeRegion.Footer to ChromeSlot.Left,
        ChromeRegion.Footer to ChromeSlot.Middle,
        ChromeRegion.Footer to ChromeSlot.Right,
    )

    private fun bindings(preset: ChromePreset): List<ChromeBinding> =
        InkChromeValues.bindingsForPreset(preset)

    // ------------------------------------------------------------------
    // 一、极简 MINIMAL：页眉中 {章节}，页脚中 {阅读进度}，其余四槽关闭
    // ------------------------------------------------------------------

    @Test
    fun `极简 页眉左槽关闭 绑定模板为空`() {
        val binding = bindings(ChromePreset.MINIMAL)[0]
        assertEquals(ChromeRegion.Header to ChromeSlot.Left, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals("", binding.customTemplate)
    }

    @Test
    fun `极简 页眉中槽启用 模板为章节`() {
        val binding = bindings(ChromePreset.MINIMAL)[1]
        assertEquals(ChromeRegion.Header to ChromeSlot.Middle, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(ReaderInfoTemplate.CHAPTER_TITLE, binding.customTemplate)
    }

    @Test
    fun `极简 页眉右槽关闭 绑定模板为空`() {
        val binding = bindings(ChromePreset.MINIMAL)[2]
        assertEquals(ChromeRegion.Header to ChromeSlot.Right, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals("", binding.customTemplate)
    }

    @Test
    fun `极简 页脚左槽关闭 绑定模板为空`() {
        val binding = bindings(ChromePreset.MINIMAL)[3]
        assertEquals(ChromeRegion.Footer to ChromeSlot.Left, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals("", binding.customTemplate)
    }

    @Test
    fun `极简 页脚中槽启用 模板为阅读进度`() {
        val binding = bindings(ChromePreset.MINIMAL)[4]
        assertEquals(ChromeRegion.Footer to ChromeSlot.Middle, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(ReaderInfoTemplate.READ_PROGRESS, binding.customTemplate)
    }

    @Test
    fun `极简 页脚右槽关闭 绑定模板为空`() {
        val binding = bindings(ChromePreset.MINIMAL)[5]
        assertEquals(ChromeRegion.Footer to ChromeSlot.Right, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals("", binding.customTemplate)
    }

    // ------------------------------------------------------------------
    // 二、标准 STANDARD：页眉 书名/章节/时间，页脚 页码总页数/进度/剩余时长
    // ------------------------------------------------------------------

    @Test
    fun `标准 页眉左槽启用 模板为书名`() {
        val binding = bindings(ChromePreset.STANDARD)[0]
        assertEquals(ChromeRegion.Header to ChromeSlot.Left, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(ReaderInfoTemplate.BOOK_NAME, binding.customTemplate)
    }

    @Test
    fun `标准 页眉中槽启用 模板为章节`() {
        val binding = bindings(ChromePreset.STANDARD)[1]
        assertEquals(ChromeRegion.Header to ChromeSlot.Middle, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(ReaderInfoTemplate.CHAPTER_TITLE, binding.customTemplate)
    }

    @Test
    fun `标准 页眉右槽启用 模板为时间`() {
        val binding = bindings(ChromePreset.STANDARD)[2]
        assertEquals(ChromeRegion.Header to ChromeSlot.Right, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(ReaderInfoTemplate.TIME, binding.customTemplate)
    }

    @Test
    fun `标准 页脚左槽启用 模板为页码斜杠总页数`() {
        val binding = bindings(ChromePreset.STANDARD)[3]
        assertEquals(ChromeRegion.Footer to ChromeSlot.Left, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(pageTotalPages, binding.customTemplate)
    }

    @Test
    fun `标准 页脚中槽启用 模板为阅读进度`() {
        val binding = bindings(ChromePreset.STANDARD)[4]
        assertEquals(ChromeRegion.Footer to ChromeSlot.Middle, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(ReaderInfoTemplate.READ_PROGRESS, binding.customTemplate)
    }

    @Test
    fun `标准 页脚右槽启用 模板为剩余时长`() {
        val binding = bindings(ChromePreset.STANDARD)[5]
        assertEquals(ChromeRegion.Footer to ChromeSlot.Right, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(ReaderInfoTemplate.REMAIN, binding.customTemplate)
    }

    // ------------------------------------------------------------------
    // 三、信息全 FULL：页眉左 书名·章序/章总数，页脚中 进度（章序/章总数）
    // ------------------------------------------------------------------

    @Test
    fun `信息全 页眉左槽启用 模板为书名点章序斜杠章总数`() {
        val binding = bindings(ChromePreset.FULL)[0]
        assertEquals(ChromeRegion.Header to ChromeSlot.Left, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(fullHeaderLeft, binding.customTemplate)
    }

    @Test
    fun `信息全 页眉中槽启用 模板为章节`() {
        val binding = bindings(ChromePreset.FULL)[1]
        assertEquals(ChromeRegion.Header to ChromeSlot.Middle, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(ReaderInfoTemplate.CHAPTER_TITLE, binding.customTemplate)
    }

    @Test
    fun `信息全 页眉右槽启用 模板为时间`() {
        val binding = bindings(ChromePreset.FULL)[2]
        assertEquals(ChromeRegion.Header to ChromeSlot.Right, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(ReaderInfoTemplate.TIME, binding.customTemplate)
    }

    @Test
    fun `信息全 页脚左槽启用 模板为页码斜杠总页数`() {
        val binding = bindings(ChromePreset.FULL)[3]
        assertEquals(ChromeRegion.Footer to ChromeSlot.Left, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(pageTotalPages, binding.customTemplate)
    }

    @Test
    fun `信息全 页脚中槽启用 模板为进度括号章序斜杠章总数`() {
        val binding = bindings(ChromePreset.FULL)[4]
        assertEquals(ChromeRegion.Footer to ChromeSlot.Middle, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(fullFooterMiddle, binding.customTemplate)
    }

    @Test
    fun `信息全 页脚右槽启用 模板为剩余时长`() {
        val binding = bindings(ChromePreset.FULL)[5]
        assertEquals(ChromeRegion.Footer to ChromeSlot.Right, binding.region to binding.slot)
        assertEquals(0, binding.legacyType)
        assertEquals(ReaderInfoTemplate.REMAIN, binding.customTemplate)
    }

    // ------------------------------------------------------------------
    // 四、STANDARD 与今日 bindings() 默认口径逐字节对齐（3 条）
    // ------------------------------------------------------------------

    @Test
    fun `缺省预设实参 与显式 STANDARD 六槽绑定逐字段相等`() {
        // preset 缺省 = STANDARD：不传参与显式传 STANDARD 产出同一份绑定，默认零变化。
        val defaultBindings = InkChromeValues.bindingsForPreset()
        val standardBindings = InkChromeValues.bindingsForPreset(ChromePreset.STANDARD)
        assertEquals(6, defaultBindings.size)
        assertEquals(standardBindings, defaultBindings)
    }

    @Test
    fun `标准 六槽自定义模板串 与预设方案逐字一致`() {
        val standard = bindings(ChromePreset.STANDARD)
        assertEquals(
            listOf(
                ReaderInfoTemplate.BOOK_NAME,
                ReaderInfoTemplate.CHAPTER_TITLE,
                ReaderInfoTemplate.TIME,
                pageTotalPages,
                ReaderInfoTemplate.READ_PROGRESS,
                ReaderInfoTemplate.REMAIN,
            ),
            standard.map { it.customTemplate },
        )
    }

    @Test
    fun `标准 六槽槽位顺序与既有六槽顺序一致 旧类型编号全 0`() {
        val standard = bindings(ChromePreset.STANDARD)
        assertEquals(slotPairs, standard.map { it.region to it.slot })
        assertEquals(listOf(0, 0, 0, 0, 0, 0), standard.map { it.legacyType })
    }

    // ------------------------------------------------------------------
    // 五、Invalid 方案门禁：不进入装配，返回空绑定列表（3 条）
    // ------------------------------------------------------------------

    @Test
    fun `未知占位符方案 门禁返回空绑定表`() {
        val plan = singleSlotPlan("{电量百分比}", enabled = true)
        val result = InkChromeValues.bindingsForPresetPlan(plan)
        assertEquals(0, result.size)
    }

    @Test
    fun `同槽重复占位符方案 门禁返回空绑定表`() {
        val plan = singleSlotPlan(
            "${ReaderInfoTemplate.CHAPTER_TITLE}/${ReaderInfoTemplate.CHAPTER_TITLE}",
            enabled = true,
        )
        val result = InkChromeValues.bindingsForPresetPlan(plan)
        assertEquals(0, result.size)
    }

    @Test
    fun `启用槽空模板方案 门禁返回空绑定表`() {
        val plan = singleSlotPlan("", enabled = true)
        val result = InkChromeValues.bindingsForPresetPlan(plan)
        assertEquals(0, result.size)
    }

    /** 构造只有页眉左槽启用、其余五槽关闭的方案，用于 Invalid 门禁分支夹具。 */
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
