package io.legado.app.core.charset

import kotlin.text.Charsets.UTF_8

/**
 * 导入文件「编码探测与乱码判定」内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：书导入时「头部字节是什么编码、直接解码会不会出乱码、该先试哪套本地
 * 编码」是纯字节规则，不碰文件 IO、不读时钟、不读网络，可在纯 JVM 下单测；本件不依赖
 * 平台包、不反向依赖视觉层（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。文件
 * 读取、正文回写归接线层，本件只吃字节数组与可选全长，出封闭 [CharsetVerdict] 结论。
 *
 * 〔口径冻结〕
 * - 输入只收文件头部字节（建议前 N KB，N 由调用方给）+ 可选全长；本件不打开文件、
 *   不截断输入、不抛异常，任何残缺输入都落封闭分支。
 * - 候选三件套：编码名 + 置信度（0f..1f）+ 依据码 [EvidenceCode]；不许只给一个编码名。
 * - 判定顺序固定：BOM > 严格 UTF-8 > GB18030 > GBK > 无 BOM UTF-16；候选并列时按此
 *   固定优先序排序，同输入两次调用结果一致，不引入任何随机源。
 * - UTF-8 逐字节严格校验：拒绝过长编码（C0/C1、E0 起头低位过浅、F0 起头低位过浅）、
 *   代理区码点（ED 起头 80..9F）、超范围码点（F4 起头 90 以上）、游离续字节；末尾
 *   停在多字节字符中间记 [EvidenceCode.TRUNCATED_MULTIBYTE]，不判非法。
 * - GB18030/GBK 用可回源的双字节 / 四字节区间命中计数打分，不只说「试解码」。
 * - U+FFFD 计数与占比、控制字符占比、ASCII 占比单独进结果，作为乱码风险证据。
 */
object CharsetDetector {

    /** 短样本下限（字节）：低于此值区间命中样本量不足，置信度封顶并附 SHORT_SAMPLE 信号。兜底阈值。 */
    const val SHORT_SAMPLE_BYTES: Int = 64

    /** 头部扫描字节上限：超限部分由调用方截断后传入，本件只扫前这么多字节，防大头部拖垮扫描。兜底取值。 */
    const val MAX_HEAD_BYTES: Int = 100_000

    /** 控制字符占比达到本值即判二进制 / 污染内容（剔除制表 / 换行 / 回车）。兜底阈值。 */
    const val HIGH_CONTROL_RATIO: Float = 0.30f

    /** ASCII 占比达到本值视为纯 ASCII 文本，UTF-8 候选置信度取高档。 */
    const val HIGH_ASCII_RATIO: Float = 0.90f

    /** 无 BOM UTF-16 判定：单一奇偶位上的零字节占比达到本值即出 UTF-16 候选。 */
    const val UTF16_ZERO_RATIO: Float = 0.30f

    /** U+FFFD 占比达到本值即附 HIGH_FFFD_RATIO 乱码信号。兜底阈值。 */
    const val HIGH_FFFD_RATIO: Float = 0.10f

    /** 非 ASCII 占比达到本值才附 LOW_ASCII 信号，视为本地多字节编码倾向。 */
    private const val LOW_ASCII_RATIO: Float = 0.30f

    /** 候选固定优先序：同分时小者靠前；非法 UTF-8 垫底，不许压过本地编码候选。 */
    private fun precedence(evidence: EvidenceCode): Int = when (evidence) {
        EvidenceCode.BOM_UTF8, EvidenceCode.BOM_UTF16_LE, EvidenceCode.BOM_UTF16_BE -> 0
        EvidenceCode.VALID_UTF8 -> 1
        EvidenceCode.GB18030_FOUR_BYTE, EvidenceCode.GB18030_RANGE_HIT -> 2
        EvidenceCode.GBK_RANGE_HIT -> 3
        EvidenceCode.UTF16_ZERO_PATTERN -> 4
        EvidenceCode.INVALID_UTF8 -> 5
        else -> 6
    }

