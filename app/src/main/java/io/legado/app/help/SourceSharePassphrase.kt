package io.legado.app.help

import io.legado.app.core.port.ClockPort
import java.net.URI
import kotlin.random.Random

object SourceSharePassphrase {

    // 时间敏感点：口令有效期基准时刻；encode/decode 缺省入参从本端口取时，测试可注入固定时钟核对过期判定。
    private val clock: ClockPort = SystemClockPort

    const val MAX_EXPIRY_DAYS = 36500
    private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    private const val EXPIRY_PRECISION = 1_000_000L
    private const val HTTPS_MARKER = "#L:"
    private const val HTTP_MARKER = "#L0:"
    private const val PREFIX = "复制口令到阅读导入"
    private const val CUSTOM_WORD = "Legado"

    private val mappings = linkedMapOf(
        "https://" to listOf(HTTPS_MARKER),
        "http://" to listOf(HTTP_MARKER),
        "." to listOf("电", "店", "垫", "殿", "。"),
        "%" to listOf("白", "百", "拜", "摆", "💯"),
        "/" to listOf("杠", "刚", "钢", "岗", "🎹"),
        "zip" to listOf("压", "亚", "呀", "牙", "🦆"),
        "json" to listOf("串", "穿", "船", "传", "🚢"),
        "4" to listOf("四", "是", "时", "丝", "🕓"),
        "5" to listOf("五", "武", "误", "勿", "🕔"),
        "6" to listOf("六", "刘", "留", "陆", "🕕"),
        "0" to listOf("零", "另", "玲", "灵", "⏰"),
        "com" to listOf("🛜1", "🌐1", "🌏1"),
        "cn" to listOf("🛜2", "🌐2", "🌏2"),
        "net" to listOf("🛜3", "🌐3", "🌏3"),
        "org" to listOf("🛜7", "🌐7", "🌏7"),
        "xyz" to listOf("🛜8", "🌐8", "🌏8"),
        "me" to listOf("🛜9", "🌐9", "🌏9"),
    )
    private val encodeKeys = mappings.keys.sortedByDescending(String::length)
    private val reverseMappings = mappings.flatMap { (original, replacements) ->
        replacements.map { replacement -> replacement to original }
    }.sortedByDescending { it.first.length }
    private val unsafeUrlTokens = mappings.values.flatten() + listOf("！", "©", "¥", "^")

    enum class Type(val code: String) {
        BOOK_SOURCE("sy"),
        RSS_SOURCE("dy"),
        DICT_RULE("zd"),
        REPLACE_RULE("jh"),
        TOC_RULE("ml"),
        TTS_RULE("ld"),
        AUTO_TASK("rw");

        companion object {
            /** 码表反查类型；未知码回 null，交解码层判为 Invalid，不擅自兜底类型。 */
            fun fromCode(code: String): Type? = entries.firstOrNull { it.code == code }
        }
    }

    /** 解码成功的口令值：链接、类型、过期时刻与自定义词并列，供导入链路落库。 */
    data class Value(
        val url: String,
        val type: Type,
        val expiresAt: Long,
        val customWord: String,
    )

    /** 解码结论四态封闭：成功/非口令/损坏/过期；禁 null 兜底，调用方按态分支处理。 */
    sealed interface DecodeResult {
        data class Success(val value: Value) : DecodeResult
        data object NotFound : DecodeResult
        data object Invalid : DecodeResult
        data object Expired : DecodeResult
    }

    /**
     * 是否可出口令：支持的 scheme/host 且不含映射符与结构分隔符。
     * 为什么先排歧义符：这些字符既是编码替代源也是分隔结构，混进 URL 会让解码错段或撞替代词。
     */
    fun canEncode(url: String): Boolean {
        return isSupportedUrl(url) && unsafeUrlTokens.none(url::contains)
    }

