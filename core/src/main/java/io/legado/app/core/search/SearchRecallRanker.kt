package io.legado.app.core.search

/**
 * 书库检索「召回扩展与相关度排序」纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：搜索框拿到用户手敲串后，要从调用方传入的书库候选条目里先召回、再按
 * 相关度排序。[QueryNormalizer] 只做查询串表层规整，[SearchHistoryPlanner] 只做历史
 * 点击流归并，都不判分不排序；典籍正文命中排序归 `core.compute.SearchHitRanker`，对象是
 * 正文命中区间而非书库条目。本件补齐书库条目这一层：标题 / 作者 / 标签 / 别名四字段识别
 * 五类命中，逐维打分、去重叠加、稳定排序并留痕裁剪。
 *
 * 〔打分口径〕命中原因按优先级：精确包含 [MatchReason.EXACT_CONTAIN] → 前缀
 * [MatchReason.PREFIX] → 拼音首字母 [MatchReason.PINYIN_INITIAL] → 形近 / 错字纠正
 * [MatchReason.GLYPH_CORRECTION] → 子序列 [MatchReason.SUBSEQUENCE]。同一字段只取
 * 最高优先级一类计分，不在同字段重复叠加；跨字段命中分别计分后累加，原因集合跨字段并集。
 * 字段权重 标题 > 作者 > 别名 > 标签；原因权重 精确 > 前缀 > 拼音 > 纠正 > 子序列。
 * 字段分 = 字段权重 × 原因权重，总分 = 各字段分之和；分数只用于相对排序，不映射展示分。
 *
 * 〔边界〕纯函数：同输入两次调用逐字段一致；不读时钟 / 网络 / 文件、不建持久索引。空查询、
 * 纯空格、候选为空、超长查询、配置非法全部走 sealed 显式分支，禁 `null` 兜底、禁抛异常。
 * 查询串里的正则元字符按字面比较，绝不进入正则解释。
 */
object SearchRecallRanker {

    // ---- 参数与权重常量（集中一处；取值依据见各条注释） ----

    /** 查询串最大字符数；超出落 [RecallResult.Unacceptable]。兜底：切片-13 未给上限，200 字足以覆盖书名 / 作者 / 正文句，超长多为粘贴噪声。 */
    const val MAX_QUERY_LENGTH: Int = 200

    /** 默认召回条数上限。兜底：常见搜索结果 10–30 条取 20 折中；切片-13 未点名。 */
    const val DEFAULT_MAX_RESULTS: Int = 20

    private const val WEIGHT_TITLE: Float = 1.0f   // 标题：书名是最强相关信号，基准 1.0
    private const val WEIGHT_AUTHOR: Float = 0.8f // 作者：相关度次之
    private const val WEIGHT_ALIAS: Float = 0.7f  // 别名：标题补充入口
    private const val WEIGHT_TAG: Float = 0.5f     // 标签：命中最弱

    private const val REASON_EXACT_CONTAIN: Float = 1.0f    // 精确包含：整词相等，满分
    private const val REASON_PREFIX: Float = 0.85f          // 前缀：开头但不等
    private const val REASON_PINYIN_INITIAL: Float = 0.7f // 拼音缩写，低于字面命中
    private const val REASON_GLYPH_CORRECTION: Float = 0.6f // 容错命中带不确定性
    private const val REASON_SUBSEQUENCE: Float = 0.35f    // 字符散见，相关度最弱

    /** 纠错最小词长；短于该长度不做错字容错。兜底：单字相近噪声太大。 */
    private const val CORRECTION_MIN_LENGTH: Int = 2