    /**
     * 探测入口：吃头部字节 + 可选全长，出封闭判定结论。
     *
     * @param head 文件头部字节；空数组落 [CharsetVerdict.EmptyInput]，不抛异常。
     * @param fullLength 文件全长（字节）；缺省表示调用方未提供，结论原样回传不兜底猜测。
     */
    fun detect(head: ByteArray, fullLength: Long? = null): CharsetVerdict {
        if (head.isEmpty()) {
            return CharsetVerdict.EmptyInput(
                VerdictFields(
                    candidates = emptyList(),
                    garbled = false,
                    fffdCount = 0,
                    fffdRatio = 0f,
                    controlRatio = 0f,
                    asciiRatio = 0f,
                    signals = setOf(EvidenceCode.EMPTY_INPUT),
                    action = DecodeAction.REJECT,
                    headTruncated = false,
                    fullLength = fullLength,
                ),
            )
        }

        val scanLength = minOf(head.size, MAX_HEAD_BYTES)
        val bom = detectBom(head)
        val scanStart = bom.bytesConsumed

        val utf8 = scanUtf8(head, scanStart, scanLength)
        val fffdCount = countReplacementChars(head, scanLength)
        val controlCount = countControlChars(head, scanLength)
        val zeroPattern = detectUtf16ZeroPattern(head, scanLength)
        val (gbkPairs, gb18030Four) = scanDoubleByte(head, scanLength)

        val total = scanLength.toFloat()
        val asciiRatio = utf8.asciiCount / total
        val controlRatio = controlCount / total
        val fffdRatio = if (scanLength == 0) 0f else fffdCount / total

        val signals = mutableSetOf<EvidenceCode>()
        if (scanLength < SHORT_SAMPLE_BYTES) signals += EvidenceCode.SHORT_SAMPLE
        if (utf8.truncated) signals += EvidenceCode.TRUNCATED_MULTIBYTE
        if (fffdRatio >= HIGH_FFFD_RATIO) signals += EvidenceCode.HIGH_FFFD_RATIO
        if (1f - asciiRatio >= LOW_ASCII_RATIO) signals += EvidenceCode.LOW_ASCII

        // 二进制：控制字符占比压倒一切区间命中，直接拒收；零字节模式命中时不被二进制度压制
        // （UTF-16 LE/BE 的 ASCII 流夹 0x00，属合法编码候选而非二进制占优）。
        if (controlRatio >= HIGH_CONTROL_RATIO && gbkPairs == 0 && gb18030Four == 0 &&
            zeroPattern == null
        ) {
            return CharsetVerdict.BinaryContent(
                VerdictFields(
                    candidates = listOf(
                        CharsetCandidate("BINARY", 0.90f, EvidenceCode.CONTROL_CHAR_DOMINANCE),
                    ),
                    garbled = true,
                    fffdCount = fffdCount,
                    fffdRatio = fffdRatio,
                    controlRatio = controlRatio,
                    asciiRatio = asciiRatio,
                    signals = signals,
                    action = DecodeAction.REJECT,
                    headTruncated = utf8.truncated,
                    fullLength = fullLength,
                ),
            )
        }

        val candidates = mutableListOf<CharsetCandidate>()
        if (bom.evidence != null) {
            candidates += CharsetCandidate(bom.charsetName, 1.00f, bom.evidence)
        }
        if (utf8.valid) {
            val confidence = if (asciiRatio >= HIGH_ASCII_RATIO) 0.98f else 0.90f
            candidates += CharsetCandidate("UTF-8", confidence, EvidenceCode.VALID_UTF8)
        }
        when {
            gb18030Four > 0 -> candidates +=
                CharsetCandidate("GB18030", 0.85f, EvidenceCode.GB18030_FOUR_BYTE)
            gbkPairs > 0 -> candidates +=
                CharsetCandidate("GB18030", 0.70f, EvidenceCode.GB18030_RANGE_HIT)
        }
        if (gbkPairs > 0 && gb18030Four == 0) {
            candidates += CharsetCandidate("GBK", 0.55f, EvidenceCode.GBK_RANGE_HIT)
        }
        zeroPattern?.let { (name, confidence) ->
            candidates += CharsetCandidate(name, confidence, EvidenceCode.UTF16_ZERO_PATTERN)
        }
        if (!utf8.valid) {
            candidates += CharsetCandidate("UTF-8", 0.15f, EvidenceCode.INVALID_UTF8)
        }

        val sorted = candidates.sortedWith(
            compareBy({ precedence(it.evidence) }, { -it.confidence }),
        )

        val top = sorted.firstOrNull()
        val utf8InvalidNoAlternative = !utf8.valid && gbkPairs == 0 && gb18030Four == 0 &&
            zeroPattern == null
        val garbled = top?.evidence in setOf(
            EvidenceCode.INVALID_UTF8,
            EvidenceCode.CONTROL_CHAR_DOMINANCE,
        ) || utf8InvalidNoAlternative

        val action = when {
            bom.evidence != null -> DecodeAction.USE_DIRECTLY
            // 短样本打分样本量不足：即便 UTF-8 合法也降级为按候选重试，交接线层取更长头部复核。
            utf8.valid && scanLength >= SHORT_SAMPLE_BYTES -> DecodeAction.USE_DIRECTLY
            gbkPairs > 0 || gb18030Four > 0 || zeroPattern != null -> DecodeAction.TRY_CANDIDATE
            scanLength < SHORT_SAMPLE_BYTES -> DecodeAction.TRY_CANDIDATE
            else -> DecodeAction.REJECT
        }

        return CharsetVerdict.Detected(
            VerdictFields(
                candidates = sorted,
                garbled = garbled,
                fffdCount = fffdCount,
                fffdRatio = fffdRatio,
                controlRatio = controlRatio,
                asciiRatio = asciiRatio,
                signals = signals,
                action = action,
                headTruncated = utf8.truncated,
                fullLength = fullLength,
            ),
        )
    }

