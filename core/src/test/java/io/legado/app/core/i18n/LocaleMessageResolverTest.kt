package io.legado.app.core.i18n

import io.legado.app.core.i18n.LocaleMessageResolver.FallbackLevel
import io.legado.app.core.i18n.LocaleMessageResolver.ResolveResult
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [LocaleMessageResolver] 语言回退与占位符替换单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：四级回退链逐级命中、回退级与命中语言留痕、占位符替换 /
 * 同名多处替换 / 缺参保留 / 未用参记录、printf 风格不格式化、空键表 / 语言非法 /
 * 缺键带回退链 / 空文案、标签归一、同输入确定性。每条用例标注「改坏哪条生产规则会
 * 让它红」；断言同时断状态枚举与成品文案，不只断 `!= null`。
 */
class LocaleMessageResolverTest {

    /** 夹具键表：greeting 覆盖简 / 主语言 / 繁 / 英 / 日五条候选，供回退链逐级探测。 */
    private val table: Map<String, Map<String, String>> = mapOf(
        "greeting" to mapOf(
            "zh-Hans" to "你好，{name}！",
            "zh" to "你好，{name}（简）",
            "zh-Hant" to "你好，{name}（繁）",
            "en" to "Hello, {name}!",
            "ja" to "こんにちは、{name}！",
        ),
        "repeated" to mapOf("en" to "{name} 再次 {name}"),
        "mix" to mapOf("en" to "{a} 与 {b}"),
        "printf" to mapOf("en" to "进度 {done} / %s"),
        "empty" to mapOf("en" to ""),
        "plain" to mapOf("en" to "无占位文案"),
    )

    /** 夹具：把结果断言为成品态，便于直接取字段；非成品态由对应边界用例另断。 */
    private fun asResolved(result: ResolveResult): ResolveResult.Resolved =
        result as ResolveResult.Resolved

