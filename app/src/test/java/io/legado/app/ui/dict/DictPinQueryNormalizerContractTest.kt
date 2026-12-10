package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictQueryNormalizer] 决策表回归 pin 件（WB214）：只钉既有行为，不引入新语义（W22）。
 *
 * 被 pin 生产件：app/src/main/java/io/legado/app/ui/dict/DictQueryNormalizer.kt
 * 既有等价测试：DictQueryNormalizerTest.kt（主路径 / 空白折叠 / 全半角 / 大小写 / 零宽 /
 * 控制符 / 超长 / 空词 / 键序 / 幂等已覆盖）；本件只补既有测试未钉的分支与边界钉点，
 * 断言逐条回源源码行号。纯 JVM，不引平台 / 视图类型；只用公开签名，不反射私有成员。
 */
class DictPinQueryNormalizerContractTest {

    @Test
    fun `zero width joiner codepoints 200c and 200d are stripped`() {
        // 被 pin：DictQueryNormalizer.kt:47（去零宽过滤）、:103（ZERO_WIDTH 含 200C / 200D）
        val state = DictQueryNormalizer.normalize("中\u200C文\u200D字")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("中文字", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `control gate runs before zero width strip and rejects without peeling`() {
        // 被 pin：DictQueryNormalizer.kt:32-33（控制字符闸先于折叠 / 去零宽）、:44-47（不剥除后放行）
        val state = DictQueryNormalizer.normalize("a\u200B\u001Fz")

        assertTrue(state is DictQueryState.Rejected)
        val rejected = state as DictQueryState.Rejected
        assertEquals(DictQueryRejectReason.CONTROL_CHAR, rejected.reason)
        assertEquals(0x001F, rejected.offendingCodepoint)
        assertEquals("a\u200B\u001Fz", rejected.raw)
    }

    @Test
    fun `first reported control codepoint follows source order`() {
        // 被 pin：DictQueryNormalizer.kt:83-88（首现即返回，左到右扫描）
        val state = DictQueryNormalizer.normalize("\u0003\u0001")

        assertTrue(state is DictQueryState.Rejected)
        assertEquals(0x0003, (state as DictQueryState.Rejected).offendingCodepoint)
    }

    @Test
    fun `non foldable punctuation is kept verbatim`() {
        // 被 pin：DictQueryNormalizer.kt:95-99（halfWidth 其余字符 else 返回 null 原样保留）
        val state = DictQueryNormalizer.normalize("Ａ、Ｂ")

        assertTrue(state is DictQueryState.Normalized)
        assertEquals("a、b", (state as DictQueryState.Normalized).normalized)
    }

    @Test
    fun `whole string key precedes token keys in fixed left to right order`() {
        // 被 pin：DictQueryNormalizer.kt:75-78（整串首键，其后实义词根按序补入，linkedSetOf 确定序）
        val state = DictQueryNormalizer.normalize("山 水 木")

        assertTrue(state is DictQueryState.Normalized)
        val normalized = state as DictQueryState.Normalized
        assertEquals(listOf("山 水 木", "山", "水", "木"), normalized.keys)
        assertEquals(4, normalized.keyCount)
    }

    @Test
    fun `normalized state keeps raw input untouched`() {
        // 被 pin：DictQueryNormalizer.kt:64（raw 原样留痕，不改入参字符串）
        val original = "  AbC  "
        val state = DictQueryNormalizer.normalize(original)

        assertTrue(state is DictQueryState.Normalized)
        assertEquals(original, (state as DictQueryState.Normalized).raw)
    }

    @Test
    fun `cleared blank input stays cleared on second pass`() {
        // 被 pin：DictQueryNormalizer.kt:50-51（归一后空词面落 Cleared；再归一结论不变）
        val first = DictQueryNormalizer.normalize("   \t\n")
        assertTrue(first is DictQueryState.Cleared)

        val second = DictQueryNormalizer.normalize((first as DictQueryState.Cleared).raw)
        assertTrue(second is DictQueryState.Cleared)
        assertEquals("", (second as DictQueryState.Cleared).normalized)
    }
}