    /** BOM 识别结果：命中时回编码名、依据码与已消费字节数；未命中为零消费。 */
    private data class BomHit(
        val evidence: EvidenceCode?,
        val charsetName: String,
        val bytesConsumed: Int,
    )

    private fun detectBom(bytes: ByteArray): BomHit {
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return BomHit(EvidenceCode.BOM_UTF8, "UTF-8", 3)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return BomHit(EvidenceCode.BOM_UTF16_LE, "UTF-16LE", 2)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return BomHit(EvidenceCode.BOM_UTF16_BE, "UTF-16BE", 2)
        }
        return BomHit(null, "", 0)
    }

    /** UTF-8 严格扫描结果：是否整体合法、末尾是否截断、非法字节数、ASCII 字节数。 */
    private data class Utf8Scan(
        val valid: Boolean,
        val truncated: Boolean,
        val invalidBytes: Int,
        val asciiCount: Int,
    )

    private fun scanUtf8(bytes: ByteArray, start: Int, scanLength: Int): Utf8Scan {
        var i = start
        var invalid = 0
        var ascii = 0
        var truncated = false
        val n = minOf(bytes.size, scanLength)
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            when {
                b <= 0x7F -> {
                    ascii++
                    i++
                }
                b in 0xC2..0xDF -> {
                    if (i + 1 >= n) { truncated = true; invalid++; break }
                    val c1 = bytes[i + 1].toInt() and 0xFF
                    if (c1 in 0x80..0xBF) i += 2 else { invalid++; i++ }
                }
                b in 0xE0..0xEF -> {
                    if (i + 2 >= n) { truncated = true; invalid++; break }
                    val c1 = bytes[i + 1].toInt() and 0xFF
                    val c2 = bytes[i + 2].toInt() and 0xFF
                    val validTail = c1 in 0x80..0xBF && c2 in 0x80..0xBF && when (b) {
                        0xE0 -> c1 >= 0xA0
                        0xED -> c1 <= 0x9F
                        else -> true
                    }
                    if (validTail) i += 3 else { invalid++; i++ }
                }
                b in 0xF0..0xF4 -> {
                    if (i + 3 >= n) { truncated = true; invalid++; break }
                    val c1 = bytes[i + 1].toInt() and 0xFF
                    val c2 = bytes[i + 2].toInt() and 0xFF
                    val c3 = bytes[i + 3].toInt() and 0xFF
                    val validTail = c1 in 0x80..0xBF && c2 in 0x80..0xBF && c3 in 0x80..0xBF &&
                        when (b) {
                            0xF0 -> c1 >= 0x90
                            0xF4 -> c1 <= 0x8F
                            else -> true
                        }
                    if (validTail) i += 4 else { invalid++; i++ }
                }
                else -> {
                    // C0/C1 过长编码、0x80..0xBF 游离续字节、0xF5..0xFF 超范围首字节。
                    invalid++
                    i++
                }
            }
        }
        return Utf8Scan(valid = invalid == 0, truncated = truncated, invalidBytes = invalid, asciiCount = ascii)
    }

    /** 宽松 UTF-8 解码后统计 U+FFFD 个数；替换字符本身就是非法字节序列的直接证据。 */
    private fun countReplacementChars(bytes: ByteArray, scanLength: Int): Int {
        return String(bytes.copyOf(scanLength), UTF_8).count { it == '\uFFFD' }
    }

    /** 统计 C0 控制字符与 DEL；制表 0x09、换行 0x0A、回车 0x0D 属正常排版，不计入。 */
    private fun countControlChars(bytes: ByteArray, scanLength: Int): Int {
        var count = 0
        val n = minOf(bytes.size, scanLength)
        for (i in 0 until n) {
            val b = bytes[i].toInt() and 0xFF
            val isControl = b in 0x00..0x08 || b == 0x0B || b == 0x0C ||
                b in 0x0E..0x1F || b == 0x7F
            if (isControl) count++
        }
        return count
    }

    /** 扫 GBK/GB18030 双字节与 GB18030 四字节区间命中；返回 (双字节对数, 四字节组数)。 */
    private fun scanDoubleByte(bytes: ByteArray, scanLength: Int): Pair<Int, Int> {
        var gbkPairs = 0
        var gb18030Four = 0
        var i = 0
        val n = minOf(bytes.size, scanLength)
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            if (b in 0x81..0xFE) {
                if (i + 3 < n) {
                    val b2 = bytes[i + 1].toInt() and 0xFF
                    val b3 = bytes[i + 2].toInt() and 0xFF
                    val b4 = bytes[i + 3].toInt() and 0xFF
                    if (b2 in 0x30..0x39 && b3 in 0x81..0xFE && b4 in 0x30..0x39) {
                        gb18030Four++
                        i += 4
                        continue
                    }
                }
                if (i + 1 < n) {
                    val trail = bytes[i + 1].toInt() and 0xFF
                    if (trail in 0x40..0x7E || trail in 0x80..0xFE) {
                        gbkPairs++
                        i += 2
                        continue
                    }
                }
            }
            i++
        }
        return gbkPairs to gb18030Four
    }

    /**
     * 无 BOM UTF-16 零字节模式：ASCII 文本在 UTF-16 下每两字节有一个 0x00，按零字节
     * 落奇偶位判 LE / BE；样本过短或零字节占比不足返回 null，不出候选。
     */
    private fun detectUtf16ZeroPattern(bytes: ByteArray, scanLength: Int): Pair<String, Float>? {
        if (scanLength < 4) return null
        var zeroEven = 0
        var zeroOdd = 0
        for (i in 0 until scanLength) {
            if ((bytes[i].toInt() and 0xFF) == 0) {
                if (i % 2 == 0) zeroEven++ else zeroOdd++
            }
        }
        val evenRatio = zeroEven.toFloat() / scanLength
        val oddRatio = zeroOdd.toFloat() / scanLength
        return when {
            oddRatio >= UTF16_ZERO_RATIO -> "UTF-16LE" to oddRatio.coerceIn(0f, 1f)
            evenRatio >= UTF16_ZERO_RATIO -> "UTF-16BE" to evenRatio.coerceIn(0f, 1f)
            else -> null
        }
    }
}

