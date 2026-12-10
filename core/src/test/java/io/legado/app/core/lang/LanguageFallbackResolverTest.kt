package io.legado.app.core.lang

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LanguageFallbackResolver] 单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/lang/LanguageFallbackResolver.kt`
 * 与 `LanguageFallbackState.kt`）：三级回退链、大小写规范化、非法 / 空 / 空白 / 超长拒绝、
 * 脚本与地区组合解析、未知回退默认、同输入幂等各有主路径与边界断言；每个 sealed 分支 ≥1 测、
 * 每个公开常量 ≥1 测。断言同时绑状态名与成品字段，禁 `assertTrue(true)`、禁只断 `!= null`。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class LanguageFallbackResolverTest {

    private val resolver: LanguageFallbackResolver get() = LanguageFallbackResolver

    /** 取结论 sealed 分支名：状态断言走 assertEquals，不写 `assertTrue(...) is ...`。 */
    private fun stateName(result: LanguageFallbackState): String = when (result) {
        is LanguageFallbackState.Determined -> "Determined"
        is LanguageFallbackState.FallbackToParent -> "FallbackToParent"
        is LanguageFallbackState.FallbackToDefault -> "FallbackToDefault"
        is LanguageFallbackState.Unparseable -> "Unparseable"
    }

    private fun asDetermined(r: LanguageFallbackState) =
        r as LanguageFallbackState.Determined

    private fun asParent(r: LanguageFallbackState) =
        r as LanguageFallbackState.FallbackToParent

    private fun asDefault(r: LanguageFallbackState) =
        r as LanguageFallbackState.FallbackToDefault

    private fun asUnparseable(r: LanguageFallbackState) =
        r as LanguageFallbackState.Unparseable

    @Test
    fun `精确标签命中支持集落 Determined`() {
        // 红点：精确匹配分支被删掉或改成先探祖先，本用例落到父语言态，状态名断言红。
        val result = resolver.resolve("zh-Hant-TW", supported = setOf("zh-Hant-TW"))
        assertEquals("Determined", stateName(result))
        val determined = asDetermined(result)
        assertEquals("zh-Hant-TW", determined.canonical)
        assertEquals("zh", determined.tag.primary)
    }

    @Test
    fun `不给支持集时结构合法即 Determined`() {
        // 红点：supported == null 分支误走默认回退，状态名断言红。
        val result = resolver.resolve("fr")
        assertEquals("Determined", stateName(result))
        assertEquals("fr", asDetermined(result).tag.primary)
    }

    @Test
    fun `三级回退 去地区再去脚本 命中主语言`() {
        // 红点：回退链少一级或顺序颠倒（先去脚本后去地区），parentCanonical 与链序断言红。
        val result = resolver.resolve("zh-Hant-TW", supported = setOf("zh"))
        assertEquals("FallbackToParent", stateName(result))
        val parent = asParent(result)
        assertEquals("zh", parent.parentCanonical)
        assertEquals(listOf("zh-Hant-TW", "zh-Hant", "zh"), parent.fallbackChain)
        assertEquals("zh", parent.parentTag.primary)
    }

    @Test
    fun `二级回退 仅去地区 命中脚本语言`() {
        // 红点：地区段未被优先丢弃，祖先表里找不到 zh-Hant，本用例掉到默认态，状态名断言红。
        val result = resolver.resolve("zh-Hant-TW", supported = setOf("zh-Hant"))
        assertEquals("FallbackToParent", stateName(result))
        val parent = asParent(result)
        assertEquals("zh-Hant", parent.parentCanonical)
        assertEquals(listOf("zh-Hant-TW", "zh-Hant"), parent.fallbackChain)
    }

    @Test
    fun `规范化 脚本首字母大写 地区大写`() {
        // 红点：脚本 / 地区大小写口径写反（脚本全大或地区小写），字段断言红。
        val result = resolver.resolve("zh-hant-tw")
        val determined = asDetermined(result)
        assertEquals("zh-Hant-TW", determined.canonical)
        assertEquals("Hant", determined.tag.script)
        assertEquals("TW", determined.tag.region)
    }

    @Test
    fun `支持集候选小写也能被规范化命中`() {
        // 红点：候选键未走同口径规范化，精确匹配漏判，本用例落父语言或默认态。
        val result = resolver.resolve("zh-Hant-TW", supported = setOf("zh-hant-tw"))
        assertEquals("Determined", stateName(result))
        assertEquals("zh-Hant-TW", asDetermined(result).canonical)
    }

    @Test
    fun `非法字符拒绝 空格与 @ 均判非法`() {
        // 红点：非法字符放行进入解析，状态名断言红。
        val space = resolver.resolve("zh Hant")
        assertEquals("Unparseable", stateName(space))
        assertTrue(asUnparseable(space).reason.contains("非法字符"))

        val atSign = resolver.resolve("zh@tw")
        assertEquals("Unparseable", stateName(atSign))
        assertTrue(asUnparseable(atSign).reason.contains("非法字符"))
    }

    @Test
    fun `空标签拒绝`() {
        // 红点：空串被当成默认语言兜底，状态名断言红。
        val result = resolver.resolve("")
        assertEquals("Unparseable", stateName(result))
        assertEquals("", asUnparseable(result).raw)
        assertTrue(asUnparseable(result).reason.contains("空"))
    }

    @Test
    fun `全空白标签拒绝`() {
        // 红点：全空白被 trim 成空后误判合法，状态名断言红。
        val result = resolver.resolve("   ")
        assertEquals("Unparseable", stateName(result))
        assertTrue(asUnparseable(result).reason.contains("空白"))
    }

    @Test
    fun `超长标签拒绝 不截断`() {
        // 红点：超长被截断后继续解析，状态名断言红。
        val overlong = "a".repeat(LanguageFallbackResolver.MAX_TAG_LENGTH + 1)
        val result = resolver.resolve(overlong)
        assertEquals("Unparseable", stateName(result))
        assertTrue(asUnparseable(result).reason.contains("超过上限"))
    }

    @Test
    fun `主语言过短拒绝`() {
        // 红点：单字母主语言被放行，状态名断言红。
        val result = resolver.resolve("x")
        assertEquals("Unparseable", stateName(result))
        assertTrue(asUnparseable(result).reason.contains("主语言段"))
    }

    @Test
    fun `主语言含数字拒绝`() {
        // 红点：数字主语言进入脚本 / 地区分类，状态名断言红。
        val result = resolver.resolve("123-xx")
        assertEquals("Unparseable", stateName(result))
        assertTrue(asUnparseable(result).reason.contains("主语言段"))
    }

    @Test
    fun `Hant 脚本优先于地区解析 字段归属正确`() {
        // 红点：脚本与地区归类互换，script / region 字段断言红。
        val tag = resolver.parseOrNull("zh-Hant-TW")!!
        assertEquals("zh", tag.primary)
        assertEquals("Hant", tag.script)
        assertEquals("TW", tag.region)
        assertTrue(tag.variants.isEmpty())
    }

    @Test
    fun `未知主语言回退默认并标 unknown`() {
        // 红点：默认回退分支漏标 unknown，或默认标签被写死成别的值，字段断言红。
        val result = resolver.resolve("zh", supported = setOf("en"))
        assertEquals("FallbackToDefault", stateName(result))
        val default = asDefault(result)
        assertEquals("en", default.defaultTag)
        assertTrue(default.unknown)
        assertEquals(listOf("zh"), default.attemptedChain)
        assertEquals("zh", default.requestedCanonical)
    }

    @Test
    fun `同输入两次解析幂等 结论与事件一致`() {
        // 红点：解析引入了顺序 / 随机 / 全局状态，两次事件表或结论字段出现差异。
        val first = resolver.resolve("zh-Hant-TW", supported = setOf("zh"))
        val second = resolver.resolve("zh-Hant-TW", supported = setOf("zh"))
        assertEquals(stateName(first), stateName(second))
        assertEquals(asParent(first).parentCanonical, asParent(second).parentCanonical)
        assertEquals(asParent(first).events, asParent(second).events)
    }

    @Test
    fun `单标签仅主语言 脚本地区为空`() {
        // 红点：单标签被补出脚本 / 地区空段，字段断言红。
        val tag = resolver.parseOrNull("fr")!!
        assertEquals("fr", tag.primary)
        assertNull(tag.script)
        assertNull(tag.region)
        assertTrue(tag.variants.isEmpty())
    }

    @Test
    fun `带脚本无地区 解析脚本段`() {
        // 红点：脚本段被误归地区或变体，字段断言红。
        val tag = resolver.parseOrNull("zh-Hans")!!
        assertEquals("Hans", tag.script)
        assertNull(tag.region)
        assertEquals("zh-Hans", tag.canonical())
    }

    @Test
    fun `带地区无脚本 解析地区段`() {
        // 红点：地区段被误归脚本，字段断言红。
        val tag = resolver.parseOrNull("en-US")!!
        assertNull(tag.script)
        assertEquals("US", tag.region)
        assertEquals("en-US", tag.canonical())
    }

    @Test
    fun `全小写输入地区规范化为大写`() {
        // 红点：地区段保留小写，canonical 断言红。
        val result = resolver.resolve("en-us")
        assertEquals("en-US", asDetermined(result).canonical)
        assertEquals("US", asDetermined(result).tag.region)
    }

    @Test
    fun `下划线归一为连字符`() {
        // 红点：下划线被当非法字符，或保留在 canonical 里，解析 / 规范化断言红。
        val tag = resolver.parseOrNull("zh_Hant")!!
        assertEquals("zh-Hant", tag.canonical())
    }

    @Test
    fun `重复解析事件轨迹逐条可回查`() {
        // 红点：事件轨迹为空或漏 TagAccepted / DroppedSubtag，事件名清单断言红。
        val result = resolver.resolve("zh-Hant-TW", supported = setOf("zh"))
        val eventNames = asParent(result).events.map { it::class.simpleName }
        assertTrue(eventNames.contains("TagAccepted"))
        assertTrue(eventNames.contains("DroppedSubtag"))
        assertTrue(eventNames.contains("MatchedParent"))
    }

    @Test
    fun `公开常量取值与阈值关系`() {
        // 红点：默认标签被改值，或阈值上限倒挂，常量断言红。
        assertEquals("en", LanguageFallbackResolver.DEFAULT_FALLBACK_TAG)
        assertTrue(LanguageFallbackResolver.MAX_TAG_LENGTH > LanguageFallbackResolver.MAX_PRIMARY_LENGTH)
        assertTrue(LanguageFallbackResolver.MAX_SUBTAG_LENGTH > 0)
        assertTrue(LanguageFallbackResolver.MAX_SUBTAG_COUNT > 0)
        assertTrue(LanguageFallbackResolver.MAX_PRIMARY_LENGTH >= 2)
    }

    @Test
    fun `回退链顺序 完整标签到主语言`() {
        // 红点：链序缺级 / 重复 / 主语言不在链尾，链清单断言红。
        val tag = resolver.parseOrNull("zh-Hant-TW")!!
        assertEquals(
            listOf("zh-Hant-TW", "zh-Hant", "zh"),
            resolver.canonicalChain(tag),
        )
    }

    @Test
    fun `自定义默认标签 全未命中时携带`() {
        // 红点：defaultTag 入参被忽略、恒取常量默认，字段断言红。
        val result = resolver.resolve("xx", supported = emptySet(), defaultTag = "zh")
        assertEquals("FallbackToDefault", stateName(result))
        assertEquals("zh", asDefault(result).defaultTag)
        assertTrue(asDefault(result).unknown)
    }

    @Test
    fun `变体子标签小写保留在完整标签内`() {
        // 红点：变体段被丢弃或大小写写错，canonical / 变体清单断言红。
        val tag = resolver.parseOrNull("en-Latn-GB-rozaj")!!
        assertEquals("Latn", tag.script)
        assertEquals("GB", tag.region)
        assertEquals(listOf("rozaj"), tag.variants)
        assertEquals("en-Latn-GB-rozaj", tag.canonical())
    }

    @Test
    fun `拒绝事件末位留痕 不静默吞异常`() {
        // 红点：非法分支未补 Rejected 事件，事件名清单断言红。
        val result = resolver.resolve("zh Hant")
        assertTrue(asUnparseable(result).events.map { it::class.simpleName }.contains("Rejected"))
        assertTrue(asUnparseable(result).events.last() is FallbackEvent.Rejected)
    }
}
