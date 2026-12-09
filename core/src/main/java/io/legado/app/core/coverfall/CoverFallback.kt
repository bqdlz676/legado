package io.legado.app.core.coverfall

import kotlin.math.min

/**
 * 封面缺失兜底裁决内核（纯 JVM，零平台依赖，可单测）。
 *
 * 为什么归 core：本书封面图加载失败后，书架格要落一张确定性占位方案——底色档、纹样档、
 * 字位、占位字，以及「为什么落到兜底」的成因。本件只出描述性字段与依据码，不出位图、
 * 不碰绘制句柄、不读网络 / 时钟 / 存储。同输入两次裁决逐项相等（纯度闸机械判红）。
 *
 * 〔确定性口径·冻结〕
 * - 散列复用既有占位件 `core.cover.CoverPlaceholderPlanner` 的 FNV-1a 32 位口径：
 *   按码点序列逐个异或再乘质数、低 32 位回绕；该件散列为 private 不导出，故本件按同一
 *   规范常数（偏移基线 / 质数 / 掩码）重实现，不换 `String.hashCode`（UTF-16 求和、分布
 *   弱、跨实现口径可能漂移），也不引入 `kotlin.random` 或系统钟。
 * - 散列键 = 归一书名 + 换行分隔 + 归一作者；书名作者都为空时不进散列，落
 *   [FallbackResult.UnusableIdentity]。
 * - 档位轮换：底色档取散列 mod 2；纹样档取散列右移 4 位 mod 4；字位取散列右移 8 位
 *   mod 4。位段错开避免底色 / 纹样 / 字位同号联动。
 *
 * 〔成因口径·冻结〕落兜底的成因分四类：无封面 URL、URL 非法、下载失败、解码失败；成因由
 * [classifyCause] 按 URL 与失败标记确定性归类，随方案回传，禁只落「占位」二字不留成因。
 *
 * 〔边界口径·冻结〕格尺寸非法、bookId 为空、书名作者均无可用字各有封闭 [FallbackResult]
 * 分支；禁 `null` 兜底、禁抛异常、禁静默吞掉脏数据。
 */
object CoverFallback {

    /** FNV-1a 32 位初始偏移基线（FNV 规范常数；改动即历史占位配色全部漂移，禁调）。 */
    private const val FNV_OFFSET_BASIS: Long = 2166136261L

    /** FNV-1a 32 位质数（FNV 规范常数；改动即配色口径漂移，禁调）。 */
    private const val FNV_PRIME: Long = 16777619L

    /** 32 位掩码：乘 / 异或按低 32 位回绕。 */
    private const val MASK32: Long = 0xFFFFFFFFL

    /** 占位字数硬顶：超长书名 / 作者名只取前 2 字，禁第三字上封。 */
    private const val MAX_GLYPHS: Int = 2

    /**
     * 落兜底成因（对外回源标签禁改字，验收按标签逐字对照）。
     */
    enum class FallbackCause(val label: String) {
        /** 无封面 URL：上游没给出封面地址。 */
        MISSING_URL("无封面 URL"),

        /** URL 非法：地址语法不构成可下载链接。 */
        INVALID_URL("URL 非法"),

        /** 下载失败：地址可达但网络 / 请求层没取回图。 */
        DOWNLOAD_FAILED("下载失败"),

        /** 解码失败：图取回了但字节流解不成位图。 */
        DECODE_FAILED("解码失败"),
    }

    /**
     * 底色档：复用 P1 底色组（绢帛底 / 纸白），不进前景轮换，避免浅字压浅底失对比。
     */
    enum class BaseColorTier(val label: String) {
        /** 绢帛底：卡片 / Sheet 绢帛微黄。 */
        SILK("绢帛底"),

        /** 纸白：阅读页纸白。 */
        PAPER("纸白"),
    }

    /**
     * 纹样档：兜底底纹轮换；素面为无纹样退化档。
     */
    enum class PatternTier(val label: String) {
        /** 素面：无底纹，最稳的退化档。 */
        PLAIN("素面"),

