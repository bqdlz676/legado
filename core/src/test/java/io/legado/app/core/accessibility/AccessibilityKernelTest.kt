package io.legado.app.core.accessibility

import io.legado.app.core.accessibility.A11yLabelRegistry
import io.legado.app.core.accessibility.A11yLabelRegistry.KEY_BACK
import io.legado.app.core.accessibility.A11yLabelRegistry.KEY_CONTINUE_READING
import io.legado.app.core.accessibility.A11yLabelRegistry.KEY_CONTROL_KEYS
import io.legado.app.core.accessibility.A11yLabelRegistry.KEY_ORIGINAL_TEXT
import io.legado.app.core.accessibility.A11yLabelRegistry.KEY_PLAY_PAUSE
import io.legado.app.core.accessibility.CareModeStyle
import io.legado.app.core.accessibility.CareModeStyle.CareScale
import io.legado.app.core.accessibility.FocusOrderContract
import io.legado.app.core.accessibility.FocusOrderContract.FocusNode
import io.legado.app.core.accessibility.FocusOrderContract.MainPath
import io.legado.app.core.accessibility.FocusOrderContract.PathCheck
import io.legado.app.core.accessibility.LazySemanticsPolicy
import io.legado.app.core.accessibility.ReducedMotionPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 适老与无障碍内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：关怀三档联动倍率与触达尺寸、未知档位回落、字号封顶、关键控件标签非空、
 * 缺 key 兜底、kill switch 异常回落、主线书架→阅读→听书可达、懒构建只建当前屏、动效减弱退静态、
 * 空输入不崩。每条用例标注「改坏哪条规则会让它红」。本文件不改动生产件，不跑编译、不接读屏层。
 */
class AccessibilityKernelTest {

    @Test
    fun `三档关怀模式倍率与触达尺寸联动递增`() {
        // 红点：档位倍率 / 行距不递增，或关怀档触达尺寸低于 48dp，本用例红。
        val std = CareModeStyle.resolve(CareScale.STANDARD)
        val large = CareModeStyle.resolve(CareScale.LARGE)
        val extra = CareModeStyle.resolve(CareScale.EXTRA_LARGE)
        assertTrue(large.fontScale > std.fontScale)
        assertTrue(extra.fontScale > large.fontScale)
        assertTrue(extra.lineHeightRatio > large.lineHeightRatio)
        assertTrue(large.minTouchDp >= 48)
        assertTrue(extra.minTouchDp >= 48)
    }

    @Test
    fun `未知档位名回落标准档不给空白档`() {
        // 红点：null / 空串 / 未知词落到非标准档或抛异常，本用例红。
        assertEquals(CareScale.STANDARD, CareModeStyle.resolve(null).scale)
        assertEquals(CareScale.STANDARD, CareModeStyle.resolve("not-a-scale").scale)
        assertEquals(1.00f, CareModeStyle.resolve("").fontScale, 1e-6f)
    }

    @Test
    fun `请求大字体倍率封顶不溢出并置 capped 标志`() {
        // 红点：超限倍率未截断、或 capped 标志缺失，大字体把布局撑破，本用例红。
        val capped = CareModeStyle.resolveRequested("extra_large", 2.2f)
        assertTrue(capped.capped)
        assertEquals(CareModeStyle.MAX_FONT_SCALE, capped.fontScale, 1e-6f)
        val normal = CareModeStyle.resolveRequested("large", 1.1f)
        assertFalse(normal.capped)
        assertTrue(normal.fontScale < CareModeStyle.MAX_FONT_SCALE)
    }

    @Test
    fun `关键控件标签与描述全部非空`() {
        // 红点：任一关键控件 label / description 空白，TalkBack 无文本替代，本用例红。
        assertTrue(A11yLabelRegistry.keyControlsComplete())
        KEY_CONTROL_KEYS.forEach { key ->
            val label = A11yLabelRegistry.labelFor(key)
            assertTrue(label.label.isNotBlank())
            assertTrue(label.description.isNotBlank())
        }
    }

    @Test
    fun `未登记 key 兜底标签非空白不返回空串`() {
        // 红点：缺 key 返回空白标签或 null，本用例红。
        val fallback = A11yLabelRegistry.labelFor("some.unknown.control")
        assertTrue(fallback.label.isNotBlank())
        assertTrue(fallback.description.isNotBlank())
    }

