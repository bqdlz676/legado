package io.legado.app.core.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WIDGET-HOME-01 桌面组件纯 JVM 内核契约测试（v3 §6.6）。
 *
 * 覆盖派单十条断言：三尺寸模板字段、隐私未同意占位、退出登录清旧数据、后台隐藏敏感书名、
 * 刷新失败 kill switch、刷新幂等、主题切换内容不变、快捷方式白名单与别名拒绝、
 * 厂商路径与分身提醒、未知尺寸/深链/空输入回落不崩。
 * 不测外壳接线（Provider/Manifest/资源），那是 UI 线域内的事。
 */
class WidgetKernelContractTest {

    private fun sampleContent() = WidgetContent(
        bookTitle = "红楼梦",
        chapterTitle = "大观园试才题对额",
        dailyVerse = "假作真时真亦假",
        audioPlaying = true,
        updateReminder = "3 章未读",
    )

    /** 造一个「隐私已同意 + 已登录 + 内容已刷新」的健康态机器。 */
    private fun readyMachine(
        size: WidgetSize = WidgetSize.MEDIUM,
        content: WidgetContent = sampleContent(),
    ): WidgetStateMachine {
        val machine = WidgetStateMachine(size = size, initialThemeKey = "light")
        machine.onPrivacyAgreed()
        machine.onLoginChange(true)
        machine.refresh(content)
        return machine
    }

    // ── ① 尺寸 → 模板映射 ──────────────────────────────────────────────

    @Test
    fun `小尺寸模板只含继续阅读`() {
        assertEquals(
            listOf(WidgetTemplate.READING_CONTINUE),
            WidgetTemplateCatalog.templatesFor(WidgetSize.SMALL),
        )
    }

    @Test
    fun `中尺寸模板含继续阅读与今日章句`() {
        assertEquals(
            listOf(WidgetTemplate.READING_CONTINUE, WidgetTemplate.DAILY_VERSE),
            WidgetTemplateCatalog.templatesFor(WidgetSize.MEDIUM),
        )
    }

    @Test
    fun `大尺寸模板含全部四个槽位`() {
        assertEquals(
            listOf(
                WidgetTemplate.READING_CONTINUE,
                WidgetTemplate.DAILY_VERSE,
                WidgetTemplate.AUDIO_CONTROL,
                WidgetTemplate.UPDATE_REMINDER,
            ),
            WidgetTemplateCatalog.templatesFor(WidgetSize.LARGE),
        )
    }

    @Test
    fun `未知缺失尺寸回落小尺寸不崩`() {
        assertEquals(WidgetSize.SMALL, WidgetSize.fromRaw(null))
        assertEquals(WidgetSize.SMALL, WidgetSize.fromRaw(""))
        assertEquals(WidgetSize.SMALL, WidgetSize.fromRaw("galaxy-x"))
        assertEquals(WidgetSize.LARGE, WidgetSize.fromRaw("LARGE"))
    }

    // ── ② 占位与旧数据清除 ─────────────────────────────────────────────

    @Test
    fun `隐私未同意只出占位且不含书名`() {
        val machine = WidgetStateMachine(WidgetSize.MEDIUM)
        machine.onLoginChange(true)
        machine.refresh(sampleContent()) // 已登录有内容，但隐私未同意

        val model = machine.render()

        assertTrue(model.placeholder)
        assertEquals("", model.bookTitle)
        assertEquals("", model.chapterTitle)
        assertTrue(model.templates.isEmpty())
    }

    @Test
    fun `退出登录清空旧数据只出占位`() {
        val machine = readyMachine()
        machine.onLogout()

        val model = machine.render()

        assertTrue(model.placeholder)
        assertEquals("", model.bookTitle)
        assertEquals("", model.chapterTitle)
        assertEquals("", model.updateReminder)
    }

    @Test
    fun `隐私撤回后回到受限占位态`() {
        val machine = readyMachine()
        machine.onPrivacyRevoked()

        val model = machine.render()

        assertTrue(model.placeholder)
        assertEquals("", model.bookTitle)
    }

    // ── ③ 后台/锁屏隐藏敏感书名 ────────────────────────────────────────

    @Test
    fun `后台或锁屏隐藏敏感书名与章节名`() {
        val machine = readyMachine()
        machine.onBackgroundChanged(true)

        val model = machine.render()

        assertTrue(model.sensitiveHidden)
        assertEquals("", model.bookTitle)
        assertEquals("", model.chapterTitle)
        // 章句不属账号隐私，后台仍展示。
        assertEquals("假作真时真亦假", model.dailyVerse)
    }

