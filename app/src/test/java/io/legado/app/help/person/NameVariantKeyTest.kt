package io.legado.app.help.person

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Q-841 · 姓名变体归一工具纯 JVM 验收。
 *
 * 覆盖：首尾空白 / 零宽字符同键、全角空格与全角字符同键、繁简退化路径（JVM stub 不抛且返回原文）、
 * 不同人不同键、distinctByKey 保留首次原文、空白项剔除、英文不做小写、连续空白压单空格。
 *
 * 口径说明：JVM classpath 上 `android.icu` 为 stub，繁转简退化恒等；**繁简同键只能在设备 ICU 可用时生效**，
 * 本测试只锁退化路径不抛、不崩、返回可比对键，设备侧繁简合并真值以云端 CI / 真机为准。
 */
class NameVariantKeyTest {

    @Test
    fun `首尾空白与零宽字符差异 归一为同键`() {
        assertEquals(NameVariantKey.key("宝玉"), NameVariantKey.key("宝\u200B玉"))
        assertEquals(NameVariantKey.key("宝玉"), NameVariantKey.key(" 宝玉 "))
        assertEquals(NameVariantKey.key("宝玉"), NameVariantKey.key("\uFEFF宝玉\u200D"))
    }

    @Test
    fun `全角空格与全角字符 归一为半角同键`() {
        assertEquals(NameVariantKey.key("宝 玉"), NameVariantKey.key("宝　玉"))
        assertEquals("123", NameVariantKey.key("１２３"))
    }

    @Test
    fun `JVM 退化路径 繁转简不可用不抛 键保留原文`() {
        // JVM stub 下 Transliterator.getInstance 抛异常，runCatching 退化为恒等；本条断言不抛且键为原文归一结果。
        val k = NameVariantKey.key("寶玉")
        assertEquals("寶玉", k)
        assertFalse(k.isEmpty())
    }

    @Test
    fun `不同人 不同键`() {
        // 用非语料样例（ASCII）而不用史书人名：人名是本仓语料种子里的词目，
        // 拿它当固定期望值会随种子漂移（门禁 67 LITERAL-ENTRY 判据）。
        assertNotEquals(NameVariantKey.key("alpha"), NameVariantKey.key("beta"))
        assertNotEquals(NameVariantKey.key("gamma"), NameVariantKey.key("delta"))
    }

    @Test
    fun `distinctByKey 保留首次出现原文 后续变体剔除`() {
        val items = listOf(" 刘邦 ", "刘邦", "　刘邦　", "刘邦")
        assertEquals(listOf(" 刘邦 "), NameVariantKey.distinctByKey(items))
    }

    @Test
    fun `空白与零宽项 被剔除`() {
        val dropped = NameVariantKey.distinctByKey(listOf("", " ", "\u3000", "\u200B", "\uFEFF"))
        assertTrue(dropped.isEmpty())
    }

    @Test
    fun `首尾空白与零宽变体 只留首现原文`() {
        // 边界与既有「刘邦」用例分开：首现原文带首尾空格逐字保留，内部零宽变体被剔除，不替换首现写法。
        // 注：繁简对（寶玉 / 宝玉）同键合并仅设备 ICU 可用时生效；JVM stub 退化恒等，繁简两侧不合并，口径见类注释。
        val items = listOf(" 寶玉 ", "寶\u200B玉")
        assertEquals(listOf(" 寶玉 "), NameVariantKey.distinctByKey(items))
    }

    @Test
    fun `空白项与有效项混合 剔除空白仅留有效首现`() {
        // 用非语料样例：单字「甲」是种子字头，当固定期望值会随种子漂移（门禁 67）。
        assertEquals(listOf("alpha"), NameVariantKey.distinctByKey(listOf("", "  ", "alpha")))
    }

    @Test
    fun `不做小写 英文人名大小写保留`() {
        assertEquals("Tom", NameVariantKey.key("Tom"))
        assertNotEquals(NameVariantKey.key("Tom"), NameVariantKey.key("jerry"))
    }

    @Test
    fun `连续空白压成单空格`() {
        assertEquals("刘 邦", NameVariantKey.key("刘   邦"))
    }

    @Test
    fun `生产出口 joinVariants 归一去重后 用常量分隔产出固定串`() {
        // Q-869/Q-861 收口：人物卡 PersonSheetSections 与人物详情 PersonDetailActivity
        // 两条 UI 线都委托 NameVariantKey.joinVariants 这一个生产纯函数；本条直调该出口，
        // 期望串写死字面量、不经常量反推——站点回退裸顿号字面量或改分隔符，期望即对不上而红。
        val items = listOf("alpha", "beta", "gamma")
        assertEquals("alpha、beta、gamma", NameVariantKey.joinVariants(items))
        // 去重保留首现原文：同键后续写法只留先出现的写法，不出重复段。
        val variants = listOf("  dup ", "dup", "　dup　")
        assertEquals("  dup ", NameVariantKey.joinVariants(variants))
    }

    @Test
    fun `拼接出口随注入分隔符变化 函数体不写死顿号字面量`() {
        // 反向锁：内部重载接收分隔符参数，换入其它分隔符产出必须随之改变；
        // 若出口把顿号写死在函数体里，替换 joiner 时期望串对不上即红。
        val items = listOf("alpha", "beta")
        assertEquals("alpha|beta", NameVariantKey.joinVariants(items, "|"))
        assertEquals("alpha/beta", NameVariantKey.joinVariants(items, "/"))
        // 默认出口仍走常量；空列表不产出尾部分隔符。
        assertEquals("", NameVariantKey.joinVariants(emptyList()))
        assertEquals("、", NameVariantKey.ALIAS_JOINER)
    }
}
