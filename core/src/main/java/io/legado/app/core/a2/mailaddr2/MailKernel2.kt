package io.legado.app.core.a2.mailaddr2

/**
 * 邮件地址核心件：显示名剥离 → @ 切分 → 本地部 / 域名字符扫描 → 域名形态校验。
 *
 * 口径：先剥尖括号显示名；地址段只允许一个 @，缺失或重复判非法；本地部禁首尾点、
 * 连续点与非法字符；域名按标签校验首尾连字符与字符族，转小写留形态；长度越上限
 * 收口记 CLAMPED。回执不丢原串，失败原因只留痕不参与计算；全程不查 DNS。
 */
object MailKernel2 {

    /**
     * 解析一个邮件地址原文（可带显示名）。
     * @param text 待解析串
     */
    fun parse(text: String): MailOut2 {
        if (text.isBlank()) {
            return MailOut2(text, null, null, null, null, false, false, emptyList(),
                Mail2Mark2.INVALID, "空串或去空白后为空")
        }
        val trimmed = text.trim()
        val assumedTrim = trimmed != text

        val split = MailSyntax2.splitDisplay(text)
        val addr = split.addr
        val atCount = MailSyntax2.countAt(addr)

        if (atCount == 0) {
            return MailOut2(text, split.displayName, null, null, null, false, false,
                emptyList(), Mail2Mark2.INVALID, "缺少 @ 分隔符")
        }
        if (atCount > 1) {
            val illegal = mutableListOf<MailIllegalChar2>()
            addr.forEachIndexed { i, c ->
                if (c == '@') illegal.add(MailIllegalChar2(split.addrOffset + i, c))
            }
            return MailOut2(text, split.displayName, null, null, null, false, false,
                illegal.toList(), Mail2Mark2.INVALID, "存在多个 @")
        }

        val (local, domain) = MailSyntax2.splitAt(addr)!!

        val localIllegal = mutableListOf<MailIllegalChar2>()
        local.forEachIndexed { i, c ->
            if (!MailSyntax2.localAllowed(c)) {
                localIllegal.add(MailIllegalChar2(split.addrOffset + i, c))
            }
        }
        if (local.isEmpty()) {
            return MailOut2(text, split.displayName, null, null, null, false, false,
                emptyList(), Mail2Mark2.INVALID, "本地部为空")
        }
        if (localIllegal.isNotEmpty()) {
            return MailOut2(text, split.displayName, null, null, null, false, false,
                localIllegal.toList(), Mail2Mark2.INVALID, "本地部含非法字符")
        }
        if (local.startsWith('.') || local.endsWith('.') || local.contains("..")) {
            return MailOut2(text, split.displayName, null, null, null, false, false,
                emptyList(), Mail2Mark2.INVALID, "本地部点号形态非法")
        }

        val domainIllegal = mutableListOf<MailIllegalChar2>()
        val domainBase = split.addrOffset + local.length + 1
        domain.forEachIndexed { i, c ->
            if (!MailSyntax2.domainAllowed(c)) {
                domainIllegal.add(MailIllegalChar2(domainBase + i, c))
            }
        }
        if (domain.isEmpty() || domainIllegal.isNotEmpty()) {
            return MailOut2(text, split.displayName, null, null, null, false, false,
                domainIllegal.toList(), Mail2Mark2.INVALID, "域名含非法字符")
        }
        val formError = MailSyntax2.domainFormError(domain)
        if (formError != null) {
            return MailOut2(text, split.displayName, null, null, null, false, false,
                emptyList(), Mail2Mark2.INVALID, formError)
        }

        var localFinal = local
        var clamped = false
        if (local.length > MailSyntax2.MAX_LOCAL_LEN) {
            localFinal = local.substring(0, MailSyntax2.MAX_LOCAL_LEN)
            clamped = true
        }
        if (domain.length > MailSyntax2.MAX_DOMAIN_LEN) clamped = true

        val lower = MailSyntax2.lower(domain)
        val plusTag = local.contains('+')
        val punycode = MailSyntax2.isPunycode(domain)
        val mark = when {
            clamped -> Mail2Mark2.CLAMPED
            assumedTrim || split.displayName != null -> Mail2Mark2.ASSUMED
            else -> Mail2Mark2.PLAIN
        }
        return MailOut2(text, split.displayName, localFinal, domain, lower, plusTag,
            punycode, emptyList(), mark, null)
    }
}
