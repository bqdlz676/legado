package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteQrPayloadEvent.Build
import io.legado.app.core.quote.QuoteQrPayloadResult.Constructed
import io.legado.app.core.quote.QuoteQrPayloadResult.Rejected
import io.legado.app.core.quote.QuoteQrRejectReason.BOOK_IDENT_EMPTY
import io.legado.app.core.quote.QuoteQrRejectReason.CONTROL_CHAR
import io.legado.app.core.quote.QuoteQrRejectReason.EXCERPT_TOO_LONG_NO_TRUNCATE
import io.legado.app.core.quote.QuoteQrRejectReason.FIELD_ALL_BLANK
import io.legado.app.core.quote.QuoteQrRejectReason.PAYLOAD_TOO_LONG
import io.legado.app.core.quote.QuoteQrRejectReason.POSITION_NEGATIVE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * [QuoteQrPayloadBuilder] 引文二维码载荷构造单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：字段序固定 书目标识 → 页码 → 摘要 → 来源标记；分隔符与反斜杠
 * 转义；软控制字符剔除、硬控制字符整单拒绝；摘要软裁保标识与页码、回传截短标记；不允许
 * 截短 / 总长超上限 / 标识空 / 页码负 / 字段全空各有封闭分支；同输入幂等、确定、不依赖
 * 哈希序。每条用例标注「改坏哪条生产规则会让它红」。
 */
class QuoteQrPayloadBuilderTest {

    /** 夹具书目标识：字母 + 连字符，稳定短键形态。 */
    private val bookIdent = "zhu-001"

    /** 夹具页码：非负整数。 */
    private val position = 3

    /** 夹具摘要：常规长度，不触发截短。 */
    private val excerpt = "君子博学而日参省乎己"

    /** 夹具来源标记：短章节标记。 */
    private val sourceTag = "荀子·劝学"

    /** 快捷构造；阈值取生产件头部集中常量。 */
    private fun build(
        bookIdent: String = this.bookIdent,
        position: Int = this.position,
        excerpt: String = this.excerpt,
        sourceTag: String = this.sourceTag,
        allowTruncate: Boolean = true,
    ): QuoteQrPayloadResult = QuoteQrPayloadBuilder.build(
        bookIdent = bookIdent,
        position = position,
        excerpt = excerpt,
        sourceTag = sourceTag,
        allowTruncate = allowTruncate,
    )

    @Test
    fun `四段齐全按固定字段序构造`() {
        // 红点：段序打乱、漏段、长度口径或截断标志错，分段与长度断言会红。
        val result = build() as Constructed
        val parts = result.payload.split(QR_PAYLOAD_FIELD_SEPARATOR)
        assertEquals(4, parts.size)
        assertEquals(bookIdent, parts[0])
        assertEquals(position.toString(), parts[1])
        assertEquals(excerpt, parts[2])
        assertEquals(sourceTag, parts[3])
        assertEquals(result.payload.length, result.length)
        assertFalse(result.truncated)
        assertTrue(result.length <= QR_PAYLOAD_MAX_TOTAL_CHARS)
    }

    @Test
    fun `字段序固定不随入参形态变化`() {
        // 红点：字段序改成哈希序 / 集合遍历序，首尾边界断言会红。
        val result = build() as Constructed
        assertTrue(result.payload.startsWith("$bookIdent${QR_PAYLOAD_FIELD_SEPARATOR}$position"))
        assertTrue(result.payload.endsWith(sourceTag))
    }

    @Test
    fun `分隔符出现在字段内被转义`() {
        // 红点：分隔符未转义导致字段错位，原始竖线计数与转义片段断言会红。
        val tainted = "道${QR_PAYLOAD_FIELD_SEPARATOR}可道"
        val result = build(excerpt = tainted) as Constructed
        assertTrue(result.payload.contains("道\\${QR_PAYLOAD_FIELD_SEPARATOR}可道"))
        // 三个字段分隔符 + 一个被转义的字段内竖线。
        assertEquals(4, result.payload.count { it == QR_PAYLOAD_FIELD_SEPARATOR[0] })
        assertEquals(1, result.payload.count { it == QR_PAYLOAD_ESCAPE_CHAR })
    }

