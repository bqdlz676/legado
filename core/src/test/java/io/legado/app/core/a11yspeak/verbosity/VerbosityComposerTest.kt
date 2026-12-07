package io.legado.app.core.a11yspeak.verbosity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 详略档位编排单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：缺档 / 未知回中档、三档角色过滤、规范序重排、上限截尾、
 * 切换结论记录上一档位；每条用例标注「改坏哪条规则会让它红」。
 */
class VerbosityComposerTest {

    /** 夹具快捷构造片段。 */
    private fun frag(role: VerboseRole, text: String) = VerboseFragment(role = role, text = text)

    /** 取就绪结果；非 Ready 直接失败，避免后续断言空指针。 */
    private fun ready(result: VerbosityComposer.ComposeResult): VerbosityComposer.ComposeResult.Ready =
        when (result) {
            is VerbosityComposer.ComposeResult.Ready -> result
            is VerbosityComposer.ComposeResult.EmptyInput -> error("期望 Ready，实际 EmptyInput")
        }

    @Test
    fun `缺档输入回落中档并标记兜底`() {
        // 红点：null 档位抛异常或落偏高档 / 简读，本用例红。
        val result = ready(
            VerbosityComposer.compose(listOf(frag(VerboseRole.BODY, "正文")), null, nowMs = 1L),
        )
        assertEquals(VerbosityLevel.STANDARD, result.trace.level)
        assertTrue(result.trace.fallbackUsed)
    }

    @Test
    fun `未知档位字面值回落中档`() {
        // 红点：未知档位被当成合法档，或兜底标记缺失，本用例红。
        val result = ready(
            VerbosityComposer.compose(listOf(frag(VerboseRole.BODY, "正文")), "极致", nowMs = 2L),
        )
        assertEquals(VerbosityLevel.STANDARD, result.trace.level)
        assertTrue(result.trace.fallbackUsed)
    }

    @Test
    fun `简读档过滤夹批引用页码`() {
        // 红点：简读仍收录 NOTE / QUOTE / PAGE，本用例红。
        val result = ready(
            VerbosityComposer.compose(
                listOf(
                    frag(VerboseRole.TITLE, "题"),
                    frag(VerboseRole.BODY, "文"),
                    frag(VerboseRole.NOTE, "注"),
                    frag(VerboseRole.QUOTE, "引"),
                    frag(VerboseRole.PAGE, "页"),
                ),
                "brief",
                nowMs = 3L,
            ),
        )
        assertEquals(2, result.fragments.size)
        assertFalse(result.fragments.any { it.role == VerboseRole.NOTE })
        assertFalse(result.fragments.any { it.role == VerboseRole.QUOTE })
        assertFalse(result.fragments.any { it.role == VerboseRole.PAGE })
    }

    @Test
    fun `全读档保留全部角色`() {
        // 红点：全读仍丢角色，本用例红。
        val result = ready(
            VerbosityComposer.compose(
                listOf(
                    frag(VerboseRole.TITLE, "题"),
                    frag(VerboseRole.NOTE, "注"),
                    frag(VerboseRole.QUOTE, "引"),
                    frag(VerboseRole.PAGE, "页"),
                ),
                "full",
                nowMs = 4L,
            ),
        )
        assertEquals(4, result.fragments.size)
    }

    @Test
    fun `重排按角色规范序归位`() {
        // 红点：换档重排后角色顺序错乱，本用例红。
        val result = ready(
            VerbosityComposer.compose(
                listOf(
                    frag(VerboseRole.NOTE, "注"),
                    frag(VerboseRole.BODY, "文"),
                    frag(VerboseRole.TITLE, "题"),
                ),
                "standard",
                nowMs = 5L,
            ),
        )
        assertEquals(
            listOf(VerboseRole.TITLE, VerboseRole.BODY, VerboseRole.NOTE),
            result.fragments.map { it.role },
        )
    }

    @Test
    fun `超上限截尾并记移出片段数`() {
        // 红点：超上限未截尾，或 droppedCount 漏记，本用例红。
        val many = (1..10).map { frag(VerboseRole.BODY, "段$it") }
        val result = ready(VerbosityComposer.compose(many, "brief", nowMs = 6L))
        assertEquals(8, result.fragments.size)
        assertEquals(2, result.trace.droppedCount)
    }

