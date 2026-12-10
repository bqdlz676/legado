package io.legado.app.core.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PhoneticSplitter] 音标归一与音节切分单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 覆盖：双音节、三音节、单音节无分隔态、外层括号归一、连续分隔符拒绝、括号不配对拒绝、
 * 空音标拒绝、音节数超上限拒绝、音标超长拒绝、重音位置识别（首 / 次音节）、重音悬空拒绝、
 * 幂等、首尾分隔符拒绝、混合分隔符、大样本抽样、确定序、方括号剥除、重音符号保留、
 * 奇数斜杠拒绝；每条用例标注「改坏哪条规则会红」。
 */
class PhoneticSplitterTest {

    /** 取 Split 分支；非该态直接红，避免空断言。 */
    private fun split(result: PhoneticResult): PhoneticResult.Split {
        assertTrue(result is PhoneticResult.Split)
        return result as PhoneticResult.Split
    }

    /** 取 Single 分支；非该态直接红。 */
    private fun single(result: PhoneticResult): PhoneticResult.Single {
        assertTrue(result is PhoneticResult.Single)
        return result as PhoneticResult.Single
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(result: PhoneticResult): PhoneticResult.Rejected {
        assertTrue(result is PhoneticResult.Rejected)
        return result as PhoneticResult.Rejected
    }

    // ---- 主路径：多音节切分 ----

    /** 双音节：空格分隔切成两段，顺序即输入顺序；改坏切分会红。 */
    @Test
    fun twoSyllablesSplit() {
        val result = split(PhoneticSplitter.split("kəˈnek tɪd"))
        assertEquals(listOf("kəˈnek", "tɪd"), result.syllables)
        assertEquals(2, result.record.syllableCount)
        assertEquals(2, result.syllables.size)
    }

    /** 三音节：空格分隔三段全部保留；改坏多段切分会红。 */
    @Test
    fun threeSyllablesSplit() {
        val result = split(PhoneticSplitter.split("ˈkæm ər əl"))
        assertEquals(listOf("ˈkæm", "ər", "əl"), result.syllables)
        assertEquals(3, result.record.syllableCount)
    }

    /** 混合分隔符：中间圆点与连字符混用，仍按统一分隔符集切出三段；改坏分隔符集会红。 */
    @Test
    fun mixedDelimitersSplit() {
        val result = split(PhoneticSplitter.split("ˈkæm·ər-əl"))
        assertEquals(listOf("ˈkæm", "ər", "əl"), result.syllables)
        assertEquals(3, result.record.syllableCount)
    }

    // ---- 单音节 / 括号归一 ----

    /** 单音节无分隔态：整串作为唯一音节进 Single，不硬切成空清单；改坏单音节分支会红。 */
    @Test
    fun singleSyllableNoDelimiter() {
        val result = single(PhoneticSplitter.split("bʊk"))
        assertEquals("bʊk", result.whole)
        assertEquals(1, result.record.syllableCount)
        assertNull(result.record.stressIndex)
    }

    /** 外层圆括号归一：剥去单层括号，归一串不含括号；改坏括号剥除会红。 */
    @Test
    fun outerParenthesesNormalized() {
        val result = single(PhoneticSplitter.split("(kæt)"))
        assertEquals("kæt", result.whole)
        assertEquals("kæt", result.record.normalized)
        assertTrue(result.events.any { it is PhoneticEvent.OuterBracketsStripped })
    }

    /** 外层斜杠包裹（IPA 写法）归一：成对斜杠剥除；改坏斜杠配对会红。 */
    @Test
    fun outerSlashNormalized() {
        val result = single(PhoneticSplitter.split("/bʊk/"))
        assertEquals("bʊk", result.whole)
        assertEquals("bʊk", result.record.normalized)
    }

    /** 方括号包裹同样剥除一层；改坏括号表会红。 */
    @Test
    fun outerSquareBracketsNormalized() {
        val result = split(PhoneticSplitter.split("[a b]"))
        assertEquals(listOf("a", "b"), result.syllables)
        assertEquals("a b", result.record.normalized)
    }

    // ---- 重音定位 ----

    /** 首音节重音：主重音序号记 0，符号保留在音节文本内；改坏重音定位会红。 */
    @Test
    fun stressOnFirstSyllableRecognized() {
        val result = split(PhoneticSplitter.split("ˈæp.əl"))
        assertEquals(0, result.stressIndex)
        assertEquals(0, result.record.stressIndex)
        assertTrue(result.syllables.first().contains(PhoneticLimits.PRIMARY_STRESS))
        assertTrue(result.events.filterIsInstance<PhoneticEvent.StressMarked>().single().index == 0)
    }

    /** 次音节重音：重音序号记 1；改坏序号计算会红。 */
    @Test
    fun stressOnSecondSyllableRecognized() {
        val result = split(PhoneticSplitter.split("bə ˈnæn ə"))
        assertEquals(1, result.stressIndex)
        assertEquals(listOf("bə", "ˈnæn", "ə"), result.syllables)
    }

    /** 重音符号保留：音节文本内的 ˈ 不被剥离；改坏符号保留会红。 */
    @Test
    fun stressMarkPreservedInText() {
        val result = single(PhoneticSplitter.split("ˈkæt"))
        assertEquals("ˈkæt", result.whole)
        assertEquals(0, result.record.stressIndex)
    }

    // ---- 拒绝路径 ----

    /** 连续分隔符拒绝：两个空格相邻，整串拒绝并带连续分隔符类别；改坏连续闸会红。 */
    @Test
    fun consecutiveDelimitersRejected() {
        val result = rejected(PhoneticSplitter.split("ə  b"))
        assertEquals(PhoneticOffense.Kind.CONSECUTIVE_DELIMITERS, result.offenses.single().kind)
        assertTrue(result.reason.contains("相邻分隔符"))
    }

    /** 括号不配对拒绝：左括号无右括号；改坏配对校验会红。 */
    @Test
    fun unbalancedParenthesesRejected() {
        val result = rejected(PhoneticSplitter.split("(kæt"))
        assertEquals(PhoneticOffense.Kind.UNBALANCED_PARENS, result.offenses.single().kind)
        assertTrue(result.reason.contains("括号不配对"))
    }

    /** 奇数斜杠拒绝：单个斜杠不成对，按括号不配对处理；改坏斜杠偶数校验会红。 */
    @Test
    fun oddSlashRejected() {
        val result = rejected(PhoneticSplitter.split("k/æt"))
        assertEquals(PhoneticOffense.Kind.UNBALANCED_PARENS, result.offenses.single().kind)
    }

    /** 空音标拒绝：空串与纯空白各一；改坏空串闸会红（可能吐单音节空串）。 */
    @Test
    fun emptyPhoneticRejected() {
        val blank = rejected(PhoneticSplitter.split(""))
        assertEquals(PhoneticOffense.Kind.EMPTY, blank.offenses.single().kind)
        val whitespace = rejected(PhoneticSplitter.split("   "))
        assertEquals(PhoneticOffense.Kind.EMPTY, whitespace.offenses.single().kind)
    }

    /** 音节数超上限拒绝：13 个音节超过兜底上限 12；改坏上限闸会红。 */
    @Test
    fun tooManySyllablesRejected() {
        val input = (1..13).joinToString(" ") { "s${it}" }
        val result = rejected(PhoneticSplitter.split(input))
        assertEquals(PhoneticOffense.Kind.TOO_MANY_SYLLABLES, result.offenses.single().kind)
        assertTrue(result.reason.contains("13"))
    }

    /** 音标超长拒绝：81 字符超过兜底长度上限 80；改坏长度闸会红。 */
    @Test
    fun tooLongRejected() {
        val result = rejected(PhoneticSplitter.split("a".repeat(PhoneticLimits.MAX_PHONETIC_LENGTH + 1)))
        assertEquals(PhoneticOffense.Kind.TOO_LONG, result.offenses.single().kind)
        assertTrue(result.reason.contains("超过上限"))
    }

    /** 重音悬空拒绝：重音符号挂在空音节段上，未附着任何元音音节；改坏悬空校验会红。 */
    @Test
    fun stressOutOfRangeRejected() {
        val result = rejected(PhoneticSplitter.split("ˈ·ˈæb"))
        assertEquals(PhoneticOffense.Kind.STRESS_OUT_OF_RANGE, result.offenses.single().kind)
        assertTrue(result.reason.contains("重音"))
    }

    /** 首字符为分隔符拒绝：圆点打头切不出首音节；改坏首尾闸会红。 */
    @Test
    fun leadingDelimiterRejected() {
        val result = rejected(PhoneticSplitter.split(".kæt"))
        assertEquals(PhoneticOffense.Kind.DELIMITER_AT_EDGE, result.offenses.single().kind)
    }

    /** 尾字符为分隔符拒绝：连字符结尾切不出尾音节；改坏首尾闸会红。 */
    @Test
    fun trailingDelimiterRejected() {
        val result = rejected(PhoneticSplitter.split("kæt-"))
        assertEquals(PhoneticOffense.Kind.DELIMITER_AT_EDGE, result.offenses.single().kind)
    }

    // ---- 确定性 / 幂等 / 抽样 ----

    /** 幂等：同一输入连调两次，结论逐字段一致；改坏纯函数性（引入可变状态）会红。 */
    @Test
    fun idempotentSameInput() {
        val input = "kəˈnek tɪd"
        assertEquals(PhoneticSplitter.split(input), PhoneticSplitter.split(input))
    }

    /** 确定序：括号包裹与裸串等价归一，归一串一致；输出不依赖 hash 序。改坏归一稳定性会红。 */
    @Test
    fun deterministicNormalizationNoHashDependence() {
        val wrapped = split(PhoneticSplitter.split("(a b)"))
        val bare = split(PhoneticSplitter.split("a b"))
        assertEquals(bare.record.normalized, wrapped.record.normalized)
        assertEquals(bare.syllables, wrapped.syllables)
    }

    /** 大样本抽样：100 组双音节词全部切出两段，音节数与清单长度对齐；改坏批量切分会红。 */
    @Test
    fun largeSampleSpotCheck() {
        val inputs = (0 until 100).map { "s${it}a s${it}b" }
        val results = inputs.map { split(PhoneticSplitter.split(it)) }
        assertEquals(100, results.size)
        assertTrue(results.all { it.syllables.size == 2 })
        assertTrue(results.all { it.record.syllableCount == 2 })
        assertEquals(
            (0 until 100).flatMap { listOf("s${it}a", "s${it}b") },
            results.flatMap { it.syllables },
        )
    }
}