    @Test
    fun `反斜杠被双写转义`() {
        // 红点：反斜杠未双写，转义后反斜杠计数断言会红。
        val tainted = "a${QR_PAYLOAD_ESCAPE_CHAR}b"
        val result = build(bookIdent = tainted) as Constructed
        assertTrue(result.payload.startsWith("a${QR_PAYLOAD_ESCAPE_CHAR}${QR_PAYLOAD_ESCAPE_CHAR}b"))
        assertEquals(2, result.payload.count { it == QR_PAYLOAD_ESCAPE_CHAR })
    }

    @Test
    fun `软控制字符从字段内剔除`() {
        // 红点：软控制字符漏剔进成品，载荷内控制符存在性断言会红。
        val tainted = "君子\n博学\t日参"
        val result = build(excerpt = tainted) as Constructed
        assertFalse(result.payload.contains('\n'))
        assertFalse(result.payload.contains('\t'))
        assertTrue(result.payload.contains("君子博学日参"))
    }

    @Test
    fun `硬控制字符整单拒绝`() {
        // 红点：NUL / DEL 被静默清洗或放行，原因码断言会红。
        val nul = build(excerpt = "正文${'\u0000'}带空字节")
        val del = build(sourceTag = "标记${'\u007f'}删除符")
        assertEquals(CONTROL_CHAR, (nul as Rejected).reasonCode)
        assertEquals(CONTROL_CHAR, (del as Rejected).reasonCode)
    }

    @Test
    fun `摘要超长软裁并回传截短标记`() {
        // 红点：未裁到上限、漏附省略号、或误保未截短标记，长度与尾缀断言会红。
        val longExcerpt = "文".repeat(200)
        val result = build(excerpt = longExcerpt) as Constructed
        assertTrue(result.truncated)
        val excerptPart = result.payload.split(QR_PAYLOAD_FIELD_SEPARATOR)[2]
        assertTrue(excerptPart.length <= QR_PAYLOAD_MAX_EXCERPT_CHARS)
        assertTrue(excerptPart.endsWith(QR_PAYLOAD_ELLIPSIS))
        assertEquals(QR_PAYLOAD_MAX_EXCERPT_CHARS, excerptPart.length)
    }

    @Test
    fun `摘要恰好等于上限不截短`() {
        // 红点：边界相等被误裁或误标截断，省略号存在性与截断标志断言会红。
        val exact = "文".repeat(QR_PAYLOAD_MAX_EXCERPT_CHARS)
        val result = build(excerpt = exact) as Constructed
        assertFalse(result.truncated)
        assertFalse(result.payload.contains(QR_PAYLOAD_ELLIPSIS))
        val excerptPart = result.payload.split(QR_PAYLOAD_FIELD_SEPARATOR)[2]
        assertEquals(QR_PAYLOAD_MAX_EXCERPT_CHARS, excerptPart.length)
    }

    @Test
    fun `摘要超长且不允许截短拒绝`() {
        // 红点：禁止截短时仍软裁放行，原因码与超限上下文断言会红。
        val longExcerpt = "文".repeat(130)
        val result = build(excerpt = longExcerpt, allowTruncate = false) as Rejected
        assertEquals(EXCERPT_TOO_LONG_NO_TRUNCATE, result.reasonCode)
        assertEquals(130, result.requested)
        assertEquals(QR_PAYLOAD_MAX_EXCERPT_CHARS, result.limit)
    }

    @Test
    fun `成品总长超上限拒绝`() {
        // 红点：标识 / 标记过长仍放行，原因码与总长上下文断言会红。
        val oversizedTag = "标".repeat(600)
        val result = build(sourceTag = oversizedTag) as Rejected
        assertEquals(PAYLOAD_TOO_LONG, result.reasonCode)
        assertTrue(result.requested > QR_PAYLOAD_MAX_TOTAL_CHARS)
        assertEquals(QR_PAYLOAD_MAX_TOTAL_CHARS, result.limit)
    }

    @Test
    fun `书目标识空白拒绝`() {
        // 红点：空白标识被兜底成默认值，原因码断言会红。
        val result = build(bookIdent = "   ") as Rejected
        assertEquals(BOOK_IDENT_EMPTY, result.reasonCode)
    }