/**
 * 依据码：每条候选编码给出可回源的判定证据；新增证据必须能对应到扫描里的某条计数规则。
 */
enum class EvidenceCode {
    /** 文件头 3 字节 EF BB BF，UTF-8 BOM，硬证据。 */ BOM_UTF8,
    /** 文件头 2 字节 FF FE，UTF-16LE BOM，硬证据。 */ BOM_UTF16_LE,
    /** 文件头 2 字节 FE FF，UTF-16BE BOM，硬证据。 */ BOM_UTF16_BE,
    /** 字节流通过 UTF-8 逐字节严格校验，无非法序列。 */ VALID_UTF8,
    /** GB18030 四字节区间（81-FE / 30-39 / 81-FE / 30-39）命中。 */ GB18030_FOUR_BYTE,
    /** GB18030 双字节区间命中。 */ GB18030_RANGE_HIT,
    /** GBK 双字节区间（首字节 81-FE，尾字节 40-7E / 80-FE）命中。 */ GBK_RANGE_HIT,
    /** 无 BOM，但单奇偶位零字节占比达到 UTF-16 模式阈值。 */ UTF16_ZERO_PATTERN,
    /** 宽松 UTF-8 解码后 U+FFFD 占比偏高，按 UTF-8 直解有乱码风险。 */ HIGH_FFFD_RATIO,
    /** 控制字符（剔除制表/换行/回车）占比压倒区间命中，判二进制或污染内容。 */ CONTROL_CHAR_DOMINANCE,
    /** 样本字节数低于 [CharsetDetector.SHORT_SAMPLE_BYTES]，打分样本量不足，置信度需打折。 */ SHORT_SAMPLE,
    /** 非 ASCII 占比偏高，倾向本地多字节编码而非纯 ASCII。 */ LOW_ASCII,
    /** 末尾停在多字节字符中间（头部被截断），不判非法，但接线层宜取更长头部复核。 */ TRUNCATED_MULTIBYTE,
    /** UTF-8 严格校验未通过：过长编码 / 代理区 / 超范围 / 游离续字节之一命中。 */ INVALID_UTF8,
    /** 空字节数组，无任何可探测依据。 */ EMPTY_INPUT,
}

