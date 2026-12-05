package io.legado.app.ui.book.read.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-258 [HorizontalPresetStore] 纯 JVM 单测：预设载入 / 命中应用 / 缺失兜底 /
 * 主题联动不改排版参数 / 三态兜底。
 */
class HorizontalPresetHostTest {

    private fun samplePresets() = listOf(
        Preset("p-classic", "经典", 15f, 1.4f, 10f, 1),
        Preset("p-wide", "宽栏", 17f, 1.6f, 14f, 2)
    )

    @Test
    fun `初始为无数据态 预设为空 参数全零`() {
        val store = HorizontalPresetStore()

        assertTrue(store.state.isNoData)
        assertEquals(emptyList<Preset>(), store.state.presets)
    }

    @Test
    fun `载入预设列表后状态持有列表且顺序保留`() {
        val store = HorizontalPresetStore()

        store.loadPresets(samplePresets())

        assertEquals(listOf("p-classic", "p-wide"), store.state.presets.map { it.id })
        assertFalse(store.state.usingDefault)
    }

    @Test
    fun `空预设列表回退内置默认并标注使用默认`() {
        val store = HorizontalPresetStore()

        store.loadPresets(emptyList())

        assertTrue(store.state.usingDefault)
        assertEquals(HorizontalPresetStore.DEFAULT_FONT_PT, store.state.fontPt, 0.0001f)
        assertEquals(HorizontalPresetStore.DEFAULT_LINE_GAP, store.state.lineGap, 0.0001f)
        assertEquals(HorizontalPresetStore.DEFAULT_MARGIN_PT, store.state.marginPt, 0.0001f)
        assertEquals(HorizontalPresetStore.DEFAULT_COLUMNS, store.state.columns)
    }

    @Test
    fun `Apply 命中预设后字号行距边距栏数更新`() {
        val store = HorizontalPresetStore()
        store.loadPresets(samplePresets())

        store.apply("p-wide")

        assertEquals(17f, store.state.fontPt, 0.0001f)
        assertEquals(1.6f, store.state.lineGap, 0.0001f)
        assertEquals(14f, store.state.marginPt, 0.0001f)
        assertEquals(2, store.state.columns)
        assertTrue(store.applying)
    }

    @Test
    fun `Apply 未命中id落失败态 原因具体 已有列表保留`() {
        val store = HorizontalPresetStore()
        store.loadPresets(samplePresets())

        store.apply("p-missing")

        assertTrue(store.state.isFailure)
        assertEquals("预设 p-missing 未找到，已保留当前排版", store.state.error)
        assertEquals(2, store.state.presets.size)
    }

    @Test
    fun `SaveAs 登记保存副作用`() {
        val saved = mutableListOf<String>()
        val store = HorizontalPresetStore(onSaveAsRequested = { saved += it })
        store.loadPresets(samplePresets())

        store.saveAs("my-preset")

        assertEquals(listOf("my-preset"), saved)
    }

    @Test
    fun `SaveAs 空白名称落失败态 不登记副作用`() {
        val saved = mutableListOf<String>()
        val store = HorizontalPresetStore(onSaveAsRequested = { saved += it })

        store.saveAs("   ")

        assertTrue(store.state.isFailure)
        assertEquals("预设名称不能为空", store.state.error)
        assertEquals(emptyList<String>(), saved)
    }

    @Test
    fun `主题切换回调不改字号行距边距栏数`() {
        val store = HorizontalPresetStore()
        store.loadPresets(samplePresets())
        store.apply("p-wide")
        store.onApplySucceeded()

        store.onThemeChanged()

        assertEquals(17f, store.state.fontPt, 0.0001f)
        assertEquals(1.6f, store.state.lineGap, 0.0001f)
        assertEquals(14f, store.state.marginPt, 0.0001f)
        assertEquals(2, store.state.columns)
    }

    @Test
    fun `Apply 动作经分发入口命中目标预设`() {
        val applied = mutableListOf<String>()
        val store = HorizontalPresetStore(onApplyRequested = { applied += it })
        store.loadPresets(samplePresets())

        store.dispatch(PresetAction.Apply("p-classic"))

        assertEquals(listOf("p-classic"), applied)
        assertEquals(15f, store.state.fontPt, 0.0001f)
    }

    @Test
    fun `SaveAs 动作经分发入口登记副作用`() {
        val saved = mutableListOf<String>()
        val store = HorizontalPresetStore(onSaveAsRequested = { saved += it })

        store.dispatch(PresetAction.SaveAs("quick"))

        assertEquals(listOf("quick"), saved)
    }

    @Test
    fun `栏数保底为1 命中预设栏数不允许为0`() {
        val store = HorizontalPresetStore()
        store.loadPresets(listOf(Preset("zero", "零栏", 16f, 1.5f, 12f, 0)))

        store.apply("zero")

        assertEquals(1, store.state.columns)
    }

    @Test
    fun `应用失败兜底后排版参数保留原值`() {
        val store = HorizontalPresetStore()
        store.loadPresets(samplePresets())
        store.apply("p-classic")
        store.onApplySucceeded()

        store.applyFailure("存储不可用")

        assertFalse(store.applying)
        assertEquals("存储不可用", store.state.error)
        assertEquals(15f, store.state.fontPt, 0.0001f)
    }

    @Test
    fun `应用成功后退出加载态`() {
        val store = HorizontalPresetStore()
        store.loadPresets(samplePresets())
        store.apply("p-wide")
        assertTrue(store.applying)

        store.onApplySucceeded()

        assertFalse(store.applying)
        assertEquals(null, store.state.error)
    }

    @Test
    fun `失败原因空白兜底为固定文案`() {
        val store = HorizontalPresetStore()

        store.applyFailure("")

        assertEquals("预设应用失败", store.state.error)
    }

    @Test
    fun `State 不可变 copy 不改写原对象`() {
        val original = PresetState(16f, 1.5f, 12f, 1, samplePresets())
        val copied = original.copy(fontPt = 18f, error = "e")

        assertEquals(16f, original.fontPt, 0.0001f)
        assertEquals(null, original.error)
        assertEquals(18f, copied.fontPt, 0.0001f)
    }
}