    @Test
    fun `页码负数拒绝`() {
        // 红点：负页码被接受，原因码与请求值断言会红。
        val result = build(position = -1) as Rejected
        assertEquals(POSITION_NEGATIVE, result.reasonCode)
        assertEquals(-1, result.requested)
    }

    @Test
    fun `摘要与来源标记双空落字段全空拒绝`() {
        // 红点：双空被静默拼成只有标识页码的空载荷，原因码断言会红。
        val result = build(excerpt = "", sourceTag = "") as Rejected
        assertEquals(FIELD_ALL_BLANK, result.reasonCode)
    }

    @Test
    fun `全部字段空白先命中标识空闸`() {
        // 红点：闸口顺序颠倒，全空输入落到字段全空而非标识空，原因码断言会红。
        val result = build(bookIdent = "", excerpt = "", sourceTag = "") as Rejected
        assertEquals(BOOK_IDENT_EMPTY, result.reasonCode)
    }

    @Test
    fun `同输入两次构造幂等一致`() {
        // 红点：两次调用结果漂移（遍历序 / 可变状态泄漏），逐字段相等断言会红。
        val first = build()
        val second = build()
        assertEquals(first, second)
    }

    @Test
    fun `事件入口与散参入口同口径`() {
        // 红点：两个入口校验或拼装口径分叉，成品相等断言会红。
        val input = QuoteQrPayloadInput(bookIdent, position, excerpt, sourceTag)
        val viaEvent = QuoteQrPayloadBuilder.build(Build(input, allowTruncate = true))
        val viaPlain = build()
        assertEquals(viaEvent, viaPlain)
    }

    @Test
    fun `转义后长度按成品串重算`() {
        // 红点：长度按转义前原值计，成品长度与上报长度不等，或扩展码元未计入。
        val taintedIdent = "a${QR_PAYLOAD_FIELD_SEPARATOR}b${QR_PAYLOAD_ESCAPE_CHAR}c"
        val result = build(bookIdent = taintedIdent) as Constructed
        assertEquals(result.payload.length, result.length)
        assertTrue(result.length > taintedIdent.length)
    }

    @Test
    fun `页码零为合法下界`() {
        // 红点：0 被误判为负或空，构造分支与页码段断言会红。
        val result = build(position = 0) as Constructed
        assertEquals("0", result.payload.split(QR_PAYLOAD_FIELD_SEPARATOR)[1])
    }

    @Test
    fun `空摘要带来源标记仍可构造`() {
        // 红点：缺摘要被整单拒绝，或空字段被压掉导致字段数不足。
        val result = build(excerpt = "", sourceTag = "章节三") as Constructed
        val parts = result.payload.split(QR_PAYLOAD_FIELD_SEPARATOR)
        assertEquals(4, parts.size)
        assertEquals("", parts[2])
        assertEquals("章节三", parts[3])
    }

    @Test
    fun `大样本抽样两次构造一致且不超上限`() {
        // 红点：随机性输入下出现漂移、超长放行或空集空转；先断言抽到了已构造样本。
        val random = Random(20261202)
        val alphabet = ('a'..'z') + ('A'..'Z') + ('0'..'9') + listOf('文', '学', '君', '子')
        var constructedCount = 0
        repeat(50) {
            val ident = List(random.nextInt(1, 12)) { alphabet[random.nextInt(alphabet.size)] }.joinToString("")
            val page = random.nextInt(0, 50)
            val text = List(random.nextInt(0, 160)) { alphabet[random.nextInt(alphabet.size)] }.joinToString("")
            val tag = List(random.nextInt(0, 20)) { alphabet[random.nextInt(alphabet.size)] }.joinToString("")
            val first = build(bookIdent = ident, position = page, excerpt = text, sourceTag = tag)
            val second = build(bookIdent = ident, position = page, excerpt = text, sourceTag = tag)
            assertEquals(first, second)
            if (first is Constructed) {
                constructedCount += 1
                assertTrue(first.length <= QR_PAYLOAD_MAX_TOTAL_CHARS)
                assertEquals(first.payload.length, first.length)
            }
        }
        assertTrue(constructedCount > 0)
    }
}