        /** 云纹：卷云暗纹。 */
        CLOUD("云纹"),

        /** 水波纹：涟漪暗纹。 */
        WAVE("水波纹"),

        /** 回纹：几何回字暗纹。 */
        MEANDER("回纹"),
    }

    /**
     * 字位：占位字在封面格内的落位。
     */
    enum class GlyphPosition(val label: String) {
        /** 居中：横排居中，默认主位。 */
        CENTER("居中"),

        /** 左上：靠左上角落位。 */
        TOP_LEFT("左上"),

        /** 右下：靠右下角落位。 */
        BOTTOM_RIGHT("右下"),

        /** 竖排居中：瘦长格竖排居中。 */
        CENTER_VERTICAL("竖排居中"),
    }

    /**
     * 兜底方案（不可变纯数据）。
     *
     * @param bookId 书籍唯一标识（回传留痕）
     * @param glyph 占位字（1–2 字；纯拉丁为 1 个大写首字母）
     * @param baseColor 底色档
     * @param pattern 纹样档
     * @param glyphPosition 字位
     * @param hashKey 裁决所用 FNV-1a 散列值（十六进制可回查）
     * @param cause 落兜底成因
     * @param reason 依据码：一句说明取字 / 配色 / 纹样 / 字位 / 成因的来由
     */
    data class FallbackScheme(
        val bookId: String,
        val glyph: String,
        val baseColor: BaseColorTier,
        val pattern: PatternTier,
        val glyphPosition: GlyphPosition,
        val hashKey: Long,
        val cause: FallbackCause,
        val reason: String,
    )

    /**
     * 兜底裁决封闭结果：成立与三类拒绝态，穷尽无遗漏。
     */
    sealed class FallbackResult {

        /** 裁决成立：占位字、底色、纹样、字位与成因齐备。 */
        data class Decided(val scheme: FallbackScheme) : FallbackResult()

        /** 格尺寸非法：宽或高 ≤ 0；不按零尺寸排版。 */
        data class InvalidCell(
            val width: Int,
            val height: Int,
            val reason: String,
        ) : FallbackResult()

        /** bookId 为空：散列与回源都缺键；不猜默认 id。 */
        data class EmptyBookId(val reason: String) : FallbackResult()

        /** 书名作者归一后都无可用字：不兜底成默认字，宿主落纸白底空卡、不绘字。 */
        data class UnusableIdentity(
            val rawTitle: String,
            val rawAuthor: String,
            val residue: String,
            val reason: String,
        ) : FallbackResult()
    }

    /**
     * 按 URL 与失败标记确定性归类落兜底成因。
     *
     * 归类顺序固定：空 URL → 语法非法 → 解码失败 → 下载失败 → 仍无可用 URL。顺序写死保证
     * 同输入两次同成因；纯字符串判断，不发起网络请求、不解析 URI 对象。
     *
     * @param url 封面地址（可空）
     * @param downloadFailed 下载层是否失败
     * @param decodeFailed 解码层是否失败
     */
    fun classifyCause(url: String?, downloadFailed: Boolean, decodeFailed: Boolean): FallbackCause {
        val s = url?.trim().orEmpty()
        if (s.isEmpty()) return FallbackCause.MISSING_URL
        if (!isValidUrl(s)) return FallbackCause.INVALID_URL
        if (decodeFailed) return FallbackCause.DECODE_FAILED
        if (downloadFailed) return FallbackCause.DOWNLOAD_FAILED
        return FallbackCause.MISSING_URL
    }