    // ── ④ 刷新失败 kill switch ─────────────────────────────────────────

    @Test
    fun `刷新失败占位不显示旧用户数据`() {
        val machine = readyMachine()
        machine.onRefreshFail()

        val model = machine.render()

        assertTrue(model.placeholder)
        assertEquals("", model.bookTitle)
        assertEquals("", model.chapterTitle)
        assertEquals("", model.updateReminder)
    }

    // ── ⑤ 刷新幂等 ─────────────────────────────────────────────────────

    @Test
    fun `同一输入两次刷新渲染结果完全一致`() {
        val first = readyMachine().render()
        val second = readyMachine().render()

        assertEquals(first, second)
    }

    // ── ⑥ 主题切换只换主题键不改内容 ───────────────────────────────────

    @Test
    fun `主题切换内容字段保持不变`() {
        val machine = readyMachine()
        val before = machine.render()

        machine.onThemeChanged("dark")
        val after = machine.render()

        assertEquals(before.bookTitle, after.bookTitle)
        assertEquals(before.chapterTitle, after.chapterTitle)
        assertEquals(before.dailyVerse, after.dailyVerse)
        assertEquals(before.templates, after.templates)
        assertEquals("dark", after.themeKey)
    }

    // ── ⑦ 健康态按尺寸出模板与内容 ────────────────────────────────────

    @Test
    fun `健康态大尺寸出全部槽位并带上内容`() {
        val model = readyMachine(size = WidgetSize.LARGE).render()

        assertFalse(model.placeholder)
        assertEquals(4, model.templates.size)
        assertEquals("红楼梦", model.bookTitle)
        assertEquals("大观园试才题对额", model.chapterTitle)
        assertTrue(model.audioPlaying)
    }

    // ── ⑧ 快捷方式白名单与别名拒绝 ────────────────────────────────────

    @Test
    fun `快捷方式白名单仅允许三项`() {
        assertEquals(3, ShortcutCatalog.ALLOWED.size)
        assertEquals(
            listOf(ShortcutCatalog.CONTINUE_READING, ShortcutCatalog.SEARCH, ShortcutCatalog.SCAN_COVER),
            ShortcutCatalog.ALLOWED.map { it.id },
        )
    }

    @Test
    fun `未知与越权快捷方式被过滤并留诊断`() {
        val result = ShortcutCatalog.filter(
            listOf(ShortcutCatalog.SEARCH, "steal_entry", ShortcutCatalog.CONTINUE_READING),
        )

        assertEquals(
            listOf(ShortcutCatalog.CONTINUE_READING, ShortcutCatalog.SEARCH),
            result.accepted.map { it.id },
        )
        assertEquals(listOf("steal_entry"), result.rejected)
    }

    @Test
    fun `拒绝动态 activity-alias 膨胀`() {
        assertTrue(ShortcutCatalog.rejectDynamicAlias(0).accepted)

        val eightyEight = ShortcutCatalog.rejectDynamicAlias(88)
        assertFalse(eightyEight.accepted)
        assertTrue(eightyEight.reason.contains("88"))

        val negative = ShortcutCatalog.rejectDynamicAlias(-1)
        assertFalse(negative.accepted)
    }

    @Test
    fun `静态深链解析成功未知深链回落空不崩`() {
        assertNotNull(ShortcutCatalog.resolve("legado://shortcut/search"))
        assertNotNull(ShortcutCatalog.resolve("scan_cover"))
        assertNull(ShortcutCatalog.resolve("legado://shortcut/unknown"))
        assertNull(ShortcutCatalog.resolve(null))
        assertNull(ShortcutCatalog.resolve(""))
    }

    // ── ⑨ 添加失败厂商路径与分身提醒 ─────────────────────────────────

    @Test
    fun `华为失败引导给厂商路径并附分身提醒`() {
        val guide = AddWidgetFailGuide.guide("华为")

        assertEquals("华为", guide.vendorName)
        assertTrue(guide.steps.isNotEmpty())
        assertEquals(AddWidgetFailGuide.DUAL_CLONE_REMINDER, guide.dualCloneReminder)
    }

    @Test
    fun `厂商配置缺失回落通用路径且仍附分身提醒`() {
        val nullGuide = AddWidgetFailGuide.guide(null)
        val unknownGuide = AddWidgetFailGuide.guide("planet-x")

        assertEquals("通用", nullGuide.vendorName)
        assertEquals("通用", unknownGuide.vendorName)
        assertTrue(nullGuide.dualCloneReminder.isNotEmpty())
        assertTrue(unknownGuide.steps.isNotEmpty())
    }
}
