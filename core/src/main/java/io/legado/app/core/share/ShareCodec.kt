package io.legado.app.core.share

import kotlin.text.Charsets.UTF_8
import io.legado.app.core.share.ShareCodec.DecodeOutcome.BookIdTooLong
import io.legado.app.core.share.ShareCodec.DecodeOutcome.ChecksumMismatch
import io.legado.app.core.share.ShareCodec.DecodeOutcome.EmptyInput
import io.legado.app.core.share.ShareCodec.DecodeOutcome.ExtraField
import io.legado.app.core.share.ShareCodec.DecodeOutcome.InvalidChar
import io.legado.app.core.share.ShareCodec.DecodeOutcome.InvalidField
import io.legado.app.core.share.ShareCodec.DecodeOutcome.MissingField
import io.legado.app.core.share.ShareCodec.DecodeOutcome.TokenTooLong
import io.legado.app.core.share.ShareCodec.DecodeOutcome.VersionTooNew

/**
 * 分享参数编解码（纯 JVM 内核，零平台依赖）。
 *
 * 为什么归 core：把「书标识 + 章定位 + 阅读位置 + 版本」压成一条 URL 安全的紧凑串、
 * 并能无损解析回来，是不碰网络、不碰 UI 的纯规则，可在纯 JVM 下单测；本件不持有
 * `Paint`、不读时钟、不读全局状态，不 import `android.*`、`androidx.*` 与
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 * 网络传输、二维码生成 / 扫码、分享面板归接线层，本件只出串与封闭解析结论。
 *
 * 〔协议口径冻结〕
 * - 字段固定顺序（记录在 [FIELD_ORDER]，改动顺序即历史串全部不可回读，禁调）：
 *   1. 书 id（UTF-8 字节）；2. 章序号（十进制 ASCII）；3. 字符偏移（十进制 ASCII）；
 *   4. 版本号（十进制 ASCII）。
 * - 每条记录 = 1 字节长度前缀 + 对应字节值；四条记录顺序拼接成载荷字节串。
 * - 载荷做自实现 URL-safe Base64（字母表 `+`→`-`、`/`→`_`、去掉 `=` 填充），
 *   末尾追加 2 位校验位：对载荷做自实现 FNV-1a 32 位哈希，取低 8 位转小写十六进制。
 * - 长度上限集中在此件：书 id ≤ [MAX_BOOK_ID_LENGTH] 字符；整串 ≤ [MAX_TOKEN_LENGTH] 字符。
 * - 版本口径：当前版本 [CURRENT_VERSION]；低版本串可读并标 [DecodeOutcome.Success.Legacy]，
 *   高版本串拒收为 [DecodeOutcome.VersionTooNew]。
 * - 任何残缺 / 非法输入一律落封闭 [DecodeOutcome.Failure] 分支，禁 `null`、禁静默降级、
 *   禁空白态；失败原因可读，供接线层直接展示或回源核对。
 */
object ShareCodec {

    /**
     * 当前协议版本号。
     *
     * 依据：版本号是载荷第 4 条记录；解析时与本值比较决定 Current / Legacy / VersionTooNew。
     * 协议发生不兼容演进时递增本值，旧版本串仍按 Legacy 可读。
     */
    const val CURRENT_VERSION: Int = 1

    /**
     * 书 id 字符数上限（含本值为可编）。
     *
     * 依据：书 id 来自接线层稳定标识，正常为短串；超过 64 字符视为畸形或拼接污染，
     * 整体拒绝，防超长记录撑爆 1 字节长度前缀与整串长度闸。阈值集中此处，调参只改这一处。
     */
    const val MAX_BOOK_ID_LENGTH: Int = 64

    /**
     * 分享串总长上限（字符数，含末尾 2 位校验位）。
     *
     * 依据：分享串会进链接 / 口令 / 二维码，过长既不利于传播也放大解析段扫描成本；
     * 超过上限整版拒收交接线层裁剪或报错，本件不在内部做截断降级。
     */
    const val MAX_TOKEN_LENGTH: Int = 512

    /** 字段固定顺序表：名称 + 语义；解析与编码都按此表下标取记录，禁散落顺序魔法数。 */
    private val FIELD_ORDER: List<String> = listOf("bookId", "chapterIndex", "charOffset", "version")

    /** 校验位宽度（十六进制字符数）：低 8 位 = 1 字节 = 2 个 hex 字符，补零到固定宽度。 */
    private const val CHECKSUM_HEX_WIDTH: Int = 2

