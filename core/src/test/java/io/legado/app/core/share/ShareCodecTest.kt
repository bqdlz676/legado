package io.legado.app.core.share

import io.legado.app.core.share.ShareCodec.DecodeOutcome
import io.legado.app.core.share.ShareCodec.EncodeOutcome
import kotlin.text.Charsets.UTF_8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ShareCodec] 分享参数编解码单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：合法输入往返逐字段相等、URL 安全字符集（不含 + / =）、
 * 校验失败、空串、字符非法、字段缺失、字段多余、书 id 超长（编码闸 + 解析闸各一）、
 * 串超长、负偏移（编码闸 + 畸形记录各一）、旧版本可读、版本过新、确定性、非数字字段、
 * 空书 id、负章序号。每条用例标注「改坏哪条生产规则会让它红」。
 */
class ShareCodecTest {

    /** 夹具书 id：含字母 / 数字 / 连字符，覆盖常规标识形态。 */
    private val bookId = "zhu-001"

    /** 夹具章序号：0 起始非负整数。 */
    private val chapterIndex = 3

    /** 夹具字符偏移：章内非负整数。 */
    private val charOffset = 42

    /** 夹具十进制记录字节；便捷把 ASCII 数字串转成记录值字节。 */
    private fun digits(text: String): ByteArray = text.toByteArray(UTF_8)

    /** 夹具按固定顺序拼成品串：书 id / 章序号 / 偏移 / 版本，走生产件同源拼接与校验。 */
    private fun token(bookId: String, chapter: Int, offset: Int, version: Int): String =
        ShareCodec.encodePayload(ShareCodec.buildPayload(bookId, chapter, offset, version))

    /** 夹具按裸记录列表拼成品串；供非法数值 / 缺字段 / 多字段用例绕过编码闸。 */
    private fun rawToken(records: List<ByteArray>): String =
        ShareCodec.encodePayload(ShareCodec.encodeRecords(records))

    /** 夹具正常四条记录的裸字节列表；畸形用例在此基础上替换 / 增删某条。 */
    private fun normalRecords(version: Int = ShareCodec.CURRENT_VERSION): List<ByteArray> =
        listOf(
            bookId.toByteArray(UTF_8),
            digits(chapterIndex.toString()),
            digits(charOffset.toString()),
            digits(version.toString()),
        )

    /** 合法输入往返：编码后解码逐字段相等，版本为当前版本。改坏字段顺序 / 长度前缀会让它红。 */
    @Test
    fun roundTrip_currentVersion_fieldsEqual() {
        val encoded = ShareCodec.encode(bookId, chapterIndex, charOffset)
        assertTrue(encoded is EncodeOutcome.Encoded)
        encoded as EncodeOutcome.Encoded

        val decoded = ShareCodec.decode(encoded.token)
        assertTrue(decoded is DecodeOutcome.Success.Current)
        decoded as DecodeOutcome.Success.Current
        assertEquals(bookId, decoded.ref.bookId)
        assertEquals(chapterIndex, decoded.ref.chapterIndex)
        assertEquals(charOffset, decoded.ref.charOffset)
        assertEquals(ShareCodec.CURRENT_VERSION, decoded.ref.version)
    }

    /** 中文书 id 往返：UTF-8 字节编码后还原字符逐字相等。改坏字符集转换会让它红。 */
    @Test
    fun roundTrip_chineseBookId_fieldsEqual() {
        val chineseId = "红楼-夢醒-07"
        val encoded = ShareCodec.encode(chineseId, 12, 305)
        assertTrue(encoded is EncodeOutcome.Encoded)
        encoded as EncodeOutcome.Encoded

        val decoded = ShareCodec.decode(encoded.token)
        assertTrue(decoded is DecodeOutcome.Success.Current)
        decoded as DecodeOutcome.Success.Current
        assertEquals(chineseId, decoded.ref.bookId)
        assertEquals(12, decoded.ref.chapterIndex)
        assertEquals(305, decoded.ref.charOffset)
    }

    /** 成品串只含 URL-safe 字符：不含 `+` `/` `=`，其余字符落在 A-Z a-z 0-9 - _ 内。 */
    @Test
    fun token_isUrlSafeCharset() {
        val encoded = ShareCodec.encode(bookId, chapterIndex, charOffset)
        assertTrue(encoded is EncodeOutcome.Encoded)
        encoded as EncodeOutcome.Encoded

        val forbiddenPad = encoded.token.filter { it == '+' || it == '/' || it == '=' }
        assertEquals("", forbiddenPad)

        val illegalChars = encoded.token.filter { ch ->
            !(ch in 'A'..'Z' || ch in 'a'..'z' || ch in '0'..'9' || ch == '-' || ch == '_')
        }
        assertEquals("", illegalChars)
    }

