package io.legado.app.help.bubble

/**
 * 常见词前缀（指称回指）解析 Provider。
 *
 * 场景：用户回看气泡链时用「前面那个词」「上一句的论语」「刚才那个典故」这类指称句再次发问，
 * 本 Provider 负责把句子拆成「指称前缀 + 正文」两段，再到调用方传入的历史词条池里锁定对应词条。
 *
 * 口径：
 * - 前缀表是封闭集（[DEICTIC_PREFIXES]），只认汉语阅读回看里的常见指称结构；新增措辞须同步补单测夹具；
 * - 前缀歧义按最长匹配收口：同一句同时落多条前缀时，取字数最长的一条（如「前面那个」优先于「前面的」）；
 * - 词条歧义按最长词条匹配收口：正文落在多条历史词条上时，裸名最长的一条直接命中；
 *   最长名次平票、或候选数超过 [MAX_DEFAULT_MATCHES]，一律转 [PrefixResolveResult.Ambiguous] 交用户点选；
 * - 所有边界（空句、只有前缀、候选池空、查无词条、前缀冲突）都走显式 sealed 分支带原因，
 *   不返回 null、不塞空列表冒充「无数据」、不凭字形猜身份。
 *
 * 本件纯内存解析，不持 Context、不接字典数据；词条来源与出处由历史词条自身携带（[PrefixEntry]）。
 */
object CommonPrefixProvider {

    /**
     * 默认可直接落「唯一命中」的候选数上限。
     *
     * 依据：气泡候选栏一屏可并列点选的条目经验上限；超出说明指称过宽，必须退回歧义让用户选，
     * 不替用户猜一条默认项。改动此值须同步复核歧义夹具的候选条数。
     */
    const val MAX_DEFAULT_MATCHES = 3

    /**
     * 指称前缀表（封闭集）。
     *
     * 依据：汉语阅读回看场景的指称结构 = 方位 / 时序限定（前面、上一句、刚才、先前、上回）+
     * 指示代词（那个、这一个）。表内条目按字数降序参与最长匹配，顺序本身不影响判定。
     */
    private val DEICTIC_PREFIXES: List<DeicticPrefix> = listOf(
        DeicticPrefix(token = "前面那个", label = "回看前一屏所查词条"),
        DeicticPrefix(token = "上一句的", label = "回看上一句所查词条"),
        DeicticPrefix(token = "之前那个", label = "回看之前所查词条"),
        DeicticPrefix(token = "刚才那个", label = "回看刚才所查词条"),
        DeicticPrefix(token = "前面的", label = "回看前面所查词条"),
        DeicticPrefix(token = "刚才的", label = "回看刚才所查词条"),
        DeicticPrefix(token = "上回的", label = "回看上回所查词条"),
        DeicticPrefix(token = "先前的", label = "回看先前所查词条"),
        DeicticPrefix(token = "那个", label = "指示回指"),
        DeicticPrefix(token = "这一个", label = "指示回指"),
    )

    /**
     * 解析一句指称发问。
     *
     * @param rawQuery 用户原句（保留原样进结果的 [PrefixResolveResult.rawQuery]，便于回显）
     * @param entries  可回指的历史词条池（通常是最近查过的词条链）；为空时返回数据不足，不猜
     */
    fun resolve(rawQuery: String, entries: List<PrefixEntry>): PrefixResolveResult {
        val normalized = BubbleSupport.cleanToken(rawQuery)

        // 边界一：整句去掉标点空白后为空，没有可解析的指称与正文。
        if (normalized.isEmpty()) {
            return PrefixResolveResult.InsufficientData(
                reason = InsufficientReason.EMPTY_QUERY,
                rawQuery = rawQuery,
            )
        }

        // 边界二：历史词条池为空，前缀再准也没有对象可回指。
        if (entries.isEmpty()) {
            return PrefixResolveResult.InsufficientData(
                reason = InsufficientReason.CANDIDATE_POOL_EMPTY,
                rawQuery = rawQuery,
            )
        }

        val prefix = DEICTIC_PREFIXES
            .sortedByDescending { it.token.length }
            .firstOrNull { normalized.startsWith(it.token) }
            ?: return PrefixResolveResult.NotFound(
                reason = NotFoundReason.PREFIX_UNKNOWN,
                rawQuery = rawQuery,
            )

        val body = normalized.removePrefix(prefix.token).trim()

        // 边界三：剥掉前缀后正文为空，即「只有指称前缀、没有指代对象」。
        if (body.isEmpty()) {
            return PrefixResolveResult.InsufficientData(
                reason = InsufficientReason.PREFIX_ONLY_NO_BODY,
                rawQuery = rawQuery,
            )
        }

        // 边界四：正文剥掉一层前缀后仍以指称前缀开头（嵌套指称 / 界面词与正文冲突），
        // 不做二次回指猜测，判冲突交上层兜底。
        if (DEICTIC_PREFIXES.any { body.startsWith(it.token) }) {
            return PrefixResolveResult.NotFound(
                reason = NotFoundReason.BODY_PREFIX_CONFLICT,
                rawQuery = rawQuery,
            )
        }

        val hits = entries
            .map { it to BubbleSupport.cleanToken(it.query) }
            .filter { (_, entryQuery) ->
                entryQuery == body || entryQuery.startsWith(body) || body.startsWith(entryQuery)
            }
            .map { it.first }

        // 边界五：前缀已识、正文在词条池里查无对应词条。
        if (hits.isEmpty()) {
            return PrefixResolveResult.NotFound(
                reason = NotFoundReason.BODY_NO_MATCH,
                rawQuery = rawQuery,
            )
        }

        val longestLength = hits.maxOf { BubbleSupport.cleanToken(it.query).length }
        val longest = hits.filter { BubbleSupport.cleanToken(it.query).length == longestLength }

        return when {
            // 候选过多：指称过宽，不默认挑一条，全量列给用户点选并标记超阈值。
            hits.size > MAX_DEFAULT_MATCHES -> PrefixResolveResult.Ambiguous(
                candidates = hits,
                prefix = prefix,
                overThreshold = true,
                rawQuery = rawQuery,
            )
            // 最长词条唯一 → 直接命中；最长名平票 → 歧义。
            longest.size == 1 -> PrefixResolveResult.Matched(
                entry = longest.first(),
                prefix = prefix,
                rawQuery = rawQuery,
            )
            else -> PrefixResolveResult.Ambiguous(
                candidates = hits,
                prefix = prefix,
                overThreshold = false,
                rawQuery = rawQuery,
            )
        }
    }
}

