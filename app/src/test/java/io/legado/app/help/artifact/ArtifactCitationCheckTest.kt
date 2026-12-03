package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W25 名物出处可回源校验纯 JVM 验收（只用 org.junit + java.*，不依赖 Android / Compose / 资源）。
 *
 * 覆盖四态：Verified 主路径与归一放宽；Mismatch 书名 / 篇名 / 引文三类差异位；
 * MissingField 单缺与多缺；Uncheckable 空库 / 跨卷 / 过短 / 超长。另含省略号、书名简写、
 * 全半角混排、异体字归一、重复校验幂等等边界。既有 W08/W19 契约只读引用，本测试不改既有文件。
 */
class ArtifactCitationCheckTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun source(
        book: String,
        chapter: String,
        quote: String,
        location: String,
    ) = ArtifactCitationSource(bookTitle = book, chapter = chapter, quote = quote, location = location)

    private fun library(vararg entries: ArtifactCitationSource) = ArtifactCitationLibrary(entries.toList())

    private fun citation(book: String, chapter: String, quote: String) =
        ArtifactCitation(bookTitle = book, chapter = chapter, quote = quote)

    @Test
    fun `三元逐字命中走Verified且命中位置原样回读`() {
        val lib = library(
            source("《史记》", "卷一百三十", "飞鸟尽良弓藏", "史记·卷一百三十·列传第二"),
        )

        val result = ArtifactCitationChecker.check(lib, citation("《史记》", "卷一百三十", "飞鸟尽，良弓藏"))

        assertInstanceOf(ArtifactCitationCheck.Verified::class.java, result)
        val verified = result as ArtifactCitationCheck.Verified
        assertEquals("史记·卷一百三十·列传第二", verified.hit.location)
        assertEquals("卷一百三十", verified.hit.chapter)
    }

    @Test
    fun `缺书名走MissingField且只列书名`() {
        val lib = library(source("《史记》", "卷一百三十", "飞鸟尽良弓藏", "loc-01"))

        val result = ArtifactCitationChecker.check(lib, citation("", "卷一百三十", "飞鸟尽良弓藏"))

        assertInstanceOf(ArtifactCitationCheck.MissingField::class.java, result)
        val missing = result as ArtifactCitationCheck.MissingField
        assertEquals(listOf(CitationField.BOOK_TITLE), missing.missing)
        assertEquals("卷一百三十", missing.raw.chapter)
    }

    @Test
    fun `缺篇名与引文走MissingField且按固定顺序列两项`() {
        val lib = library(source("《史记》", "卷一百三十", "飞鸟尽良弓藏", "loc-01"))

        val result = ArtifactCitationChecker.check(lib, citation("《史记》", "  ", ""))

        assertInstanceOf(ArtifactCitationCheck.MissingField::class.java, result)
        val missing = result as ArtifactCitationCheck.MissingField
        assertEquals(listOf(CitationField.CHAPTER, CitationField.QUOTE), missing.missing)
    }

    @Test
    fun `空引文库走Uncheckable而非查无此书`() {
        val lib = library()

        val result = ArtifactCitationChecker.check(lib, citation("《史记》", "卷一百三十", "飞鸟尽良弓藏"))

        assertInstanceOf(ArtifactCitationCheck.Uncheckable::class.java, result)
        assertTrue((result as ArtifactCitationCheck.Uncheckable).reason.contains("引文库为空"))
    }

    @Test
    fun `跨卷引用走Uncheckable并说明无法回源`() {
        val lib = library(source("《史记》", "卷一百三十", "飞鸟尽良弓藏", "loc-01"))

        val result = ArtifactCitationChecker.check(lib, citation("《史记》", "卷一/卷二", "飞鸟尽良弓藏"))

        assertInstanceOf(ArtifactCitationCheck.Uncheckable::class.java, result)
        assertTrue((result as ArtifactCitationCheck.Uncheckable).reason.contains("跨卷"))
    }

    @Test
    fun `书名库中无候选走Mismatch且差异字段为书名`() {
        val lib = library(source("《史记》", "卷一百三十", "飞鸟尽良弓藏", "loc-01"))

        val result = ArtifactCitationChecker.check(lib, citation("《汉书》", "卷三十", "飞鸟尽良弓藏"))

        assertInstanceOf(ArtifactCitationCheck.Mismatch::class.java, result)
        val mismatch = result as ArtifactCitationCheck.Mismatch
        assertEquals(CitationField.BOOK_TITLE, mismatch.differences.first().field)
        assertEquals(-1, mismatch.differences.first().position)
    }

    @Test
    fun `篇章号不匹配走Mismatch且差异字段为篇名`() {
        val lib = library(source("《史记》", "卷一百三十", "飞鸟尽良弓藏", "loc-01"))

        val result = ArtifactCitationChecker.check(lib, citation("《史记》", "卷一百三十一", "飞鸟尽良弓藏"))

        assertInstanceOf(ArtifactCitationCheck.Mismatch::class.java, result)
        val mismatch = result as ArtifactCitationCheck.Mismatch
        assertEquals(CitationField.CHAPTER, mismatch.differences.first().field)
    }

    @Test
    fun `引文不可比走Mismatch并给出首个差异位`() {
        val lib = library(source("《史记》", "卷一百三十", "飞鸟尽良弓藏", "loc-01"))

        val result = ArtifactCitationChecker.check(lib, citation("《史记》", "卷一百三十", "狡兔死走狗烹"))

        assertInstanceOf(ArtifactCitationCheck.Mismatch::class.java, result)
        val mismatch = result as ArtifactCitationCheck.Mismatch
        val diff = mismatch.differences.first()
        assertEquals(CitationField.QUOTE, diff.field)
        assertEquals(0, diff.position)
    }

    @Test
    fun `引文含省略号归一后命中Verified`() {
        val lib = library(source("《诗经》", "周南·桃夭", "桃之夭夭，灼灼其华", "诗经·周南·桃夭"))

        val result = ArtifactCitationChecker.check(
            lib,
            citation("《诗经》", "周南·桃夭", "桃之夭夭……灼灼其华"),
        )

        assertInstanceOf(ArtifactCitationCheck.Verified::class.java, result)
    }

    @Test
    fun `全书名简写按前缀放宽命中Verified`() {
        val lib = library(source("史记·项羽本纪", "卷七", "力拔山兮气盖世", "项羽本纪·卷七"))

        val result = ArtifactCitationChecker.check(lib, citation("史记", "卷七", "力拔山兮气盖世"))

        assertInstanceOf(ArtifactCitationCheck.Verified::class.java, result)
    }

    @Test
    fun `全角半角混排归一后命中Verified`() {
        val lib = library(source("《望庐山瀑布》", "其二", "飞流直下3000尺", "唐诗·望庐山瀑布"))

        val result = ArtifactCitationChecker.check(
            lib,
            citation("《望庐山瀑布》", "其二", "飞流直下３０００尺"),
        )

        assertInstanceOf(ArtifactCitationCheck.Verified::class.java, result)
    }

    @Test
    fun `超长引文走Uncheckable不做模糊匹配`() {
        val longQuote = "山".repeat(ArtifactCitationChecker.MAX_QUOTE_LENGTH + 10)
        val lib = library(source("《山海经》", "南山经", "南山之首曰鹊山", "山海经·南山经"))

        val result = ArtifactCitationChecker.check(lib, citation("《山海经》", "南山经", longQuote))

        assertInstanceOf(ArtifactCitationCheck.Uncheckable::class.java, result)
        assertTrue((result as ArtifactCitationCheck.Uncheckable).reason.contains("超出"))
    }

    @Test
    fun `同一输入重复校验结果幂等相等`() {
        val lib = library(source("《史记》", "卷一百三十", "飞鸟尽良弓藏", "loc-01"))
        val cite = citation("《史记》", "卷一百三十", "飞鸟尽良弓藏")

        val first = ArtifactCitationChecker.check(lib, cite)
        val second = ArtifactCitationChecker.check(lib, cite)

        assertEquals(first, second)
        assertInstanceOf(ArtifactCitationCheck.Verified::class.java, second)
    }

    @Test
    fun `常见异体字归一后命中Verified`() {
        val lib = library(source("《兰亭集序》", "序", "羣贤毕至少长咸集", "兰亭集序"))

        val result = ArtifactCitationChecker.check(lib, citation("《兰亭集序》", "序", "群贤毕至，少长咸集"))

        assertInstanceOf(ArtifactCitationCheck.Verified::class.java, result)
    }

    @Test
    fun `引文过短归一后为空义走Uncheckable格式非法`() {
        val lib = library(source("《诗经》", "周南·桃夭", "桃之夭夭", "诗经·周南·桃夭"))

        val result = ArtifactCitationChecker.check(lib, citation("《诗经》", "周南·桃夭", "风"))

        assertInstanceOf(ArtifactCitationCheck.Uncheckable::class.java, result)
        assertTrue((result as ArtifactCitationCheck.Uncheckable).reason.contains("格式非法"))
    }
}
