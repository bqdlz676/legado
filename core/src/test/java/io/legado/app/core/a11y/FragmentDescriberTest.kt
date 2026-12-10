package io.legado.app.core.a11y

import io.legado.app.core.a11y.describe.FragmentDescriber.DescribeFragment
import io.legado.app.core.a11y.describe.FragmentDescriber.DescribeResult
import io.legado.app.core.a11y.describe.FragmentDescriber.FragmentKind
import io.legado.app.core.a11y.describe.FragmentDescriber
import io.legado.app.core.a11y.describe.FragmentDescriber.DescribeFragment
import io.legado.app.core.a11y.describe.FragmentDescriber.DescribeResult
import io.legado.app.core.a11y.describe.FragmentDescriber.FragmentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FragmentDescriber] 片段语义描述合成单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：空白片段跳过、夹批落位主体之后、省略号断行连读不插停顿、角色前缀补齐。
 * 每条用例标注「改坏哪条规则会让它红」。本文件不改动生产件，不跑编译、不接朗读层。
 */
class FragmentDescriberTest {

    private fun ready(result: DescribeResult): DescribeResult.Ready = result as DescribeResult.Ready

    @Test
    fun `空片段序列返回空输入态`() {
        // 红点：空表落 Ready 冒充就绪，或抛异常，本用例红。
        val result = FragmentDescriber.describe(emptyList())
        assertTrue(result is DescribeResult.EmptyInput)
    }

    @Test
    fun `全空白片段跳过落空输入`() {
        // 红点：空白片段仍产出空朗读段，本用例红。
        val result = FragmentDescriber.describe(
            listOf(DescribeFragment(FragmentKind.PARAGRAPH, "   ")),
        )
        assertTrue(result is DescribeResult.EmptyInput)
    }

    @Test
    fun `单段正文原样合成不补前缀`() {
        // 红点：正文被加角色前缀，或文本被改写，本用例红。
        val result = ready(
            FragmentDescriber.describe(
                listOf(DescribeFragment(FragmentKind.PARAGRAPH, "花开见佛。")),
            ),
        )
        assertEquals("花开见佛。", result.spoken)
        assertEquals(1, result.segments.size)
        assertEquals("正文", result.segments.single().label)
    }

    @Test
    fun `夹批在句末落位正文之后插注前缀`() {
        // 红点：夹批插到正文中间，或丢失「注：」前缀，本用例红。
        val result = ready(
            FragmentDescriber.describe(
                listOf(
                    DescribeFragment(
                        FragmentKind.PARAGRAPH,
                        "花开见佛。",
                        notes = listOf("眉批：景语衬情"),
                    ),
                ),
            ),
        )
        assertEquals(2, result.segments.size)
        assertEquals("花开见佛。", result.segments[0].spoken)
        assertTrue(result.segments[1].spoken.startsWith("注："))
        assertTrue(result.spoken.contains("花开见佛。；注："))
    }

    @Test
    fun `省略号断行两段连读不插停顿`() {
        // 红点：跨行省略号句被分号断开，或连读判定未看收尾省略号，本用例红。
        val result = ready(
            FragmentDescriber.describe(
                listOf(
                    DescribeFragment(FragmentKind.PARAGRAPH, "话说宝玉……"),
                    DescribeFragment(FragmentKind.LINE, "步入怡红院。"),
                ),
            ),
        )
        assertEquals("话说宝玉……步入怡红院。", result.spoken)
    }

    @Test
    fun `标题与注音补角色前缀`() {
        // 红点：标题 / 注音前缀缺失或串类，本用例红。
        val result = ready(
            FragmentDescriber.describe(
                listOf(
                    DescribeFragment(FragmentKind.HEADING, "林黛玉进贾府"),
                    DescribeFragment(FragmentKind.PHONETIC, "dài yù"),
                ),
            ),
        )
        assertTrue(result.segments[0].spoken.startsWith("标题："))
        assertTrue(result.segments[1].spoken.startsWith("注音："))
        assertTrue(result.spoken.contains("；"))
    }
}