    /** 拼音首字母小常量表：常用书名 / 人名汉字 → 首字母；未收录字跳过不猜读音，全量库另单扩充。 */
    private val PINYIN_INITIAL: Map<Char, Char> = mapOf(
        '红' to 'h', '楼' to 'l', '梦' to 'm', '三' to 's', '国' to 'g',
        '演' to 'y', '义' to 'y', '水' to 's', '浒' to 'h', '传' to 'c',
        '西' to 'x', '游' to 'y', '记' to 'j', '聊' to 'l', '斋' to 'z',
        '志' to 'z', '异' to 'y', '儒' to 'r', '林' to 'l', '外' to 'w',
        '史' to 's', '厢' to 'x', '山' to 's', '海' to 'h', '经' to 'j',
        '诗' to 's', '词' to 'c', '论' to 'l', '语' to 'y', '孟' to 'm',
        '庄' to 'z', '子' to 'z', '韩' to 'h', '非' to 'f', '屈' to 'q',
        '原' to 'y', '李' to 'l', '杜' to 'd', '白' to 'b', '苏' to 's',
        '东' to 'd', '坡' to 'p', '武' to 'w', '松' to 's', '清' to 'q',
        '明' to 'm', '通' to 't', '俗' to 's', '唐' to 't', '宋' to 's',
        '元' to 'y',
    )

    /** 形近字双向小表；未收录形近关系交给等长编辑距离 1，不靠残缺表猜。 */
    private val CONFUSABLE: Map<Char, Char> = buildConfusable()

    /**
     * 召回入口：命中识别、逐维打分、稳定排序与上限裁剪。
     *
     * @param raw 用户原始检索串；`null` 按空查询态处理（结论字段不出现 `null`）
     * @param candidates 调用方传入的候选条目；顺序即同分兜底次序，本件不改写入参
     * @param maxResults 召回条数上限；0 表示全部进丢弃明细，< 0 属非法配置
     * @return [RecallResult.Matched] / [RecallResult.EmptyQuery] / [RecallResult.EmptyCandidates] / [RecallResult.Unacceptable]
     */
    fun recall(
        raw: String?,
        candidates: List<BookEntry>,
        maxResults: Int = DEFAULT_MAX_RESULTS,
    ): RecallResult {
        if (maxResults < 0) {
            return RecallResult.Unacceptable("召回条数上限非法：maxResults=$maxResults（须 ≥ 0）")
        }
        if (raw == null) return RecallResult.EmptyQuery(raw = "", reason = "输入为 null，按空查询处理")
        if (raw.length > MAX_QUERY_LENGTH) {
            return RecallResult.Unacceptable("查询串 ${raw.length} 字符，超过上限 $MAX_QUERY_LENGTH")
        }
        if (candidates.isEmpty()) return RecallResult.EmptyCandidates("候选条目为空，无书可召回")

        val folded = fold(raw)
        if (folded.isBlank()) return RecallResult.EmptyQuery(raw = raw, reason = "折叠裁剪后整串为空白")
        val terms = splitTerms(folded)
        if (terms.isEmpty()) return RecallResult.EmptyQuery(raw = raw, reason = "未切出任何可检索词项")

        val matched = mutableListOf<Scored>()
        val dropped = mutableListOf<DroppedCandidate>()
        candidates.forEachIndexed { index, book ->
            when (val scored = scoreCandidate(book, terms, index)) {
                null -> dropped += DroppedCandidate(
                    candidate = book,
                    reason = DropReason.NO_MATCH,
                    detail = "标题 / 作者 / 标签 / 别名均未命中任何词项",
                )
                else -> matched += scored
            }
        }

        // 稳定排序：总分降序；同分按入参原始次序升序兜底，杜绝集合遍历顺序抖动。
        matched.sortWith(
            compareByDescending<Scored> { it.entry.totalScore }.thenBy { it.originIndex },
        )

        // 上限裁剪：尾部条目整体进丢弃明细留痕，不静默丢。
        val kept: List<Scored>
        if (matched.size > maxResults) {
            kept = matched.take(maxResults)
            matched.drop(maxResults).forEachIndexed { offset, scored ->
                dropped += DroppedCandidate(
                    candidate = scored.entry.candidate,
                    reason = DropReason.EXCEEDS_LIMIT,
                    detail = "排序后第 ${maxResults + offset + 1} 条超上限 $maxResults",
                )
            }
        } else {
            kept = matched
        }

        return RecallResult.Matched(
            entries = kept.map { it.entry },
            dropped = dropped,
            totalScanned = candidates.size,
        )
    }