    /** FNV-1a 32 位初始偏移基线（FNV 规范常数；改动即历史串全部不可校验，禁调）。 */
    private const val FNV_OFFSET_BASIS: Long = 2166136261L

    /** FNV-1a 32 位质数（FNV 规范常数；改动即校验口径漂移，禁调）。 */
    private const val FNV_PRIME: Long = 16777619L

    /** 32 位掩码：FNV 乘 / 异或按低 32 位回绕，与无符号 32 位结果逐位一致。 */
    private const val MASK_32: Long = 0xFFFFFFFFL

    /** 单条记录长度前缀位宽：1 字节无符号；书 id 64 字符按 UTF-8 最多 192 字节，不溢出。 */
    private const val LENGTH_PREFIX_BYTES: Int = 1

    /** Base64URL 字母表：标准 Base64 的 `+` 换 `-`、`/` 换 `_`，无 `=` 填充。 */
    private const val BASE64URL_ALPHABET: String =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    /** 反查表：字符码点 → 6bit 值；-1 表示不在 URL-safe 字母表内。 */
    private val base64UrlReverse: IntArray = IntArray(256) { -1 }.also { table ->
        for (i in BASE64URL_ALPHABET.indices) {
            table[BASE64URL_ALPHABET[i].code] = i
        }
    }

    /**
     * 分享定位点（不可变纯数据；编码函数只读它，不就地改字段）。
     *
     * @param bookId 书标识；长度 ≤ [MAX_BOOK_ID_LENGTH]，空串由编码闸按畸形拒绝。
     * @param chapterIndex 章序号（0 起始）；负数落字段非法态。
     * @param charOffset 章内字符偏移（0 起始）；负数落字段非法态。
     * @param version 协议版本；编码时一律盖写 [CURRENT_VERSION]，解析结果回带串内版本。
     */
    data class ShareRef(
        val bookId: String,
        val chapterIndex: Int,
        val charOffset: Int,
        val version: Int,
    )

    /**
     * 编码封闭结果：成功出串，或入参不合规给可读原因；不抛异常、不返回 `null`。
     */
    sealed class EncodeOutcome {

        /** 编码成功：[token] 为 URL-safe 紧凑串，可直接进链接 / 口令 / 二维码。 */
        data class Encoded(val token: String) : EncodeOutcome()

        /** 入参不合规：[reason] 说明哪条字段越界，接线层据此提示用户。 */
        data class Rejected(val reason: String) : EncodeOutcome()
    }

    /**
     * 解码封闭结果：成功两态（当前版本 / 旧版本）加九类失败态，穷尽无遗漏。
     *
     * 为什么 sealed：边界不写进类型就一定会漏成 `null` 或静默降级；接线层按分支穷尽处理。
     */
    sealed class DecodeOutcome {

        /** 解析成功：载荷四条记录逐字段还原为 [ref]。 */
        sealed class Success : DecodeOutcome() {

            /** 还原出的定位点；版本号回带串内原值。 */
            abstract val ref: ShareRef

            /** 当前版本：串内版本号等于 [CURRENT_VERSION]。 */
            data class Current(override val ref: ShareRef) : Success()

            /** 旧版本可读：串内版本号低于 [CURRENT_VERSION]，字段照常还原，提示接线层做兼容。 */
            data class Legacy(override val ref: ShareRef) : Success()
        }

        /** 解析失败：每条分支带可读 [reason]，不抛异常、不静默降级。 */
        sealed class Failure : DecodeOutcome() {

            /** 失败原因：指明命中哪道闸、实际值与上限 / 期望值，供展示与回源核对。 */
            abstract val reason: String
        }

        /** 空串：入参长度为 0，无任何载荷可解析。 */
        data class EmptyInput(override val reason: String) : Failure()

        /** 字符非法：串内出现 URL-safe Base64 字母表之外的字符（含 `+` `/` `=` 空白）。 */
        data class InvalidChar(override val reason: String) : Failure()

        /** 校验失败：载荷重算 FNV-1a 低 8 位与串尾 2 位 hex 不符，串被改写或拼接污染。 */
        data class ChecksumMismatch(override val reason: String) : Failure()

        /** 字段缺失：载荷按长度前缀读不满四条记录之一，串被截断。 */
        data class MissingField(override val reason: String) : Failure()

        /** 字段多余：四条记录读完后载荷仍有残留字节，串被追加污染。 */
        data class ExtraField(override val reason: String) : Failure()

