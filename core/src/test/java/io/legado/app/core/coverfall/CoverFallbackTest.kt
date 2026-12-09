package io.legado.app.core.coverfall

import io.legado.app.core.coverfall.CoverFallback.FallbackCause
import io.legado.app.core.coverfall.CoverFallback.FallbackResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CoverFallback] 封面兜底裁决纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：成因四分类确定性、FNV-1a 散列同输入逐字段相等、档位位段轮换、
 * 书名作者均无可用字落拒绝态；bookId 空 / 格非法 / 身份不可用各有确定分支。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class CoverFallbackTest {

    /** 取裁决成立方案；非成立分支由各用例先断言状态再取字段。 */
    private fun decidedOf(result: FallbackResult): CoverFallback.FallbackScheme =
        (result as FallbackResult.Decided).scheme

    @Test
    fun `成因按 URL 与失败标记确定性归类`() {
        // 红点：归类顺序漂移，空串 / 非法地址 / 解码 / 下载成因断言会红。
        assertEquals(FallbackCause.MISSING_URL, CoverFallback.classifyCause(null, false, false))
        assertEquals(FallbackCause.MISSING_URL, CoverFallback.classifyCause("   ", false, false))
        assertEquals(FallbackCause.INVALID_URL, CoverFallback.classifyCause("ftp://host/x", false, false))
        assertEquals(FallbackCause.INVALID_URL, CoverFallback.classifyCause("not a url", false, false))
        assertEquals(
            FallbackCause.DOWNLOAD_FAILED,
            CoverFallback.classifyCause("https://example.com/a.jpg", downloadFailed = true, decodeFailed = false),
        )
        assertEquals(
            FallbackCause.DECODE_FAILED,
            CoverFallback.classifyCause("https://example.com/a.jpg", downloadFailed = true, decodeFailed = true),
        )
    }

    @Test
    fun `bookId 为空落 EmptyBookId`() {
        // 红点：空 id 被猜默认键，EmptyBookId 断言会红。
        val result = CoverFallback.plan(
            bookId = "  ",
            title = "春秋",
            author = "孔子",
            cause = FallbackCause.MISSING_URL,
            cellWidth = 120,
            cellHeight = 180,
        )
        assertTrue(result is FallbackResult.EmptyBookId)
    }

    @Test
    fun `格尺寸非正落 InvalidCell`() {
        // 红点：零尺寸被按 1px 排版，InvalidCell 断言会红。
        val result = CoverFallback.plan(
            bookId = "b1",
            title = "春秋",
            author = "孔子",
            cause = FallbackCause.MISSING_URL,
            cellWidth = 0,
            cellHeight = 180,
        )
        assertTrue(result is FallbackResult.InvalidCell)
    }

    @Test
    fun `书名作者均无可用字落 UnusableIdentity`() {
        // 红点：纯标点 / emoji 书名被兜底成默认字，UnusableIdentity 断言会红。
        val result = CoverFallback.plan(
            bookId = "b2",
            title = "！？……",
            author = "😀📚",
            cause = FallbackCause.INVALID_URL,
            cellWidth = 120,
            cellHeight = 180,
        )
        assertTrue(result is FallbackResult.UnusableIdentity)
    }

    @Test
    fun `裁决成立字段齐备且成因回写进依据码`() {
        // 红点：成因丢成「占位」二字，或档位字段缺失，reason / cause 断言会红。
        val result = CoverFallback.plan(
            bookId = "b3",
            title = "《红楼梦》",
            author = "曹雪芹",
            cause = FallbackCause.DECODE_FAILED,
            cellWidth = 120,
            cellHeight = 180,
        )
        val scheme = decidedOf(result)
        assertEquals("b3", scheme.bookId)
        assertTrue(scheme.glyph.isNotEmpty())
        assertEquals(FallbackCause.DECODE_FAILED, scheme.cause)
        assertTrue(scheme.reason.contains(FallbackCause.DECODE_FAILED.label))
        assertTrue(scheme.reason.contains(scheme.baseColor.label))
        assertTrue(scheme.reason.contains(scheme.pattern.label))
        assertTrue(scheme.reason.contains(scheme.glyphPosition.label))
    }

    @Test
    fun `书名无可用字退化取作者字`() {
        // 红点：书名纯标点时直接判身份不可用，不退作者，字形断言会红。
        val result = CoverFallback.plan(
            bookId = "b4",
            title = "……",
            author = "鲁迅",
            cause = FallbackCause.DOWNLOAD_FAILED,
            cellWidth = 120,
            cellHeight = 180,
        )
        val scheme = decidedOf(result)
        assertEquals("鲁迅", scheme.glyph)
    }

    @Test
    fun `同输入两次裁决逐字段相等确定性`() {
        // 红点：散列 / 档位混入随机或时钟，两次结果不一致，逐项比对会红。
        val first = decidedOf(
            CoverFallback.plan("b5", "西游记", "吴承恩", FallbackCause.MISSING_URL, 120, 180),
        )
        val second = decidedOf(
            CoverFallback.plan("b5", "西游记", "吴承恩", FallbackCause.MISSING_URL, 120, 180),
        )
        assertEquals(first, second)
    }

    @Test
    fun `同标题不同作者散列键不同`() {
        // 红点：散列键没混入作者，同名书落同一色，hashKey 断言会红。
        val a = decidedOf(CoverFallback.plan("b6", "子夜", "茅盾", FallbackCause.MISSING_URL, 120, 180))
        val b = decidedOf(CoverFallback.plan("b7", "子夜", "李四", FallbackCause.MISSING_URL, 120, 180))
        assertNotEquals(a.hashKey, b.hashKey)
    }

    @Test
    fun `批量 bookId 三档轮换均有覆盖`() {
        // 红点：位段联动导致底色 / 纹样 / 字位只落固定一档，覆盖断言会红。
        val schemes = (1..40).map {
            decidedOf(
                CoverFallback.plan(
                    "book-$it",
                    "书名$it",
                    "作者$it",
                    FallbackCause.MISSING_URL,
                    120,
                    180,
                ),
            )
        }
        assertTrue(schemes.map { it.baseColor }.toSet().size > 1)
        assertTrue(schemes.map { it.pattern }.toSet().size > 1)
        assertTrue(schemes.map { it.glyphPosition }.toSet().size > 1)
    }

    @Test
    fun `非法 URL 成因方案仍出确定性占位`() {
        // 红点：成因非法时整包拒绝不出方案，落兜底空卡，方案非空断言会红。
        val result = CoverFallback.plan(
            bookId = "b8",
            title = "围城",
            author = "钱钟书",
            cause = FallbackCause.INVALID_URL,
            cellWidth = 120,
            cellHeight = 180,
        )
        val scheme = decidedOf(result)
        assertEquals(FallbackCause.INVALID_URL, scheme.cause)
        assertTrue(scheme.reason.contains(FallbackCause.INVALID_URL.label))
    }
}