    /**
     * 裁一路封面兜底方案。
     *
     * 校验顺序固定：bookId 闸 → 格尺寸闸 → 身份归一取字闸 → 散列档位轮换 → 成因回写。
     * 纯函数：同输入两次结果一致；不读时钟、不读随机数、不读网络。
     *
     * @param bookId 书籍唯一标识；去空白后为空落 [FallbackResult.EmptyBookId]
     * @param title 书名原文（可空）
     * @param author 作者原文（可空；书名无可用字时退而取作者）
     * @param cause 落兜底成因（由 [classifyCause] 或上层注入）
     * @param cellWidth 封面格宽（设计像素），≤ 0 落 [FallbackResult.InvalidCell]
     * @param cellHeight 封面格高（设计像素），≤ 0 落 [FallbackResult.InvalidCell]
     */
    fun plan(
        bookId: String,
        title: String?,
        author: String?,
        cause: FallbackCause,
        cellWidth: Int,
        cellHeight: Int,
    ): FallbackResult {
        // ① bookId 闸：散列与回源都缺键，不猜默认 id。
        val id = bookId.trim()
        if (id.isEmpty()) {
            return FallbackResult.EmptyBookId("bookId 去空白后为空：无散列键与回源标识；须上层回传非空 id")
        }

        // ② 格尺寸闸。
        if (cellWidth <= 0 || cellHeight <= 0) {
            return FallbackResult.InvalidCell(
                cellWidth,
                cellHeight,
                "封面格宽或高 ≤ 0：${cellWidth}×${cellHeight}；不按零尺寸排版",
            )
        }

        // ③ 身份归一：先书名取可用字，书名无可用字再退作者；两者都无落拒绝态。
        val rawTitle = title ?: ""
        val rawAuthor = author ?: ""
        val titleCodepoints = collectUsableCodepoints(rawTitle.trim())
        val authorCodepoints = collectUsableCodepoints(rawAuthor.trim())
        val glyphSource = when {
            titleCodepoints.isNotEmpty() -> titleCodepoints
            authorCodepoints.isNotEmpty() -> authorCodepoints
            else -> {
                val residue = (rawTitle.trim() + " / " + rawAuthor.trim()).trim(' ', '/')
                return FallbackResult.UnusableIdentity(
                    rawTitle = rawTitle,
                    rawAuthor = rawAuthor,
                    residue = residue,
                    reason = "书名作者归一后均无可用字（纯标点 / 空白 / emoji / 数字）；" +
                        "降级语义：宿主落纸白底空卡，不绘占位字，不兜底默认字",
                )
            }
        }
        val glyph = buildGlyph(glyphSource)

        // ④ 散列：归一书名 + 换行 + 归一作者；键内混入作者避免同名书同色。
        val hashKey = stableHash(rawTitle.trim() + "\n" + rawAuthor.trim())

        // ⑤ 档位轮换：位段错开，避免三个维度同号联动。
        val baseColor = BaseColorTier.entries[(hashKey mod BaseColorTier.entries.size).toInt()]
        val pattern = PatternTier.entries[((hashKey ushr 4) mod PatternTier.entries.size).toInt()]
        val position = GlyphPosition.entries[((hashKey ushr 8) mod GlyphPosition.entries.size).toInt()]

        val reason = "依据码 ID-HASH/${baseColor.label}/${pattern.label}/${position.label}：" +
            "占位字「$glyph」；FNV-1a 散列 ${hashKey.toString(16)} 落${baseColor.label}、" +
            "${pattern.label}、${position.label}；成因：${cause.label}"

        return FallbackResult.Decided(
            FallbackScheme(
                bookId = id,
                glyph = glyph,
                baseColor = baseColor,
                pattern = pattern,
                glyphPosition = position,
                hashKey = hashKey,
                cause = cause,
                reason = reason,
            ),
        )
    }

    /** 非负取模：散列为 32 位回绕值，mod 前先夹到非负，避免负数模出负下标。 */
    private infix fun Long.mod(n: Int): Long = (this and MASK32) % n

    /**
     * 收集可用码点：跳过空白 / 标点 / 格式符 / 控制符 / emoji；跳过首字母之前的前导数字。
     * 口径与既有 `CoverPlaceholderPlanner` 对齐，保证取字与散列输入同源。
     */
    private fun collectUsableCodepoints(text: String): List<Int> {
        val out = ArrayList<Int>()
        var leadingDigitSkipped = false
        val iter = text.codePoints().iterator()
        while (iter.hasNext()) {
            val cp = iter.nextInt()
            if (isIgnorable(cp)) continue
            if (!leadingDigitSkipped && isDigit(cp)) continue
            leadingDigitSkipped = true
            out.add(cp)
        }
        return out
    }

