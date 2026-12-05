package io.legado.app.core.a2.mailaddr2

/**
 * 邮件地址辅助件：字符族判定、显示名剥离、@ 切分、域名形态校验。
 *
 * 为什么字典单独成件：核心件只编排三态回执；允许字符族与长度上限是可扩展口径，
 * 后续放宽字符集只动本表，不动解析流程。全部字符扫描，不引正则、不查 DNS。
 */
object MailSyntax2 {

    /** 本地部长度上限（RFC 5321 口径）。 */
    const val MAX_LOCAL_LEN = 64

    /** 域名总长度上限。 */
    const val MAX_DOMAIN_LEN = 253

    /** 本地部允许字符：字母 / 数字 / 点 / 下划线 / 连字符 / 加号。 */
    fun localAllowed(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' ||
            ch == '.' || ch == '_' || ch == '-' || ch == '+'

    /** 域名允许字符：字母 / 数字 / 连字符 / 点。 */
    fun domainAllowed(ch: Char): Boolean =
        ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch == '-' || ch == '.'

    /** 显示名剥离结果。 */
    data class DisplaySplit(val displayName: String?, val addr: String, val addrOffset: Int)

    /**
     * 剥离 `显示名 <地址>` 与 `"显示名" <地址>` 两种外形；无尖括号时显示名为 null。
     * [addrOffset] 为地址段在原文中的起始下标，供非法字符回源定位。
     */
    fun splitDisplay(raw: String): DisplaySplit {
        val lt = raw.indexOf('<')
        val gt = raw.lastIndexOf('>')
        if (lt >= 0 && gt > lt) {
            val displayRaw = raw.substring(0, lt).trim()
            val display = if (displayRaw.length >= 2 &&
                displayRaw.first() == '"' && displayRaw.last() == '"'
            ) {
                displayRaw.substring(1, displayRaw.length - 1)
            } else {
                displayRaw
            }
            val addr = raw.substring(lt + 1, gt).trim()
            val addrOffset = raw.indexOf(addr, lt + 1).coerceAtLeast(0)
            return DisplaySplit(if (display.isEmpty()) null else display, addr, addrOffset)
        }
        val addr = raw.trim()
        return DisplaySplit(null, addr, raw.indexOf(addr).coerceAtLeast(0))
    }

    /** 统计地址段内 `@` 个数。 */
    fun countAt(addr: String): Int {
        var n = 0
        addr.forEach { if (it == '@') n++ }
        return n
    }

    /** 按最后一个 `@` 切分本地部与域名；无 `@` 返 null。 */
    fun splitAt(addr: String): Pair<String, String>? {
        val at = addr.lastIndexOf('@')
        if (at < 0) return null
        return addr.substring(0, at) to addr.substring(at + 1)
    }

    /** 域名转小写。 */
    fun lower(domain: String): String = domain.lowercase()

    /** 域名按点切标签；空标签保留为空串供上层判非法。 */
    fun splitLabels(domain: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        domain.forEach { c ->
            if (c == '.') {
                out.add(sb.toString())
                sb.clear()
            } else {
                sb.append(c)
            }
        }
        out.add(sb.toString())
        return out
    }

    /** 是否含 `xn--` Punycode 标签；只做形态识别，不解码不查 DNS。 */
    fun isPunycode(domain: String): Boolean = splitLabels(domain).any { it.startsWith("xn--") }

    /**
     * 域名形态校验；返回首个非法说明，null 记形态合格。
     * 校验项：总长、空标签、标签首尾连字符、标签内非法字符。
     */
    fun domainFormError(domain: String): String? {
        if (domain.length > MAX_DOMAIN_LEN) return "域名超长"
        val labels = splitLabels(domain)
        if (labels.any { it.isEmpty() }) return "域名空标签"
        for (label in labels) {
            if (label.startsWith('-') || label.endsWith('-')) return "标签连字符越界"
            if (label.any { !domainAllowed(it) }) return "标签含非法字符"
        }
        return null
    }
}