/** 单个候选编码：编码名 + 置信度（0f..1f）+ 依据码，三件缺一不可。 */
data class CharsetCandidate(
    val charset: String,
    val confidence: Float,
    val evidence: EvidenceCode,
)

/** 建议解码动作：直接用 / 按候选依次重试 / 拒收。 */
enum class DecodeAction {
    /** 依据充分（BOM 或严格合法 UTF-8），接线层可直接按首候选解码。 */
    USE_DIRECTLY,

    /** 首候选为启发式命中，接线层按候选顺序依次重试，失败再退回下一条。 */
    TRY_CANDIDATE,

    /** 空输入或二进制 / 污染内容，拒收，不再试解码。 */
    REJECT,
}

/** 探测结论共享字段；sealed 三分支各持一份，避免十个字段在子类里重复声明。 */
data class VerdictFields(
    val candidates: List<CharsetCandidate>,
    val garbled: Boolean,
    val fffdCount: Int,
    val fffdRatio: Float,
    val controlRatio: Float,
    val asciiRatio: Float,
    val signals: Set<EvidenceCode>,
    val action: DecodeAction,
    val headTruncated: Boolean,
    val fullLength: Long?,
)

/**
 * 探测封闭结论：边界不写进类型就一定会漏成 null 或静默降级；接线层按分支穷尽处理。
 */
sealed interface CharsetVerdict {

    /** 共享字段容器，三分支同构。 */
    val fields: VerdictFields

    /** 候选编码有序列表；固定优先序 BOM > UTF-8 > GB18030 > GBK > 无 BOM UTF-16 > 非法 UTF-8。 */
    val candidates: List<CharsetCandidate> get() = fields.candidates
    /** 是否存在乱码风险：首候选证据为非法序列 / 二进制，或 UTF-8 非法且无其它候选兜底。 */
    val garbled: Boolean get() = fields.garbled
    /** 宽松 UTF-8 解码得到的 U+FFFD 个数（非法字节序列计数证据）。 */
    val fffdCount: Int get() = fields.fffdCount
    /** U+FFFD 占头部字节比例（0f..1f）。 */
    val fffdRatio: Float get() = fields.fffdRatio
    /** 控制字符占比（剔除制表/换行/回车，0f..1f）。 */
    val controlRatio: Float get() = fields.controlRatio
    /** ASCII 字节占比（0f..1f）。 */
    val asciiRatio: Float get() = fields.asciiRatio
    /** verdict 级附加信号：短样本 / 截断 / 高 FFFD 比 / 低 ASCII 等，与候选依据码正交。 */
    val signals: Set<EvidenceCode> get() = fields.signals
    /** 建议解码动作。 */
    val action: DecodeAction get() = fields.action
    /** 头部是否停在多字节字符中间（截断标记）。 */
    val headTruncated: Boolean get() = fields.headTruncated
    /** 调用方提供的文件全长；未提供时为 null，本件不猜测。 */
    val fullLength: Long? get() = fields.fullLength

    /** 空字节数组分支：无候选、拒收，不抛异常、不兜底默认编码。 */
    data class EmptyInput(override val fields: VerdictFields) : CharsetVerdict

    /** 二进制 / 污染内容分支：控制字符占比超限，拒收；候选留 BINARY 条目供回源核对。 */
    data class BinaryContent(override val fields: VerdictFields) : CharsetVerdict

    /** 常规文本分支：候选列表 + 乱码判定 + 建议动作。 */
    data class Detected(override val fields: VerdictFields) : CharsetVerdict
}