    /** 组占位字：拉丁首字母大写 1 字；其余取前 [MAX_GLYPHS] 码点，非 BMP 字按 1 字保留。 */
    private fun buildGlyph(codepoints: List<Int>): String {
        val first = codepoints.first()
        if (isLatinCodepoint(first)) {
            return String(charArrayOf(Char(first).uppercaseChar()))
        }
        val take = codepoints.take(min(codepoints.size, MAX_GLYPHS))
        return take.joinToString("") { String(Character.toChars(it)) }
    }

    /** 码点是否拉丁字母（ASCII A–Z / a–z）。 */
    private fun isLatinCodepoint(cp: Int): Boolean = cp in 0x41..0x5A || cp in 0x61..0x7A

    /** 码点是否十进制数字。 */
    private fun isDigit(cp: Int): Boolean = cp in 0x30..0x39

    /** Unicode 标点 / 符号类别集合：书名号、引号、组合标记等不计入占位字。 */
    private val PUNCTUATION_OR_MARK_TYPES: Set<Int> = setOf(
        Character.DASH_PUNCTUATION.toInt(),
        Character.START_PUNCTUATION.toInt(),
        Character.END_PUNCTUATION.toInt(),
        Character.CONNECTOR_PUNCTUATION.toInt(),
        Character.OTHER_PUNCTUATION.toInt(),
        Character.NON_SPACING_MARK.toInt(),
        Character.COMBINING_SPACING_MARK.toInt(),
        Character.ENCLOSING_MARK.toInt(),
    )

    /** 可忽略字符：空白、标点、格式符、控制符、emoji 与变体选择符。 */
    private fun isIgnorable(cp: Int): Boolean {
        val type = Character.getType(cp)
        if (type == Character.SPACE_SEPARATOR.toInt() || type == Character.LINE_SEPARATOR.toInt() ||
            type == Character.PARAGRAPH_SEPARATOR.toInt() || type in PUNCTUATION_OR_MARK_TYPES ||
            type == Character.FORMAT.toInt() || type == Character.CONTROL.toInt()
        ) return true
        return isEmoji(cp)
    }

    /** emoji / 装饰符号块：不计入占位字，避免书封落一个图形符号。 */
    private fun isEmoji(cp: Int): Boolean = when {
        cp in 0x1F000..0x1FAFF -> true
        cp in 0x1F1E6..0x1F1FF -> true
        cp in 0x2600..0x27BF -> true
        cp == 0xFE0F -> true
        cp in 0x2B00..0x2BFF -> true
        else -> false
    }

    /**
     * URL 语法粗检：仅判 scheme、主机段非空且含单点；不查询 DNS、不解析端口 / 路径细节。
     * 为什么粗检：本件不联网，语法闸只挡「明显构不成链接」的脏串，可达性归下载层成因。
     */
    private fun isValidUrl(url: String): Boolean {
        val schemeLength = when {
            url.startsWith("https://") -> 8
            url.startsWith("http://") -> 7
            else -> return false
        }
        val rest = url.substring(schemeLength)
        if (rest.isEmpty() || rest.contains(' ')) return false
        val host = rest.substringBefore('/')
        if (host.isEmpty() || host.startsWith('.') || host.endsWith('.')) return false
        return host.contains('.')
    }

    /**
     * FNV-1a 32 位稳定散列：按码点序列逐个异或再乘质数，低 32 位回绕。
     * 规范常数与 `core.cover.CoverPlaceholderPlanner` 一致；不用 `String.hashCode`。
     */
    private fun stableHash(text: String): Long {
        var hash = FNV_OFFSET_BASIS
        val iter = text.codePoints().iterator()
        while (iter.hasNext()) {
            val cp = iter.nextInt()
            hash = (hash xor cp.toLong()) and MASK32
            hash = (hash * FNV_PRIME) and MASK32
        }
        return hash
    }
}