    /** 单条候选打分：四字段各取最高优先级命中原因计分；无任何命中返回 `null`。 */
    private fun scoreCandidate(book: BookEntry, terms: List<String>, originIndex: Int): Scored? {
        val reasons = linkedSetOf<MatchReason>()
        val dimensionScores = linkedMapOf<MatchField, Float>()
        var corrected = false

        val fields: List<Pair<MatchField, String>> = listOf(
            MatchField.TITLE to book.title,
            MatchField.AUTHOR to book.author,
            MatchField.ALIAS to book.aliases.joinToString(" "),
            MatchField.TAG to book.tags.joinToString(" "),
        )
        for ((field, rawText) in fields) {
            val text = fold(rawText)
            if (text.isEmpty()) continue
            val reason = bestReason(terms, text) ?: continue
            reasons += reason
            if (reason == MatchReason.GLYPH_CORRECTION) corrected = true
            dimensionScores[field] = fieldWeight(field) * reasonWeight(reason)
        }
        if (dimensionScores.isEmpty()) return null

        val total = dimensionScores.values.reduce { acc, value -> acc + value }
        val entry = RecalledEntry(
            candidate = book,
            totalScore = total,
            dimensionScores = dimensionScores.toMap(),
            reasons = reasons.toSet(),
            corrected = corrected,
        )
        return Scored(entry = entry, originIndex = originIndex)
    }

    /** 按原因优先级返回字段文本上命中的第一类原因；全不命中返回 `null`。 */
    private fun bestReason(terms: List<String>, text: String): MatchReason? {
        for (reason in MatchReason.entries) {
            if (terms.any { term -> matchesReason(reason, term, text) }) return reason
        }
        return null
    }

    /** 单类原因判定分发；各判定只做字面比较，不构造正则。 */
    private fun matchesReason(reason: MatchReason, term: String, text: String): Boolean = when (reason) {
        MatchReason.EXACT_CONTAIN -> exactContain(term, text)
        MatchReason.PREFIX -> prefix(term, text)
        MatchReason.PINYIN_INITIAL -> pinyinInitial(term, text)
        MatchReason.GLYPH_CORRECTION -> correction(term, text)
        MatchReason.SUBSEQUENCE -> subsequence(term, text)
    }

    /** 精确包含：字段文本与查询串完全相等（整词精确命中）。 */
    private fun exactContain(term: String, text: String): Boolean =
        term.isNotEmpty() && term == text

    /** 前缀：开头且不与词项完全相等（相等已归精确包含）。 */
    private fun prefix(term: String, text: String): Boolean =
        term.isNotEmpty() && text.startsWith(term) && text != term

    /** 拼音首字母：词项纯拉丁字母，且字段首字母序列包含该词项。 */
    private fun pinyinInitial(term: String, text: String): Boolean =
        term.isNotEmpty() && term.all { it in 'a'..'z' } && initialsOf(text).contains(term)

    /** 形近 / 错字：词项与字段任一空白分词构成形近对或等长编辑距离 1；短词不做容错。 */
    private fun correction(term: String, text: String): Boolean {
        if (term.length < CORRECTION_MIN_LENGTH) return false
        return text.split(' ').any { token ->
            token.length >= CORRECTION_MIN_LENGTH &&
                (confusableOne(term, token) || substitutionOne(term, token))
        }
    }

    /** 子序列：词项字符按顺序散见于字段文本，不要求连续。 */
    private fun subsequence(term: String, text: String): Boolean {
        if (term.isEmpty()) return false
        var cursor = 0
        for (ch in text) {
            if (cursor < term.length && ch == term[cursor]) cursor++
        }
        return cursor == term.length
    }

    /** 字段首字母序列：拉丁字母原样保留，CJK 查小表取首字母，未收录字跳过。 */
    private fun initialsOf(text: String): String {
        val builder = StringBuilder(text.length)
        for (ch in text) {
            when {
                ch in 'a'..'z' -> builder.append(ch)
                PINYIN_INITIAL[ch] != null -> builder.append(PINYIN_INITIAL[ch])
                else -> Unit
            }
        }
        return builder.toString()
    }