    @Test
    fun `标签构建抛异常 kill switch 仍带关键控件文本标签`() {
        // 红点：builder 抛异常时关键控件丢失文本标签，本用例红。
        val label = A11yLabelRegistry.safeLabel(KEY_BACK) {
            throw IllegalStateException("semantics build boom")
        }
        assertEquals("返回", label.label)
        assertTrue(label.description.isNotBlank())
    }

    @Test
    fun `主线书架阅读听书可达且焦点顺序确定`() {
        // 红点：三步缺一、或焦点顺序随输入漂移，TalkBack 走不通主线，本用例红。
        val shelf = listOf(FocusNode("s1", MainPath.SHELF, KEY_CONTINUE_READING, 0, "继续阅读"))
        val reading = listOf(FocusNode("r1", MainPath.READING, KEY_ORIGINAL_TEXT, 1, "回原文"))
        val audio = listOf(FocusNode("a1", MainPath.AUDIOBOOK, KEY_PLAY_PAUSE, 2, "播放或暂停"))
        val check = FocusOrderContract.checkMainPath(shelf, reading, audio)
        assertTrue(check is PathCheck.Ready)
        val ready = check as PathCheck.Ready
        assertEquals("s1", ready.byPage.getValue(MainPath.SHELF).single().id)
        assertEquals("r1", ready.byPage.getValue(MainPath.READING).single().id)
        assertEquals("a1", ready.byPage.getValue(MainPath.AUDIOBOOK).single().id)
        // 下一焦点按确定顺序：书架首点 → 阅读首点。
        val next = FocusOrderContract.nextFocus(shelf + reading + audio, "s1")
        assertEquals("r1", next?.id)
    }

    @Test
    fun `主线缺页返回 Missing 态不崩溃`() {
        // 红点：缺页抛异常或冒充就绪，本用例红。
        val check = FocusOrderContract.checkMainPath(
            shelf = listOf(FocusNode("s1", MainPath.SHELF, KEY_CONTINUE_READING, 0, "继续阅读")),
            reading = emptyList(),
            audiobook = listOf(FocusNode("a1", MainPath.AUDIOBOOK, KEY_PLAY_PAUSE, 0, "播放或暂停")),
        )
        assertTrue(check is PathCheck.Missing)
        assertEquals(MainPath.READING, (check as PathCheck.Missing).step)
    }

    @Test
    fun `懒构建只给当前屏窗口且不越界`() {
        // 红点：窗口越出 [0, total) 或可见数超上限，长列表被全树拖慢，本用例红。
        val plan = LazySemanticsPolicy.plan(total = 50, anchorIndex = 40, visibleCap = 10)
        assertFalse(plan.buildAll)
        assertTrue(plan.window.startIndex >= 0)
        assertTrue(plan.window.startIndex + plan.window.visibleCount <= 50)
        assertTrue(plan.window.visibleCount <= 10)
        // 锚点贴近末尾时窗口回收到尾部，不越界。
        val tail = LazySemanticsPolicy.plan(total = 50, anchorIndex = 49, visibleCap = 10)
        assertTrue(tail.window.startIndex + tail.window.visibleCount <= 50)
    }

    @Test
    fun `长列表不全树构建短列表允许全量`() {
        // 红点：长列表 buildAll=true 拖慢 TalkBack，或短列表被错误懒建，本用例红。
        val longList = LazySemanticsPolicy.plan(total = 50)
        assertFalse(longList.buildAll)
        val shortList = LazySemanticsPolicy.plan(total = 8)
        assertTrue(shortList.buildAll)
        assertEquals(8, shortList.window.visibleCount)
    }

    @Test
    fun `减弱动效退静态不阻塞且文本标签保留`() {
        // 红点：减弱后阻塞交互、或文本标签被摘掉，本用例红。
        val reduced = ReducedMotionPolicy.policy(reducedMotionEnabled = true)
        assertTrue(reduced.degradeToStatic)
        assertFalse(reduced.blockInteraction)
        assertTrue(reduced.keepTextLabel)
        assertEquals("返回", ReducedMotionPolicy.staticLabel("返回"))
        val full = ReducedMotionPolicy.policy(reducedMotionEnabled = false)
        assertFalse(full.degradeToStatic)
        assertTrue(full.keepTextLabel)
    }

    @Test
    fun `空输入不崩：空节点下一焦点为空`() {
        // 红点：空表抛异常或返回伪焦点，本用例红。
        assertNull(FocusOrderContract.nextFocus(emptyList(), "unknown"))
        assertTrue(FocusOrderContract.ordered(emptyList()).isEmpty())
    }
}