/**
 * 唯一命中 → 气泡内容：回指对象挂到 [BubbleContent.prefix]，供半屏 Sheet 回显「指称前缀 + 锁定词条」。
 * 歧义 / 未命中 / 数据不足分支不进本工厂，仍由上层按 [PrefixResolveResult] 各自兜底。
 */
fun matchedContent(result: PrefixResolveResult.Matched): BubbleContent {
    val entry = result.entry
    return BubbleContent(
        kind = entry.kind,
        token = entry.query,
        phonetic = null,
        headline = entry.display,
        body = "由「${result.prefix.label}」回指：${entry.display}",
        detail = "指称前缀：${result.prefix.token}（${result.prefix.label}）\n回指词条：${entry.display}",
        actions = emptyList(),
        candidates = emptyList(),
        source = "阅读回看词条链",
        prefix = entry,
    )
}

/**
 * 一条可被前缀回指的历史词条。
 *
 * @param query  裸可查名 / 主键，回传解析链重查用，不带括号装饰
 * @param display 气泡上展示的名字，可附朝代 / 类别等说明
 * @param kind   [BubbleKind] 之一，标词条类别（词 / 典故 / 人名 / 地名等）
 */
data class PrefixEntry(
    val query: String,
    val display: String,
    val kind: String,
)

/**
 * 一个指称前缀词条。
 *
 * @param token 前缀原文（如「上一句的」），参与最长前缀匹配
 * @param label 前缀含义说明，供歧义回显与界面解释用
 */
data class DeicticPrefix(val token: String, val label: String)

/** 查无对应词条的原因。 */
enum class NotFoundReason {
    /** 整句不含任何可识别的指称前缀。 */
    PREFIX_UNKNOWN,

    /** 前缀已识，正文在候选词条池中查无对应词条。 */
    BODY_NO_MATCH,

    /** 正文剥掉一层前缀后仍以指称前缀开头，嵌套指称 / 界面词与正文冲突。 */
    BODY_PREFIX_CONFLICT,
}

/** 数据不足、无法完成解析的原因。 */
enum class InsufficientReason {
    /** 查询串为空或纯空白 / 标点。 */
    EMPTY_QUERY,

    /** 命中前缀后正文为空，只有前缀没有指代对象。 */
    PREFIX_ONLY_NO_BODY,

    /** 历史词条池为空，无对象可回指。 */
    CANDIDATE_POOL_EMPTY,
}

/**
 * 前缀解析结果（sealed，边界全部显式落分支）。
 */
sealed interface PrefixResolveResult {

    /** 用户原句，结果回显与上层重查时原样带出。 */
    val rawQuery: String

    /** 唯一命中：前缀 + 正文共同锁定一条历史词条。 */
    data class Matched(
        val entry: PrefixEntry,
        val prefix: DeicticPrefix,
        override val rawQuery: String,
    ) : PrefixResolveResult

    /** 歧义：候选 ≥2（含超阈值），列候选表交用户点选；候选表非空。 */
    data class Ambiguous(
        val candidates: List<PrefixEntry>,
        val prefix: DeicticPrefix,
        /** 是否因候选数超过 [CommonPrefixProvider.MAX_DEFAULT_MATCHES] 而转歧义。 */
        val overThreshold: Boolean,
        override val rawQuery: String,
    ) : PrefixResolveResult

    /** 查无对应词条：前缀不识、正文不命中、或正文与前缀冲突。 */
    data class NotFound(
        val reason: NotFoundReason,
        override val rawQuery: String,
    ) : PrefixResolveResult

    /** 数据不足：空句 / 只有前缀无正文 / 候选池为空。 */
    data class InsufficientData(
        val reason: InsufficientReason,
        override val rawQuery: String,
    ) : PrefixResolveResult
}
