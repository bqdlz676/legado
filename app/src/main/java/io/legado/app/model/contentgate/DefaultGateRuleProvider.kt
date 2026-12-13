package io.legado.app.model.contentgate

import io.legado.app.model.ContentGate
import java.net.URL

/**
 * 默认闸门规则 provider（R20）。
 *
 * 纯静态判定：只看已经取回的文本 / URL / 字节元信息，判定过程不发起任何网络请求；
 * 域名信誉表为本地静态表（[GateSignatures]）。
 *
 * 分级口径：
 * - 明确广告 / 注入 → [ContentGate.Verdict.Drop]，丢弃并留证据；
 * - 疑似但不确定 → [ContentGate.Verdict.Review]，入库标记待复核；
 * - 识别不了 → 回落 [ContentGate.Verdict.Review]，绝不直接 Allow。
 *
 * 白名单：判定前先查 [whitelistChecker]，命中即 Allow；规则侧不绕过白名单。
 * 判定逻辑不触碰主进程状态，可在纯 JVM 下单测。
 */
class DefaultGateRuleProvider(
    private val whitelistChecker: (ContentGate.Kind, String) -> Boolean =
        { kind, key -> ContentGate.isWhitelisted(kind, key) }
) : ContentGate.GateRuleProvider {

    override fun isWhitelisted(kind: ContentGate.Kind, key: String): Boolean =
        whitelistChecker(kind, key)

    // region CHAPTER_TEXT

    override fun siftText(ctx: ContentGate.Context, content: String): ContentGate.Verdict {
        if (whitelistChecker(ContentGate.Kind.CHAPTER_TEXT, ctx.chapterUrl)) {
            return ContentGate.Verdict.Allow(content)
        }
        evaluateText(ctx, content)?.let { return it }
        // 未命中任何规则：能判成正常散文才放行；其余不透明内容回落 Review。
        return if (looksLikeProse(content)) {
            ContentGate.Verdict.Allow(content)
        } else {
            reviewFallback(ctx, content)
        }
    }

    /** 正常散文：非空，且含 CJK 或成段拉丁词；纯符号 / 纯数字串不算散文。 */
    private fun looksLikeProse(content: String): Boolean {
        if (content.isBlank()) return false
        val hasCjk = content.any { it.code in 0x4E00..0x9FFF }
        val hasWords = Regex("[A-Za-z]{2,}").containsMatchIn(content)
        return hasCjk || hasWords
    }

    private fun evaluateText(ctx: ContentGate.Context, content: String): ContentGate.Verdict? {
        if (content.isBlank()) return null

        // 1. 注入的 HTML 脚本 / iframe / 事件属性 / 伪协议链接 → Drop
        GateSignatures.injectedHtmlRegexes.firstOrNull { it.containsMatchIn(content) }?.let {
            return drop(ctx, "CH_INJECTED_HTML_SCRIPT", "注入脚本/iframe/事件属性", matchedLine(content, it))
        }

        // 2. 正则炸弹 / 嵌套量词 → Drop
        GateSignatures.regexBombRegexes.firstOrNull { it.containsMatchIn(content) }?.let {
            return drop(ctx, "CH_REGEX_BOMB", "正则炸弹嵌套量词", matchedLine(content, it))
        }

        // 3. 推广水印段落（逐行定位，证据取命中行）→ Drop
        content.lines().firstNotNullOfOrNull { line ->
            GateSignatures.promoParagraphRegexes.firstOrNull { it.containsMatchIn(line) }?.let { line }
        }?.let {
            return drop(ctx, "CH_AD_PROMO_PARAGRAPH", "推广水印段落", it)
        }

        // 4. 混淆 / 超长无意义串（无 CJK 的长 blob 或单字符重复炸弹）→ Drop
        findGibberish(content)?.let {
            return drop(ctx, "CH_GIBBERISH_BLOB", "混淆超长无意义串", it)
        }

        // 5. 跳转中间页文案 → Review
        content.lines().firstNotNullOfOrNull { line ->
            GateSignatures.jumpCopyRegexes.firstOrNull { it.containsMatchIn(line) }?.let { line }
        }?.let {
            return review(ctx, "CH_JUMP_PAGE_COPY", "跳转中间页文案", it)
        }

        // 6. 超长单行（无停顿的长串）→ Review
        content.lines().firstOrNull { it.length >= LONG_LINE_CHARS }?.let {
            return review(ctx, "CH_LONG_LINE", "超长单行", it)
        }

        return null
    }

    private val gibberishBlobRegex = Regex("[A-Za-z0-9+/=_-]{80,}")
    private val gibberishRepeatRegex = Regex("(.)\\1{39,}")

    private fun findGibberish(content: String): String? {
        content.lines().forEach { line ->
            val hasCjk = line.any { it.code in 0x4E00..0x9FFF }
            if (hasCjk) return@forEach
            gibberishBlobRegex.find(line)?.let { return it.value }
            gibberishRepeatRegex.find(line)?.let { return it.value }
        }
        return null
    }

    private fun matchedLine(content: String, regex: Regex): String =
        content.lines().firstOrNull { regex.containsMatchIn(it) } ?: content

    // endregion

    // region IMAGE_URL

    override fun siftImageUrl(ctx: ContentGate.Context, url: String): ContentGate.Verdict {
        if (whitelistChecker(ContentGate.Kind.IMAGE_URL, url)) {
            return ContentGate.Verdict.Allow(url)
        }
        if (url.isBlank()) return reviewFallback(ctx, url)

        val trimmed = url.trim()
        val scheme = trimmed.lowercase().substringBefore(':')
        when {
            scheme in GateSignatures.blockedSchemes ->
                return drop(ctx, "IM_BLOCKED_SCHEME", "非图片协议注入", trimmed)
            scheme == "data" ->
                // data: 内联图是正常漫画内联资源，放行。
                return ContentGate.Verdict.Allow(trimmed)
        }

        val host = hostOf(trimmed)
        if (isAdDomain(host)) {
            return drop(ctx, "IM_AD_DOMAIN", "已知广告投放域名", trimmed)
        }

        val tokens = pathTokens(trimmed)
        val query = queryParams(trimmed)
        val sizeInUrl = GateSignatures.adBannerSizes.any { trimmed.contains(it, true) }
        val strongToken = tokens.intersect(GateSignatures.strongAdTokens).isNotEmpty() ||
            query.keys.intersect(GateSignatures.strongAdTokens).isNotEmpty()
        val adQueryValue = query.values.any { v ->
            pathTokens(v).intersect(GateSignatures.strongAdTokens).isNotEmpty()
        }

        when {
            // 强广告 token + 横幅尺寸 / 广告参数：明确广告位 → Drop
            strongToken && (sizeInUrl || adQueryValue) ->
                return drop(ctx, "IM_AD_BANNER_TOKEN", "广告横幅文件名/参数", trimmed)
            // 单独强 token 或单独横幅尺寸：疑似广告位 → Review
            strongToken || sizeInUrl ->
                return review(ctx, "IM_AD_BANNER_WEAK", "疑似广告横幅特征", trimmed)
        }

        if (GateSignatures.placeholderMarkers.any { trimmed.contains(it, true) }) {
            return review(ctx, "IM_PLACEHOLDER", "占位/空白图", trimmed)
        }

        if (hasRedirectChain(trimmed) || isShortLink(host)) {
            return review(ctx, "IM_SUSPECT_REDIRECT", "可疑重定向链/短链", trimmed)
        }

        return ContentGate.Verdict.Allow(trimmed)
    }

    // endregion

    // region MEDIA_URL

    override fun siftMediaUrl(
        ctx: ContentGate.Context,
        url: String,
        probe: ContentGate.MediaProbe,
    ): ContentGate.Verdict {
        if (whitelistChecker(ContentGate.Kind.MEDIA_URL, url)) {
            return ContentGate.Verdict.Allow(url)
        }
        if (url.isBlank()) return reviewFallback(ctx, url)

        val trimmed = url.trim()

        // 播放列表正文（入参本身就是 m3u8 文本、不是 URL）必须先于协议校验判定：
        // 整段文本不带 scheme，若先过协议分支会被误判成未知协议 Review，漏掉夹带广告段的 Drop。
        if (containsAdPlaylistSegment(trimmed)) {
            return drop(ctx, "MD_AD_SEGMENT", "m3u8夹带广告段", trimmed)
        }

        val scheme = trimmed.lowercase().substringBefore(':')
        when {
            scheme in GateSignatures.blockedSchemes ->
                return drop(ctx, "MD_BLOCKED_SCHEME", "注入非http(s)协议", trimmed)
            scheme == "data" ->
                return review(ctx, "MD_BLOCKED_SCHEME", "data协议媒体地址", trimmed)
            scheme !in listOf("http", "https", "") ->
                return review(ctx, "MD_UNKNOWN_PROTOCOL", "未知播放协议", trimmed)
        }

        val host = hostOf(trimmed)
        val tokens = pathTokens(trimmed) + queryParams(trimmed).keys
        val adToken = tokens.intersect(GateSignatures.strongAdTokens).isNotEmpty()
        val originHost = hostOf(ctx.bookUrl.ifBlank { ctx.bookOrigin })
        val crossDomain = originHost != null && host != null &&
            host != originHost && !host.endsWith(".$originHost")
        val adSignal = adToken || isAdDomain(host) || crossDomain

        // 已知广告投放域名（媒体流地址）→ Drop
        if (isAdDomain(host)) {
            return drop(ctx, "MD_AD_DOMAIN", "已知广告投放域名", trimmed)
        }

        when {
            // 广告 token + 跨域 / 切片后缀：明确插播广告切片 → Drop
            adToken && (crossDomain || trimmed.contains(".m3u8", true) || trimmed.contains(".ts", true)) ->
                return drop(ctx, "MD_AD_SEGMENT", "插播广告切片", trimmed)
            adToken ->
                return review(ctx, "MD_AD_SEGMENT", "疑似广告切片路径", trimmed)
        }

        // 多层跳转链（URL 静态解析跳转参数层数）→ Review
        if (redirectHops(trimmed) >= GateSignatures.deepRedirectHops) {
            return review(ctx, "MD_DEEP_REDIRECT_CHAIN", "多层跳转链地址", trimmed)
        }

        if (GateSignatures.mediaJumpTokens.any {
                host?.contains(it, true) == true || tokens.contains(it)
            } || hasRedirectChain(trimmed)) {
            return review(ctx, "MD_JUMP_PAGE_URL", "跳转中间页地址", trimmed)
        }

        // 短切片广告：仅当既有播放器采样到时长（probe.durationMs 非空）才判定；
        // 时长未知回落原判定，绝不放宽成 Allow。
        val durationMs = probe.durationMs
        if (durationMs != null && durationMs <= GateSignatures.adClipMaxMs && adSignal) {
            return drop(ctx, "MD_SHORT_AD_CLIP", "短切片广告（时长≤阈值）", trimmed)
        }

        return ContentGate.Verdict.Allow(trimmed)
    }

    private fun containsAdPlaylistSegment(text: String): Boolean {
        if (!text.contains("#EXTINF", true) && !text.contains("#EXT-X-", true)) return false
        return text.contains("#EXT-X-AD", true) ||
            Regex("#EXTINF[^\\n]*(ads?|advert|sponsor|promo)", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    // endregion

    // region 纯 URL 工具（不发起连接，仅构造 URL 解析）

    private fun hostOf(raw: String): String? = runCatching {
        URL(raw.trim()).host?.lowercase()?.trim('.')
    }.getOrNull()

    private fun isAdDomain(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        return GateSignatures.adDomains.any { host == it || host.endsWith(".$it") }
    }

    private fun isShortLink(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        return GateSignatures.shortLinkHosts.any { host == it || host.endsWith(".$it") }
    }

    private fun pathTokens(raw: String): Set<String> {
        val target = runCatching { URL(raw.trim()).path }.getOrNull() ?: raw
        return target.lowercase()
            .split('/', '_', '-', '.', '?', '=', '&', '%')
            .filter { it.isNotBlank() }
            .toSet()
    }

    private fun queryParams(raw: String): Map<String, String> {
        val query = runCatching { URL(raw.trim()).query }.getOrNull() ?: return emptyMap()
        return query.split('&').mapNotNull { pair ->
            val k = pair.substringBefore('=').lowercase()
            val v = pair.substringAfter('=', "")
            if (k.isBlank()) null else k to v
        }.toMap()
    }

    private fun hasRedirectChain(url: String): Boolean {
        val query = queryParams(url)
        return query.keys.any { it in GateSignatures.redirectParams } &&
            query.any { (_, v) -> v.startsWith("http", true) }
    }

    /** 跳转链层数：URL query 中命中跳转参数名的个数（静态解析，不跟随跳转）。 */
    private fun redirectHops(url: String): Int =
        queryParams(url).keys.count { it in GateSignatures.redirectParams }

    // endregion

    // region 证据与分级构造

    private fun evidence(ctx: ContentGate.Context, ruleId: String, ruleName: String, excerpt: String) =
        ContentGate.buildEvidence(
            kind = ctx.kind,
            sourceUrl = ctx.chapterUrl,
            excerpt = excerpt,
            ruleId = ruleId,
            ruleName = ruleName,
        )

    private fun drop(ctx: ContentGate.Context, ruleId: String, ruleName: String, excerpt: String) =
        ContentGate.Verdict.Drop(ruleName, evidence(ctx, ruleId, ruleName, excerpt))

    private fun review(ctx: ContentGate.Context, ruleId: String, ruleName: String, excerpt: String) =
        ContentGate.Verdict.Review(ruleName, evidence(ctx, ruleId, ruleName, excerpt))

    // 显式声明返回类型：块体函数末句是 review(...) 时 Kotlin 会推成 Unit，
    // 调用侧 `return reviewFallback(...)` 就会报 "expected Verdict, actual Unit"（本轮 CI 三条红的根因）。
    private fun reviewFallback(ctx: ContentGate.Context, content: String): ContentGate.Verdict {
        val ruleName = "未识别内容，默认待复核"
        // 空白内容无原文可截：证据片段回落规则名，保证 Review 必带非空片段（R20 §1.1 证据口径）。
        return review(ctx, "GATE_FALLBACK_REVIEW", ruleName, content.ifBlank { ruleName })
    }

    // endregion

    private companion object {
        /** 单行超过该长度视为超长单行（正常正文一行不会到这个量级）。 */
        const val LONG_LINE_CHARS = 2000
    }
}