        /** 书 id 超长：还原出的书 id 字符数 > [MAX_BOOK_ID_LENGTH]。 */
        data class BookIdTooLong(override val reason: String) : Failure()

        /** 串超长：整串字符数 > [MAX_TOKEN_LENGTH]。 */
        data class TokenTooLong(override val reason: String) : Failure()

        /** 字段非法：数值记录非十进制非负整数（含负号、空值、非数字、溢出）。 */
        data class InvalidField(override val reason: String) : Failure()

        /** 版本过新：串内版本号高于 [CURRENT_VERSION]，本版内核无法解析，拒收。 */
        data class VersionTooNew(override val reason: String) : Failure()
    }

    /**
     * 把定位点编成 URL-safe 紧凑串。
     *
     * 纯函数、确定性：同一入参两次调用结果逐字符一致；不读网络、不读写存储、不改入参。
     * 编码前先过入参闸：书 id 非空且 ≤ [MAX_BOOK_ID_LENGTH]，章序号 / 偏移非负；
     * 任一不满足落 [EncodeOutcome.Rejected]，不产串。
     *
     * @param bookId 书标识。
     * @param chapterIndex 章序号（0 起始，非负）。
     * @param charOffset 章内字符偏移（0 起始，非负）。
     */
    fun encode(bookId: String, chapterIndex: Int, charOffset: Int): EncodeOutcome {
        if (bookId.isEmpty()) {
            return EncodeOutcome.Rejected("书 id 为空，无可编码标识")
        }
        if (bookId.length > MAX_BOOK_ID_LENGTH) {
            return EncodeOutcome.Rejected(
                "书 id 长度 ${bookId.length} 超过上限 $MAX_BOOK_ID_LENGTH，拒绝编码",
            )
        }
        if (chapterIndex < 0) {
            return EncodeOutcome.Rejected("章序号 $chapterIndex 为负数，拒绝编码")
        }
        if (charOffset < 0) {
            return EncodeOutcome.Rejected("字符偏移 $charOffset 为负数，拒绝编码")
        }
        val payload = buildPayload(bookId, chapterIndex, charOffset, CURRENT_VERSION)
        return EncodeOutcome.Encoded(encodePayload(payload))
    }

    /**
     * 把分享串解析回定位点；任何不合规输入都落封闭失败分支，不抛异常。
     *
     * 校验顺序（前置闸在前，任一闸命中即返回，不继续往下解析）：
     * 空串 → 串超长 → 字符非法 → 校验位宽度 → Base64URL 还原 → 校验位比对 →
     * 记录逐条解析 → 数值合法性 → 书 id 长度 → 版本新旧。
     * 纯函数、确定性：同一入参两次调用结论逐字段一致。
     */
    fun decode(token: String): DecodeOutcome {
        if (token.isEmpty()) {
            return DecodeOutcome.EmptyInput("分享串为空，无可解析字段")
        }
        if (token.length > MAX_TOKEN_LENGTH) {
            return DecodeOutcome.TokenTooLong(
                "分享串长 ${token.length} 超过上限 $MAX_TOKEN_LENGTH，拒绝解析",
            )
        }
        if (token.any { !isBase64UrlChar(it) }) {
            return DecodeOutcome.InvalidChar(
                "串内含 URL-safe Base64 字母表之外的字符（允许 A-Z a-z 0-9 - _，不含 + / =）",
            )
        }
        if (token.length < CHECKSUM_HEX_WIDTH) {
            return DecodeOutcome.MissingField(
                "分享串短于校验位宽度 $CHECKSUM_HEX_WIDTH，载荷与校验位缺失",
            )
        }

        val body = token.substring(0, token.length - CHECKSUM_HEX_WIDTH)
        val wantChecksum = token.substring(token.length - CHECKSUM_HEX_WIDTH)
        val payload = base64UrlDecode(body)
            ?: return DecodeOutcome.InvalidChar(
                "Base64URL 载荷无法还原（分组长度非法或位值越界）",
            )

        val gotChecksum = checksumHex(payload)
        if (!gotChecksum.equals(wantChecksum, ignoreCase = true)) {
            return DecodeOutcome.ChecksumMismatch(
                "校验失败：载荷重算 $gotChecksum，串内 $wantChecksum",
            )
        }

        val records = parseRecords(payload)
            ?: return DecodeOutcome.MissingField(
                "载荷按长度前缀读不满 ${FIELD_ORDER.size} 条记录，字段缺失",
            )
        if (records.extra) {
            return DecodeOutcome.ExtraField(
                "四条记录读完后载荷仍有 ${records.remainingBytes} 字节残留，字段多余",
            )
        }

        val bookId = records.values[0].toString(UTF_8)
        val chapterIndex = parseNonNegativeInt(records.values[1])
            ?: return DecodeOutcome.InvalidField(
                "章序号记录非法：\"${records.values[1].toString(UTF_8)}\" 非十进制非负整数",
            )
        val charOffset = parseNonNegativeInt(records.values[2])
            ?: return DecodeOutcome.InvalidField(
                "字符偏移记录非法：\"${records.values[2].toString(UTF_8)}\" 非十进制非负整数",
            )
        val version = parseNonNegativeInt(records.values[3])
            ?: return DecodeOutcome.InvalidField(
                "版本号记录非法：\"${records.values[3].toString(UTF_8)}\" 非十进制非负整数",
            )

        if (bookId.length > MAX_BOOK_ID_LENGTH) {
            return DecodeOutcome.BookIdTooLong(
                "书 id 长度 ${bookId.length} 超过上限 $MAX_BOOK_ID_LENGTH",
            )
        }

        val ref = ShareRef(bookId, chapterIndex, charOffset, version)
        return when {
            version > CURRENT_VERSION -> DecodeOutcome.VersionTooNew(
                "版本过新：串内版本 $version 高于当前版本 $CURRENT_VERSION，本版内核拒收",
            )
            version < CURRENT_VERSION -> DecodeOutcome.Success.Legacy(ref)
            else -> DecodeOutcome.Success.Current(ref)
        }
    }

