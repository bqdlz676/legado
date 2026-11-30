package io.legado.app.core.compute

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 文本归一化器单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/compute/TextNormalizer.kt:21`）：
 * `override fun normalize(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")`
 * 实际能力仅两条：① 首尾空白剥除（trim）；② 连续空白折叠为单个半角空格（\s+ → 空格）。
 * 不做全角半角转换、不做标点规整、不做 Unicode 归一；断言只绑这两条真实行为值。
 *
 * 每条用例标注「改哪一行生产代码会让它红」：生产件只读，本文件不改动它。
 */
class TextNormalizerTest {

    private val normalizer: TextNormalizer = DefaultTextNormalizer()

    @Test
    fun `空串归一返回空串`() {
        // 红点：生产行 `raw.trim()` 对空串若改为返回非空，或 replace 给空串补了空格，本用例红。
        assertEquals("", normalizer.normalize(""))
    }

    @Test
    fun `纯空白串归一返回空串`() {
        // 红点：trim 未剥除首尾空白、或 \s+ 折叠后残留空格，本用例红。
        assertEquals("", normalizer.normalize("   \t\n  "))
    }

    @Test
    fun `首尾空白被剥除文字本体保留`() {
        // 红点：去掉 `raw.trim()` 只留 replace，首尾空格会残留，本用例红。
        assertEquals("春秋", normalizer.normalize("  春秋  "))
    }

    @Test
    fun `连续内部空格折叠为单个空格`() {
        // 红点：去掉 `replace(Regex("\\s+"), " ")`，内部多空格原样保留，本用例红。
        assertEquals("春 秋", normalizer.normalize("春  秋"))
    }

    @Test
    fun `制表符换行回车折叠为单个空格`() {
        // 红点：正则若只匹配空格（如 " +"），\t \n \r 不被折叠，本用例红。
        assertEquals("春 秋 冬", normalizer.normalize("春\t秋\n冬\r"))
    }

    @Test
    fun `混合连续空白折叠为单个空格`() {
        // 红点：trim 与折叠任一环节漏处理混合空白，结果出现双空格或残留空白，本用例红。
        assertEquals("春 秋", normalizer.normalize("春 \t\n  秋"))
    }

    @Test
    fun `无空白文字原样返回不改动`() {
        // 红点：归一化若额外改动非空白字符（如全角转半角、标点替换），本用例红。
        assertEquals("周易", normalizer.normalize("周易"))
    }

    @Test
    fun `接口类型引用默认实现归一行为一致`() {
        // 红点：DefaultTextNormalizer 若未实现 TextNormalizer 接口（类型不兼容），编译即红；
        // 实现类若换了归一规则，经接口引用调用的结果与真实行为不符，本用例红。
        val viaInterface: TextNormalizer = DefaultTextNormalizer()
        // 期望值按接口 KDoc 口径：连续空白折叠为单个空格、去首尾空白，中间原有单空格保留。
        assertEquals("案上 无书", viaInterface.normalize(" 案上 无书 "))
    }
}