    @Test
    fun `全部角色被过滤返回空输入态`() {
        // 红点：过滤后为空仍落 Ready，或抛异常，本用例红。
        val result = VerbosityComposer.compose(
            listOf(frag(VerboseRole.PAGE, "页"), frag(VerboseRole.QUOTE, "引")),
            "brief",
            nowMs = 7L,
        )
        assertTrue(result is VerbosityComposer.ComposeResult.EmptyInput)
    }

    @Test
    fun `留痕记录落定档位与画像短名`() {
        // 红点：画像档位与成文档位不一致，本用例红。
        val result = ready(
            VerbosityComposer.compose(listOf(frag(VerboseRole.BODY, "文")), "FULL", nowMs = 8L),
        )
        assertEquals(VerbosityLevel.FULL, result.profile.level)
        assertEquals("全读", result.profile.tag)
    }

    @Test
    fun `显式合法档位不走兜底`() {
        // 红点：合法档位也误标兜底，本用例红。
        val result = ready(
            VerbosityComposer.compose(listOf(frag(VerboseRole.BODY, "文")), "standard", nowMs = 9L),
        )
        assertFalse(result.trace.fallbackUsed)
    }

    @Test
    fun `同输入两次编排逐字一致`() {
        // 红点：非纯函数，两次成文不一致，本用例红。
        val first = ready(VerbosityComposer.compose(listOf(frag(VerboseRole.BODY, "文")), "standard", nowMs = 10L))
        val second = ready(VerbosityComposer.compose(listOf(frag(VerboseRole.BODY, "文")), "standard", nowMs = 10L))
        assertEquals(first.fragments.map { it.text }, second.fragments.map { it.text })
        assertEquals(first.trace.droppedCount, second.trace.droppedCount)
    }

    @Test
    fun `常读档保留夹批`() {
        // 红点：常读误删夹批，本用例红。
        val result = ready(
            VerbosityComposer.compose(
                listOf(frag(VerboseRole.BODY, "文"), frag(VerboseRole.NOTE, "注")),
                "standard",
                nowMs = 11L,
            ),
        )
        assertEquals(2, result.fragments.size)
        assertTrue(result.fragments.any { it.role == VerboseRole.NOTE })
    }

    @Test
    fun `显式切换结论记录上一档位`() {
        // 红点：换档后 previous 记错或丢失，回退定位落空，本用例红。
        val verdict = VerbositySwitcher.switch(
            current = VerbosityLevel.BRIEF,
            askedRaw = "full",
            fragments = listOf(frag(VerboseRole.BODY, "文")),
        )
        val switched = verdict as VerbositySwitcher.SwitchVerdict.Switched
        assertEquals(VerbosityLevel.FULL, switched.level)
        assertEquals(VerbosityLevel.BRIEF, switched.previous)
    }

    @Test
    fun `兜底切换结论保留原始请求字面值`() {
        // 红点：兜底结论丢 asked 原文，对账无法回查用户选了什么，本用例红。
        val verdict = VerbositySwitcher.switch(
            current = VerbosityLevel.STANDARD,
            askedRaw = null,
            fragments = listOf(frag(VerboseRole.BODY, "文")),
        )
        val fallback = verdict as VerbositySwitcher.SwitchVerdict.Fallback
        assertEquals(null, fallback.asked)
        assertEquals(VerbosityLevel.STANDARD, fallback.resolved)
    }

    @Test
    fun `切换移出片段进 dropped 清单`() {
        // 红点：被过滤片段既不在 kept 也不在 dropped，对账丢件，本用例红。
        val verdict = VerbositySwitcher.switch(
            current = VerbosityLevel.STANDARD,
            askedRaw = "brief",
            fragments = listOf(
                frag(VerboseRole.BODY, "文"),
                frag(VerboseRole.NOTE, "注"),
            ),
        )
        val switched = verdict as VerbositySwitcher.SwitchVerdict.Switched
        assertEquals(1, switched.kept.size)
        assertEquals(1, switched.dropped.size)
        assertEquals(VerboseRole.NOTE, switched.dropped.single().role)
    }
}