    /** 形近字一对一替换：等长串仅一位不同，该位互为形近字，其余位全等。 */
    private fun confusableOne(a: String, b: String): Boolean {
        if (a.length != b.length || a == b) return false
        var diff = 0
        for (i in a.indices) {
            if (a[i] != b[i]) {
                if (diff > 0) return false
                diff++
                if (CONFUSABLE[a[i]] != b[i] && CONFUSABLE[b[i]] != a[i]) return false
            }
        }
        return diff == 1
    }

    /** 等长编辑距离 1：仅一位替换。增删一字与子序列边界重叠，不纳入纠错以免原因串扰（兜底口径）。 */
    private fun substitutionOne(a: String, b: String): Boolean {
        if (a.length != b.length || a == b) return false
        var diff = 0
        for (i in a.indices) {
            if (a[i] != b[i]) {
                diff++
                if (diff > 1) return false
            }
        }
        return diff == 1
    }

    /** 表层折叠：全角 ASCII / 全角空格 → 半角，大小写折叠，连续空白压成一个；不做繁简与语法切分。 */
    private fun fold(input: String): String {
        val builder = StringBuilder(input.length)
        var prevSpace = false
        for (ch in input) {
            val half = when {
                ch.code in 0xFF01..0xFF5E -> Char(ch.code - 0xFEE0)
                ch == '　' -> ' '
                else -> ch
            }
            val lower = half.lowercaseChar()
            if (lower.isWhitespace()) {
                if (!prevSpace) builder.append(' ')
                prevSpace = true
            } else {
                builder.append(lower)
                prevSpace = false
            }
        }
        return builder.toString().trim()
    }

    /** 按空白切词项；折叠后空白已压成单个，逐段累积非空白字符。 */
    private fun splitTerms(text: String): List<String> {
        val terms = mutableListOf<String>()
        val builder = StringBuilder()
        for (ch in text) {
            if (ch.isWhitespace()) {
                if (builder.isNotEmpty()) {
                    terms += builder.toString()
                    builder.clear()
                }
            } else {
                builder.append(ch)
            }
        }
        if (builder.isNotEmpty()) terms += builder.toString()
        return terms
    }

    /** 字段权重查表；新增字段须同步本表与 [scoreCandidate] 字段清单。 */
    private fun fieldWeight(field: MatchField): Float = when (field) {
        MatchField.TITLE -> WEIGHT_TITLE
        MatchField.AUTHOR -> WEIGHT_AUTHOR
        MatchField.ALIAS -> WEIGHT_ALIAS
        MatchField.TAG -> WEIGHT_TAG
    }

    /** 原因权重查表；新增原因须同步本表与 [bestReason] 优先级顺序。 */
    private fun reasonWeight(reason: MatchReason): Float = when (reason) {
        MatchReason.EXACT_CONTAIN -> REASON_EXACT_CONTAIN
        MatchReason.PREFIX -> REASON_PREFIX
        MatchReason.PINYIN_INITIAL -> REASON_PINYIN_INITIAL
        MatchReason.GLYPH_CORRECTION -> REASON_GLYPH_CORRECTION
        MatchReason.SUBSEQUENCE -> REASON_SUBSEQUENCE
    }

    /** 双向形近表构造：字对双向写入，避免查表只覆盖单方向。 */
    private fun buildConfusable(): Map<Char, Char> {
        val pairs = listOf(
            '搂' to '楼', '己' to '已', '未' to '末', '拔' to '拨', '土' to '士',
            '日' to '曰', '人' to '入', '大' to '太', '贝' to '见', '刀' to '力',
            '又' to '叉', '幻' to '幼', '味' to '昧', '侍' to '待', '钩' to '钓',
            '析' to '折', '即' to '既', '密' to '蜜', '检' to '捡', '脸' to '敛',
            '狐' to '孤', '措' to '错', '粱' to '梁', '历' to '厉', '栽' to '裁',
            '抢' to '枪', '班' to '斑',
        )
        val map = mutableMapOf<Char, Char>()
        for ((left, right) in pairs) {
            map[left] = right
            map[right] = left
        }
        return map
    }