    /**
     * 按固定顺序拼载荷：每条记录 = 1 字节长度前缀 + 值字节；internal 供单测构造定制版本 / 畸形载荷。
     *
     * 为什么 internal 暴露：旧版本、版本过新、字段多余等边界用例需要绕过编码闸直接拼载荷，
     * 顺序与长度前缀口径必须与生产路径同源，不能在测试里另写一套拼接规则。
     */
    internal fun buildPayload(
        bookId: String,
        chapterIndex: Int,
        charOffset: Int,
        version: Int,
    ): ByteArray = encodeRecords(
        listOf(
            bookId.toByteArray(UTF_8),
            chapterIndex.toString().toByteArray(UTF_8),
            charOffset.toString().toByteArray(UTF_8),
            version.toString().toByteArray(UTF_8),
        ),
    )

    /**
     * 记录列表 → 载荷字节串：每条记录 = 1 字节长度前缀 + 值字节；internal 供单测拼畸形记录。
     *
     * 为什么抽出：非法数值 / 字段多余 / 字段缺失等用例需要绕过编码闸直接组记录，
     * 长度前缀口径必须与生产路径同源，不能在测试里另写一套拼接规则。
     */
    internal fun encodeRecords(records: List<ByteArray>): ByteArray {
        val total = records.sumOf { LENGTH_PREFIX_BYTES + it.size }
        val out = ByteArray(total)
        var cursor = 0
        for (record in records) {
            out[cursor] = record.size.toByte()
            cursor += LENGTH_PREFIX_BYTES
            record.copyInto(out, cursor)
            cursor += record.size
        }
        return out
    }

    /**
     * 载荷 → Base64URL 串 + 2 位校验位；internal 供单测拼定制载荷后的成品串。
     */
    internal fun encodePayload(payload: ByteArray): String =
        base64UrlEncode(payload) + checksumHex(payload)

    /** 字符是否落在 URL-safe Base64 字母表内；`+` `/` `=` 空白等一律判非法。 */
    private fun isBase64UrlChar(ch: Char): Boolean =
        ch.code < base64UrlReverse.size && base64UrlReverse[ch.code] >= 0