    /** 校验失败：翻转串尾一位 hex，载荷重算校验位与串内不符。改坏 FNV 口径 / 比对会让它红。 */
    @Test
    fun decode_checksumMismatch() {
        val good = token(bookId, chapterIndex, charOffset, ShareCodec.CURRENT_VERSION)
        val last = good.last()
        val flipped = good.substring(0, good.length - 1) + if (last == 'a') 'b' else 'a'

        val decoded = ShareCodec.decode(flipped)
        assertTrue(decoded is DecodeOutcome.Failure.ChecksumMismatch)
        decoded as DecodeOutcome.Failure.ChecksumMismatch
        assertTrue(decoded.reason.contains("校验失败"))
    }

    /** 空串：入参长度 0，落空串态，不产字段、不抛异常。 */
    @Test
    fun decode_emptyInput() {
        val decoded = ShareCodec.decode("")
        assertTrue(decoded is DecodeOutcome.Failure.EmptyInput)
        decoded as DecodeOutcome.Failure.EmptyInput
        assertTrue(decoded.reason.contains("空"))
    }

    /** 字符非法：串内出现标准 Base64 的 `+` 与填充 `=`，均不在 URL-safe 字母表内。 */
    @Test
    fun decode_invalidChar_plusAndEquals() {
        val good = token(bookId, chapterIndex, charOffset, ShareCodec.CURRENT_VERSION)

        val plus = ShareCodec.decode(good + "+")
        assertTrue(plus is DecodeOutcome.Failure.InvalidChar)

        val equals = ShareCodec.decode(good + "=")
        assertTrue(equals is DecodeOutcome.Failure.InvalidChar)
    }

    /** 字段缺失：只拼前三条记录，第四条读不满。截断载荷会让它红。 */
    @Test
    fun decode_missingField() {
        val records = normalRecords().take(3)
        val decoded = ShareCodec.decode(rawToken(records))
        assertTrue(decoded is DecodeOutcome.Failure.MissingField)
        decoded as DecodeOutcome.Failure.MissingField
        assertTrue(decoded.reason.contains("缺失"))
    }

    /** 字段多余：四条记录读完后追加一条残留记录。残留字节判定会让它红。 */
    @Test
    fun decode_extraField() {
        val records = normalRecords() + listOf(digits("X"))
        val decoded = ShareCodec.decode(rawToken(records))
        assertTrue(decoded is DecodeOutcome.Failure.ExtraField)
        decoded as DecodeOutcome.Failure.ExtraField
        assertTrue(decoded.reason.contains("多余"))
    }

    /** 编码闸：65 字符书 id 超长，拒绝编码不出串。上限放开会让它红。 */
    @Test
    fun encode_bookIdTooLong_rejected() {
        val longId = "a".repeat(ShareCodec.MAX_BOOK_ID_LENGTH + 1)
        val encoded = ShareCodec.encode(longId, 0, 0)
        assertTrue(encoded is EncodeOutcome.Rejected)
        encoded as EncodeOutcome.Rejected
        assertTrue(encoded.reason.contains("超过上限"))
    }

    /** 解析闸：拼出 65 字符书 id 的畸形串，解码落书 id 超长态。解析端长度校验缺失会让它红。 */
    @Test
    fun decode_bookIdTooLong() {
        val longId = "a".repeat(ShareCodec.MAX_BOOK_ID_LENGTH + 1)
        val records = listOf(
            longId.toByteArray(UTF_8),
            digits("0"),
            digits("0"),
            digits(ShareCodec.CURRENT_VERSION.toString()),
        )
        val decoded = ShareCodec.decode(rawToken(records))
        assertTrue(decoded is DecodeOutcome.Failure.BookIdTooLong)
        decoded as DecodeOutcome.Failure.BookIdTooLong
        assertTrue(decoded.reason.contains("超过上限"))
    }

    /** 串超长：合法串后补 `-` 拉到 513 字符，先命中串长闸。总长闸缺失会让它红。 */
    @Test
    fun decode_tokenTooLong() {
        val good = token(bookId, chapterIndex, charOffset, ShareCodec.CURRENT_VERSION)
        val padded = good + "-".repeat(ShareCodec.MAX_TOKEN_LENGTH + 1 - good.length)
        assertTrue(padded.length > ShareCodec.MAX_TOKEN_LENGTH)

        val decoded = ShareCodec.decode(padded)
        assertTrue(decoded is DecodeOutcome.Failure.TokenTooLong)
        decoded as DecodeOutcome.Failure.TokenTooLong
        assertTrue(decoded.reason.contains("超过上限"))
    }

