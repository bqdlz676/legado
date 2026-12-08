package io.legado.app.core.annotate.ranges

import io.legado.app.core.annotate.ranges.palette.HighlightKind
import io.legado.app.core.annotate.ranges.palette.KindTokenSpec
import io.legado.app.core.annotate.ranges.palette.PalettePicker
import io.legado.app.core.annotate.ranges.palette.PaletteScheme
import io.legado.app.core.annotate.ranges.palette.ShadePair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PalettePicker] 色阶选择单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：按类型选语义 token 名（非颜色值）、未知 / 空串兜底、
 * 同名 token 去重、深浅套配成对、批量确定性排序、自定义方案覆写。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class PalettePickTest {

    @Test
    fun `已知类型命中对应语义 token 且非兜底`() {
        // 红点：类型映射串线，或已知类型被误标兜底。
        val entry = PalettePicker.pick(HighlightKind.MARK)
        assertEquals("annotate.mark", entry.tokenName)
        assertEquals(false, entry.matchedFallback)
    }

    @Test
    fun `未知类型落兜底且标记命中兜底`() {
        // 红点：未知类型抛异常 / 返回 null，或兜底标记漏置 true。
        val entry = PalettePicker.pick("xyz-kind")
        assertEquals("annotate.fallback", entry.tokenName)
        assertEquals(true, entry.matchedFallback)
    }

    @Test
    fun `空串类型落兜底`() {
        // 红点：空串走进映射表命中空键，或被当作已知类型。
        val entry = PalettePicker.pick("")
        assertEquals(true, entry.matchedFallback)
    }

    @Test
    fun `深浅套配成对且均非空`() {
        // 红点：深浅名缺一边 / 拼空串，主题解析时取不到色。
        val entry = PalettePicker.pick(HighlightKind.PENCIL)
        assertTrue(entry.shades.light.isNotEmpty())
        assertTrue(entry.shades.dark.isNotEmpty())
    }

    @Test
    fun `批量选择同名 token 去重`() {
        // 红点：重复类型各出一条，上层色板出现重名 token。
        val entries = PalettePicker.pickAll(listOf(HighlightKind.MARK, HighlightKind.MARK))
        assertEquals(1, entries.size)
        assertEquals("annotate.mark", entries.first().tokenName)
    }

    @Test
    fun `批量已知类型条目数等于类型键数`() {
        // 红点：去重口径误删不同 token，或映射表缺类型。
        val entries = PalettePicker.pickAll(HighlightKind.KNOWN)
        assertEquals(HighlightKind.KNOWN.size, entries.size)
    }

    @Test
    fun `批量输出按 tokenName 升序`() {
        // 红点：输出保留入参乱序，同输入两次顺序不稳。
        val entries = PalettePicker.pickAll(listOf(HighlightKind.TODO, HighlightKind.MARK))
        assertEquals("annotate.mark", entries.first().tokenName)
        assertEquals("annotate.todo", entries.last().tokenName)
    }

    @Test
    fun `兜底条目保留原未知类型键`() {
        // 红点：兜底条目 kind 被改写成 fallback 常量，上层回显丢失原始未知键。
        val entry = PalettePicker.pick("unknown-keep")
        assertEquals("unknown-keep", entry.kind)
    }

    @Test
    fun `同输入两次批量结果逐字一致`() {
        // 红点：去重 / 排序含不确定遍历，两次输出不等。
        val kinds = listOf(HighlightKind.NOTE, HighlightKind.QUESTION, HighlightKind.NOTE)
        assertEquals(PalettePicker.pickAll(kinds), PalettePicker.pickAll(kinds))
    }

    @Test
    fun `全部已知类型均不走兜底`() {
        // 红点：某已知类型映射缺失却静默落兜底，matchedFallback 漏报。
        val entries = PalettePicker.pickAll(HighlightKind.KNOWN)
        assertTrue(entries.none { it.matchedFallback })
    }

    @Test
    fun `自定义方案覆写条目被命中`() {
        // 红点：方案覆写未生效，pick 仍回落内置缺省映射。
        val custom = PaletteScheme(
            entries = mapOf(
                "crimson" to KindTokenSpec(
                    "crimson", "annotate.crimson",
                    ShadePair("annotate.crimson.light", "annotate.crimson.dark"),
                ),
            ),
            fallback = KindTokenSpec(
                HighlightKind.FALLBACK, "annotate.fallback",
                ShadePair("annotate.fallback.light", "annotate.fallback.dark"),
            ),
        )
        val entry = PalettePicker.pick("crimson", custom)
        assertEquals("annotate.crimson", entry.tokenName)
        assertEquals(false, entry.matchedFallback)
    }

    @Test
    fun `自定义方案未知类型走该方案自带兜底`() {
        // 红点：自定义方案的兜底被内置兜底覆盖，深浅套配串台。
        val customFallback = KindTokenSpec(
            HighlightKind.FALLBACK, "annotate.custom-fallback",
            ShadePair("annotate.custom-fallback.light", "annotate.custom-fallback.dark"),
        )
        val custom = PaletteScheme(entries = emptyMap(), fallback = customFallback)
        val entry = PalettePicker.pick("nope", custom)
        assertEquals("annotate.custom-fallback", entry.tokenName)
    }
}