    /** 内部打分持有件：挂原始入参下标供稳定排序兜底；不对外暴露。 */
    private data class Scored(val entry: RecalledEntry, val originIndex: Int)
}

/** 召回结论（sealed 四态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。 */
sealed interface RecallResult {

    /** 召回成功态：已排序 / 裁剪的命中条目 + 全部丢弃明细 + 扫描总数。 */
    data class Matched(
        val entries: List<RecalledEntry>,
        val dropped: List<DroppedCandidate>,
        val totalScanned: Int,
    ) : RecallResult

    /** 空查询态：`null`、全空白或未切出词项；带原始串与原因。 */
    data class EmptyQuery(val raw: String, val reason: String) : RecallResult

    /** 候选为空态：未传入任何条目；与「有候选但全部未命中」区分开。 */
    data class EmptyCandidates(val reason: String) : RecallResult

    /** 不可受理态：查询超长或上限配置非法；带非空原因，不夹取兜底。 */
    data class Unacceptable(val reason: String) : RecallResult
}

/**
 * 一条书库候选条目（纯数据，不含存储 / 平台类型）。
 *
 * @param id 候选唯一标识，调用方给定，本件不生成不去重
 * @param title 书名 / 标题，参与标题字段匹配
 * @param author 作者，参与作者字段匹配
 * @param tags 标签集合，参与标签字段匹配，空集合不报错
 * @param aliases 别名集合，参与别名字段匹配，可空
 */
data class BookEntry(
    val id: String,
    val title: String,
    val author: String,
    val tags: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
)

/**
 * 一条召回命中条目：总分 + 逐维分数 + 命中原因集合 + 是否纠正命中。
 *
 * @param candidate 命中条目本体
 * @param totalScore 总分 = 各命中字段分之和，仅用于相对排序
 * @param dimensionScores 逐维分数，键为命中字段，值为字段权重 × 原因权重
 * @param reasons 命中原因集合，跨字段并集，同一字段不重复计分
 * @param corrected 是否含形近 / 错字纠正命中，上层可据此标注「您是不是要找」
 */
data class RecalledEntry(
    val candidate: BookEntry,
    val totalScore: Float,
    val dimensionScores: Map<MatchField, Float>,
    val reasons: Set<MatchReason>,
    val corrected: Boolean,
)

/** 一条被丢弃的候选条目；原因封闭枚举，明细非空，供上层留痕或回查。 */
data class DroppedCandidate(
    val candidate: BookEntry,
    val reason: DropReason,
    val detail: String,
)

/** 命中原因封闭枚举；优先级即 [SearchRecallRanker.bestReason] 内 [MatchReason.entries] 顺序。 */
enum class MatchReason {
    /** 字段文本与查询串完全相等（整词精确命中）。 */
    EXACT_CONTAIN,
    /** 字段以查询串开头但不与查询串完全相等。 */
    PREFIX,
    /** 字段拼音首字母序列命中纯字母缩写（如 `hlm` → 红楼梦）。 */
    PINYIN_INITIAL,
    /** 形近字表或等长编辑距离 1 命中错字 / 误输（如 `红搂梦` → 红楼梦）。 */
    GLYPH_CORRECTION,
    /** 查询字符按顺序散见于字段，不要求连续。 */
    SUBSEQUENCE,
}

/** 参与打分的字段维度；新增维度须同步字段权重表与打分字段清单。 */
enum class MatchField {
    /** 标题 / 书名。 */
    TITLE,
    /** 作者。 */
    AUTHOR,
    /** 别名。 */
    ALIAS,
    /** 标签。 */
    TAG,
}

/** 丢弃原因封闭枚举；新增原因须同步裁剪 / 未命中两处留痕口径。 */
enum class DropReason {
    /** 四字段均未命中任何词项。 */
    NO_MATCH,
    /** 召回排序后超出条数上限，尾部条目被裁剪。 */
    EXCEEDS_LIMIT,
}