    /** 自实现 Base64URL 编码：无 `=` 填充，`+`→`-`、`/`→`_`；不依赖平台 Base64。 */
    private fun base64UrlEncode(bytes: ByteArray): String {
        val out = StringBuilder()
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else -1
            val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else -1
            out.append(BASE64URL_ALPHABET[b0 ushr 2])
            out.append(BASE64URL_ALPHABET[((b0 and 0x03) shl 4) or (if (b1 >= 0) b1 ushr 4 else 0)])
            if (b1 >= 0) {
                out.append(BASE64URL_ALPHABET[((b1 and 0x0F) shl 2) or (if (b2 >= 0) b2 ushr 6 else 0)])
            }
            if (b2 >= 0) {
                out.append(BASE64URL_ALPHABET[b2 and 0x3F])
            }
            i += 3
        }
        return out.toString()
    }

    /**
     * 自实现 Base64URL 解码；分组长度非法（余 1）或位值越界返 `null`，由调用方落字符非法态。
     * 不依赖平台 Base64，保证跨实现 / 跨版本口径一致。
     */
    private fun base64UrlDecode(input: String): ByteArray? {
        if (input.length % 4 == 1) return null
        val sextets = ArrayList<Int>(input.length)
        for (ch in input) {
            val value = if (ch.code < base64UrlReverse.size) base64UrlReverse[ch.code] else -1
            if (value < 0) return null
            sextets.add(value)
        }
        val out = ArrayList<ByteArray>()
        var size = 0
        var i = 0
        while (i < sextets.size) {
            val s0 = sextets[i]
            val s1 = sextets[i + 1]
            val s2 = if (i + 2 < sextets.size) sextets[i + 2] else -1
            val s3 = if (i + 3 < sextets.size) sextets[i + 3] else -1
            val block = ByteArray(3)
            block[0] = ((s0 shl 2) or (s1 ushr 4)).toByte()
            size++
            if (s2 >= 0) {
                block[1] = if (s3 >= 0) {
                    // 三段完整组：b1 高半取 s1 低半 << 4，低半取 s2 >> 2。
                    (((s1 and 0x0F) shl 4) or (s2 ushr 2)).toByte()
                } else {
                    // 两段尾组：s2 整段承载 b1 低半，b1 = s1 低半 << 4 | s2 >> 2。
                    (((s1 and 0x0F) shl 4) or (s2 ushr 2)).toByte()
                }
                size++
            }
            if (s3 >= 0) {
                block[2] = (((s2 and 0x03) shl 6) or s3).toByte()
                size++
            }
            out.add(block)
            i += 4
        }
        val result = ByteArray(size)
        var cursor = 0
        for (block in out) {
            val take = minOf(block.size, size - cursor)
            block.copyInto(result, cursor, 0, take)
            cursor += take
        }
        return result
    }

    /**
     * 校验位：FNV-1a 32 位逐字节异或乘质数，取低 8 位转 2 位小写十六进制。
     * 自实现以保证跨平台 / 跨版本稳定，不用平台 `hashCode`。
     */
    private fun checksumHex(payload: ByteArray): String {
        var hash = FNV_OFFSET_BASIS
        for (byte in payload) {
            hash = (hash xor (byte.toLong() and 0xFFL)) * FNV_PRIME
            hash = hash and MASK_32
        }
        return (hash and 0xFFL).toString(16).padStart(CHECKSUM_HEX_WIDTH, '0').lowercase()
    }

    /** 记录解析结果：四条记录字节值 + 是否有残留字节 + 残留字节数。 */
    private class ParsedRecords(
        val values: List<ByteArray>,
        val extra: Boolean,
        val remainingBytes: Int,
    )

    /**
     * 逐记录读「长度前缀 + 值」；读不满四条返 `null`（字段缺失）；读完有余数标记字段多余。
     * 长度前缀为 1 字节无符号，越界读取即截断，不抛异常。
     */
    private fun parseRecords(payload: ByteArray): ParsedRecords? {
        val values = ArrayList<ByteArray>(FIELD_ORDER.size)
        var cursor = 0
        for (index in 0 until FIELD_ORDER.size) {
            if (cursor + LENGTH_PREFIX_BYTES > payload.size) return null
            val length = payload[cursor].toInt() and 0xFF
            cursor += LENGTH_PREFIX_BYTES
            if (cursor + length > payload.size) return null
            values.add(payload.copyOfRange(cursor, cursor + length))
            cursor += length
        }
        val remaining = payload.size - cursor
        return ParsedRecords(values = values, extra = remaining > 0, remainingBytes = remaining)
    }

    /**
     * 十进制非负整数解析：必须全为数字、非空、可装下 Int；负号 / 空值 / 非数字 / 溢出返 `null`。
     * 为什么不收紧前导零：前导零不影响数值语义，兼容旧版本串的朴素编码；负偏移等非法值在此拦下。
     */
    private fun parseNonNegativeInt(bytes: ByteArray): Int? {
        val text = bytes.toString(UTF_8)
        if (text.isEmpty()) return null
        if (!text.all { it.isDigit() }) return null
        return text.toIntOrNull()?.takeIf { it >= 0 }
    }
}