    /** 编码闸：负字符偏移拒绝编码。负数放行会让它红。 */
    @Test
    fun encode_negativeOffset_rejected() {
        val encoded = ShareCodec.encode(bookId, 0, -1)
        assertTrue(encoded is EncodeOutcome.Rejected)
        encoded as EncodeOutcome.Rejected
        assertTrue(encoded.reason.contains("负数"))
    }

    /** 旧版本可读：版本 0 低于当前版本，字段照常还原并标 Legacy。低版本拒收会让它红。 */
    @Test
    fun decode_legacyVersion_fieldsEqual() {
        val decoded = ShareCodec.decode(token(bookId, 2, 9, version = 0))
        assertTrue(decoded is DecodeOutcome.Success.Legacy)
        decoded as DecodeOutcome.Success.Legacy
        assertEquals(bookId, decoded.ref.bookId)
        assertEquals(2, decoded.ref.chapterIndex)
        assertEquals(9, decoded.ref.charOffset)
        assertEquals(0, decoded.ref.version)
    }

    /** 版本过新：版本 99 高于当前版本，拒收。高版本放行会让它红。 */
    @Test
    fun decode_versionTooNew() {
        val decoded = ShareCodec.decode(token(bookId, 2, 9, version = 99))
        assertTrue(decoded is DecodeOutcome.Failure.VersionTooNew)
        decoded as DecodeOutcome.Failure.VersionTooNew
        assertTrue(decoded.reason.contains("版本过新"))
    }

    /** 确定性：同入参两次编码串逐字符相等，两次解码结论逐字段相等。随机化 / 读时钟会让它红。 */
    @Test
    fun encode_decode_deterministic() {
        val first = ShareCodec.encode(bookId, chapterIndex, charOffset)
        val second = ShareCodec.encode(bookId, chapterIndex, charOffset)
        assertTrue(first is EncodeOutcome.Encoded)
        assertTrue(second is EncodeOutcome.Encoded)
        first as EncodeOutcome.Encoded
        second as EncodeOutcome.Encoded
        assertEquals(first.token, second.token)

        val firstOut = ShareCodec.decode(first.token)
        val secondOut = ShareCodec.decode(second.token)
        assertTrue(firstOut is DecodeOutcome.Success.Current)
        assertTrue(secondOut is DecodeOutcome.Success.Current)
        firstOut as DecodeOutcome.Success.Current
        secondOut as DecodeOutcome.Success.Current
        assertEquals(firstOut.ref, secondOut.ref)
    }

    /** 字段非法：章序号记录为非数字字符 `x`，落字段非法态。数值解析放行非数字会让它红。 */
    @Test
    fun decode_invalidField_nonDigitChapter() {
        val records = listOf(
            bookId.toByteArray(UTF_8),
            digits("x"),
            digits(charOffset.toString()),
            digits(ShareCodec.CURRENT_VERSION.toString()),
        )
        val decoded = ShareCodec.decode(rawToken(records))
        assertTrue(decoded is DecodeOutcome.Failure.InvalidField)
        decoded as DecodeOutcome.Failure.InvalidField
        assertTrue(decoded.reason.contains("章序号"))
    }

    /** 字段非法：偏移记录带负号 `-1`，落字段非法态。负号放行会让它红。 */
    @Test
    fun decode_invalidField_negativeOffsetRecord() {
        val records = listOf(
            bookId.toByteArray(UTF_8),
            digits(chapterIndex.toString()),
            digits("-1"),
            digits(ShareCodec.CURRENT_VERSION.toString()),
        )
        val decoded = ShareCodec.decode(rawToken(records))
        assertTrue(decoded is DecodeOutcome.Failure.InvalidField)
        decoded as DecodeOutcome.Failure.InvalidField
        assertTrue(decoded.reason.contains("字符偏移"))
    }

    /** 编码闸：空书 id 拒绝编码。空标识放行会让它红。 */
    @Test
    fun encode_emptyBookId_rejected() {
        val encoded = ShareCodec.encode("", 0, 0)
        assertTrue(encoded is EncodeOutcome.Rejected)
        encoded as EncodeOutcome.Rejected
        assertTrue(encoded.reason.contains("空"))
    }

    /** 编码闸：负章序号拒绝编码。负数放行会让它红。 */
    @Test
    fun encode_negativeChapter_rejected() {
        val encoded = ShareCodec.encode(bookId, -1, 0)
        assertTrue(encoded is EncodeOutcome.Rejected)
        encoded as EncodeOutcome.Rejected
        assertTrue(encoded.reason.contains("负数"))
    }
}