    /** 1. 精确命中：请求标签归一后与候选语言逐字相等，落 EXACT 级。 */
    @Test
    fun exactMatchHit() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "greeting",
                localeTag = "zh-Hans",
                table = table,
                params = mapOf("name" to "阿砚"),
            )
        )
        assertEquals(FallbackLevel.EXACT, result.fallbackLevel)
        assertEquals("zh-Hans", result.matchedLanguage)
        assertEquals("你好，阿砚！", result.message)
    }

    /** 2. 主语言回退：精确未中，主语言段 zh 命中候选 zh，落 PRIMARY_LANGUAGE 级。 */
    @Test
    fun primaryLanguageFallback() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "greeting",
                localeTag = "zh-CN",
                table = table,
                params = mapOf("name" to "阿砚"),
            )
        )
        assertEquals(FallbackLevel.PRIMARY_LANGUAGE, result.fallbackLevel)
        assertEquals("zh", result.matchedLanguage)
        assertEquals("你好，阿砚（简）", result.message)
    }

    /** 3. 缺省 en 回退：主语言 fr 未中，回退第三级 en，落 DEFAULT_LANGUAGE 级。 */
    @Test
    fun defaultEnglishFallback() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "greeting",
                localeTag = "fr",
                table = table,
                params = mapOf("name" to "阿砚"),
            )
        )
        assertEquals(FallbackLevel.DEFAULT_LANGUAGE, result.fallbackLevel)
        assertEquals("en", result.matchedLanguage)
        assertEquals("Hello, 阿砚!", result.message)
    }

    /** 4. 首条候选兜底：缺省语言也不在候选内，取候选表首条，落 FIRST_CANDIDATE 级。 */
    @Test
    fun firstCandidateFallback() {
        const val jaOnly = "ja"
        val jaTable = mapOf("greeting" to mapOf(jaOnly to "こんにちは、{name}！"))
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "greeting",
                localeTag = "fr",
                table = jaTable,
                params = mapOf("name" to "阿砚"),
            )
        )
        assertEquals(FallbackLevel.FIRST_CANDIDATE, result.fallbackLevel)
        assertEquals(jaOnly, result.matchedLanguage)
        assertEquals("こんにちは、阿砚！", result.message)
    }

    /** 5. 回退级与命中语言显式标注：成品结果必须带回枚举级与实际命中候选语言。 */
    @Test
    fun fallbackLevelAndLanguageAnnotated() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "plain",
                localeTag = "fr",
                table = table,
            )
        )
        assertEquals(FallbackLevel.DEFAULT_LANGUAGE, result.fallbackLevel)
        assertEquals("en", result.matchedLanguage)
        assertEquals("无占位文案", result.message)
    }

    /** 6. 占位符替换：字典命中的 `{name}` 被参值替换，usedParams 记录该参数名。 */
    @Test
    fun placeholderReplaced() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "greeting",
                localeTag = "en",
                table = table,
                params = mapOf("name" to "World"),
            )
        )
        assertEquals("Hello, World!", result.message)
        assertEquals(listOf("name"), result.usedParams)
        assertEquals(emptyList<String>(), result.missingParams)
    }

    /** 7. 同名重复占位符：同一名字出现多处，全部替换；usedParams 只记一次。 */
    @Test
    fun repeatedPlaceholderAllReplaced() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "repeated",
                localeTag = "en",
                table = table,
                params = mapOf("name" to "砚"),
            )
        )
        assertEquals("砚 再次 砚", result.message)
        assertEquals(listOf("name"), result.usedParams)
    }

    /** 8. 缺参保留：字典缺该参数时原占位符原样保留，并记入 missingParams。 */
    @Test
    fun missingParamKeptLiteral() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "greeting",
                localeTag = "en",
                table = table,
                params = emptyMap(),
            )
        )
        assertEquals("Hello, {name}!", result.message)
        assertEquals(listOf("name"), result.missingParams)
        assertEquals(emptyList<String>(), result.usedParams)
    }

    /** 9. 未用参记录：字典提供但文案未引用的参数名记入 unusedParams。 */
    @Test
    fun unusedParamRecorded() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "greeting",
                localeTag = "en",
                table = table,
                params = mapOf("name" to "阿砚", "extra" to "备用"),
            )
        )
        assertEquals("Hello, 阿砚!", result.message)
        assertEquals(listOf("extra"), result.unusedParams)
    }

    /** 10. printf 风格不支持：检出 %s 只留痕不格式化，字面量原样保留，不抛异常。 */
    @Test
    fun printfStyleUnsupported() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "printf",
                localeTag = "en",
                table = table,
                params = mapOf("done" to "3"),
            )
        )
        assertEquals(true, result.unsupportedStyle)
        assertEquals("进度 3 / %s", result.message)
    }

    /** 11. 空键表：外层键表为空，落 EmptyTable 态，不补默认文案。 */
    @Test
    fun emptyTable() {
        val result = LocaleMessageResolver.resolve("greeting", "en", emptyMap())
        assertEquals(true, result is ResolveResult.EmptyTable)
        assertEquals("键表为空，无可选候选文案", (result as ResolveResult.EmptyTable).reason)
    }

    /** 12. 语言非法（空）：空串标签落 InvalidLocale 态。 */
    @Test
    fun invalidLocaleBlank() {
        val result = LocaleMessageResolver.resolve("plain", "", table)
        assertEquals(true, result is ResolveResult.InvalidLocale)
        assertEquals("语言标签为空或全空白", (result as ResolveResult.InvalidLocale).reason)
    }

    /** 13. 语言非法（字符）：标签含空格 / 斜杠等非法字符，落 InvalidLocale 态。 */
    @Test
    fun invalidLocaleIllegalChar() {
        val result = LocaleMessageResolver.resolve("plain", "zh-Hans/CN", table)
        assertEquals(true, result is ResolveResult.InvalidLocale)
        val invalid = result as ResolveResult.InvalidLocale
        assertEquals("zh-Hans/CN", invalid.tag)
    }

    /** 14. 缺键带回退链：键不在表内，落 MissingKey 态并带回已尝试的三级标签链。 */
    @Test
    fun missingKeyCarriesChain() {
        val result = LocaleMessageResolver.resolve("nope", "zh-Hans", table)
        assertEquals(true, result is ResolveResult.MissingKey)
        val missing = result as ResolveResult.MissingKey
        assertEquals("nope", missing.key)
        assertEquals(listOf("zh-hans", "zh", "en"), missing.attemptedChain)
    }

    /** 15. 空文案态：命中候选值为空串，落 EmptyMessage 态并标命中语言。 */
    @Test
    fun emptyMessageState() {
        val result = LocaleMessageResolver.resolve("empty", "en", table)
        assertEquals(true, result is ResolveResult.EmptyMessage)
        val empty = result as ResolveResult.EmptyMessage
        assertEquals("en", empty.matchedLanguage)
        assertEquals("键「empty」在语言 en 下候选值为空串", empty.reason)
    }

    /** 16. 确定性：同输入两次调用结果逐字相等（data class 全字段比较）。 */
    @Test
    fun deterministicSameInputTwice() {
        val first = LocaleMessageResolver.resolve(
            key = "mix",
            localeTag = "en",
            table = table,
            params = mapOf("a" to "甲", "b" to "乙"),
        )
        val second = LocaleMessageResolver.resolve(
            key = "mix",
            localeTag = "en",
            table = table,
            params = mapOf("a" to "甲", "b" to "乙"),
        )
        assertEquals(first, second)
        assertEquals("甲 与 乙", asResolved(first).message)
    }

    /** 17. 标签归一：大写与下划线写法归一后仍精确命中 zh-Hans 候选。 */
    @Test
    fun tagNormalizationUnderscoreUppercase() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "greeting",
                localeTag = "ZH_HANS",
                table = table,
                params = mapOf("name" to "阿砚"),
            )
        )
        assertEquals(FallbackLevel.EXACT, result.fallbackLevel)
        assertEquals("zh-Hans", result.matchedLanguage)
        assertEquals("你好，阿砚！", result.message)
    }

    /** 18. 混合留痕：同一文案内已用 / 缺参 / 未用参三类参数同时归类正确。 */
    @Test
    fun mixedUsedMissingUnused() {
        val result = asResolved(
            LocaleMessageResolver.resolve(
                key = "mix",
                localeTag = "en",
                table = table,
                params = mapOf("a" to "甲", "c" to "丙"),
            )
        )
        assertEquals("甲 与 {b}", result.message)
        assertEquals(listOf("a"), result.usedParams)
        assertEquals(listOf("b"), result.missingParams)
        assertEquals(listOf("c"), result.unusedParams)
    }
}