    /**
     * 签发口令：URL 片段按映射表换成异体字/表情，同一原文随机选替代；有效期折算到过期时刻。
     * 为什么带随机替代：同一链接每次口令字形不同，避免凭固定词表直接反推链接；0 天表示不过期。
     */
    fun encode(
        url: String,
        type: Type,
        expiryDays: Int,
        // 时间敏感点：口令签发时刻，与 expiryDays 折算 expiresAt；显式传 time 的调用方口径不变。
        time: Long = clock.nowMillis(),
    ): String {
        require(canEncode(url)) { "URL cannot be safely shared as a passphrase" }
        val random = Random(time)
        val encodedUrl = buildString {
            var index = 0
            while (index < url.length) {
                val key = encodeKeys.firstOrNull { url.startsWith(it, index) }
                if (key == null) {
                    append(url[index])
                    index++
                } else {
                    val replacements = mappings.getValue(key)
                    append(replacements[random.nextInt(replacements.size)])
                    index += key.length
                }
            }
        }
        val safeExpiryDays = expiryDays.coerceIn(0, MAX_EXPIRY_DAYS)
        val expiresAt = if (safeExpiryDays == 0) {
            0L
        } else {
            time + safeExpiryDays * MILLIS_PER_DAY
        }
        val expiryToken = expiresAt.toString().take(7)
        return "$PREFIX${encodedUrl}！${type.code}©${expiryToken}¥${CUSTOM_WORD}^"
    }

    /**
     * 解码口令；全前缀缺失回 NotFound，结构/类型/时间戳非法回 Invalid，已过期回 Expired。
     * 为什么四态分离：上层可分别提示「不是口令」「口令损坏」「已过期」，不把坏口令当成无结果。
     */
    fun decode(
        text: String,
        // 时间敏感点：口令过期判定基准时刻；显式传 time 的调用方口径不变。
        time: Long = clock.nowMillis(),
    ): DecodeResult {
        val prefixIndex = text.indexOf(PREFIX)
        if (prefixIndex < 0) return DecodeResult.NotFound
        val markerSearchStart = prefixIndex + PREFIX.length
        val urlStart = listOf(HTTPS_MARKER, HTTP_MARKER)
            .map { text.indexOf(it, markerSearchStart) }
            .filter { it >= 0 }
            .minOrNull()
            ?: return DecodeResult.Invalid
        val typeSeparator = text.indexOf('！', urlStart)
        if (typeSeparator <= urlStart) return DecodeResult.Invalid
        val metadataSeparator = text.indexOf('©', typeSeparator + 1)
        if (metadataSeparator <= typeSeparator + 1) return DecodeResult.Invalid
        val expirySeparator = text.indexOf('¥', metadataSeparator + 1)
        if (expirySeparator <= metadataSeparator + 1) return DecodeResult.Invalid
        val suffixEnd = text.indexOf('^', expirySeparator + 1)
        if (suffixEnd <= expirySeparator + 1) return DecodeResult.Invalid

        val type = Type.fromCode(text.substring(typeSeparator + 1, metadataSeparator))
            ?: return DecodeResult.Invalid
        val expiryToken = text.substring(metadataSeparator + 1, expirySeparator)
        if (expiryToken.any { it !in '0'..'9' }) return DecodeResult.Invalid
        val expiresAt = when (expiryToken.length) {
            1 -> if (expiryToken == "0") 0L else return DecodeResult.Invalid
            7 -> expiryToken.toLong() * EXPIRY_PRECISION
            10 -> expiryToken.toLong() * 1_000L
            13 -> expiryToken.toLong()
            else -> return DecodeResult.Invalid
        }
        if (expiresAt > 0 && expiresAt < time) return DecodeResult.Expired

        val url = decodeUrl(text.substring(urlStart, typeSeparator).trim())
        if (!isSupportedUrl(url)) return DecodeResult.Invalid
        return DecodeResult.Success(
            Value(
                url = url,
                type = type,
                expiresAt = expiresAt,
                customWord = text.substring(expirySeparator + 1, suffixEnd),
            )
        )
    }

    private fun decodeUrl(value: String): String = buildString {
        var index = 0
        while (index < value.length) {
            val mapping = reverseMappings.firstOrNull { value.startsWith(it.first, index) }
            if (mapping == null) {
                append(value[index])
                index++
            } else {
                append(mapping.second)
                index += mapping.first.length
            }
        }
    }

    private fun isSupportedUrl(url: String): Boolean {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return false
        return runCatching { URI(url).toURL().host.isNotBlank() }.getOrDefault(false)
    }
}
