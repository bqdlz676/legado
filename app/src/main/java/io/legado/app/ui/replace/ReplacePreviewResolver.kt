package io.legado.app.ui.replace

import kotlin.text.MatchResult
import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * 多规则命中预览解析纯函数：校验 → 扫描 → 重叠裁决 → 替换后文本展开（无状态、零平台依赖）。
 *
 * 为什么存在：把「一批规则在正文上定位命中区间、给出替换后文本、标出重叠冲突」从 ViewModel 抽成
 * 无状态纯函数——同一输入两次调用结论逐字段一致（幂等）；不联网、不读时钟、不持有可变状态、
 * 不回写输入规则与正文，可在单测里逐分支推演。
 *
 * 〔解析口径，前置闸在前，任一闸命中即整批拒绝，不在半应用状态上返回〕
 * - 正文为空 → [ReplacePreviewRejectReason.EMPTY_TEXT]；
 * - 规则列表为空 → [ReplacePreviewRejectReason.EMPTY_RULE_SET]；
 * - 规则条数超 [ReplacePreviewHitLimits.MAX_RULE_COUNT] → [ReplacePreviewRejectReason.RULE_COUNT_EXCEEDED]；
 * - 优先级越界（合法区间 [ReplacePreviewHitLimits.MIN_PRIORITY]..[ReplacePreviewHitLimits.MAX_PRIORITY]）
 *   → [ReplacePreviewRejectReason.ILLEGAL_PRIORITY]；
 * - 模式为空白串 → [ReplacePreviewRejectReason.BLANK_PATTERN]；
 * - 正则编译失败 → [ReplacePreviewRejectReason.INVALID_REGEX]，不退回字面串兜底；
 * - 替换串引用组号超过捕获组数 → [ReplacePreviewRejectReason.UNRESOLVABLE_BACKREF]；
 * - 全部合法规则零命中 → [ReplacePreviewRejectReason.NO_MATCH]；
 * - 命中总数超扫描上限 → [ReplacePreviewRejectReason.HIT_LIMIT_EXCEEDED]，记真实总数。
 *
 * 〔重叠裁决〕跨规则区间相交即记冲突对：优先级高者保留；同优先级取序号小者；被压规则记入冲突对，
 * 其命中不进入替换后文本。同规则自身多段互不构成规则间冲突。
 *
 * 〔纯度边界〕本件只做预览留痕与文本对照；不执行落库替换、不接渲染高亮、不接导出与 Compose。
 * 真实正文替换执行归内核 `core/rule/CleanRuleMatcher.kt`；执行序与环替换归 [ReplaceRuleArbiter]。
 */
object ReplacePreviewResolver {

    /** 替换串反向引用扫描：`${n}` 花括号写法与 `$n` 简写写法；组号交 [maxBackref] 提取。 */
    private val REF_PATTERN: Pattern = Pattern.compile("""\$\{(\d+)\}|\$(\d+)""")

    /**
     * 解析入口：纯函数，输入正文、规则列表与扫描上限，输出预览成功态或显式拒绝态；不修改入参。
     *
     * @param text 待扫描正文（只读）
     * @param rules 待预览规则列表（只读）；序号、模式、替换串、优先级随规则回挂
     * @param hitLimit 命中段扫描上限（段数，含本值）；超过即整批拒绝，须 ≥ 1
     * @return [ReplacePreviewHitState.Previewed]（命中区间 + 替换后文本 + 冲突对）或带原因码的拒绝态
     */
    fun resolve(
        text: String,
        rules: List<ReplacePreviewHitRule>,
        hitLimit: Int = ReplacePreviewHitLimits.MAX_PREVIEW_HITS,
    ): ReplacePreviewHitState {
        if (text.isEmpty()) {
            return ReplacePreviewHitState.Rejected(
                reason = ReplacePreviewRejectReason.EMPTY_TEXT,
                detail = "正文为空，无可扫描对象",
            )
        }
        if (rules.isEmpty()) {
            return ReplacePreviewHitState.Rejected(
                reason = ReplacePreviewRejectReason.EMPTY_RULE_SET,
                detail = "规则列表为空，无预览规则",
            )
        }
        if (rules.size > ReplacePreviewHitLimits.MAX_RULE_COUNT) {
            return ReplacePreviewHitState.Rejected(
                reason = ReplacePreviewRejectReason.RULE_COUNT_EXCEEDED,
                detail = "规则 ${rules.size} 条超上限 ${ReplacePreviewHitLimits.MAX_RULE_COUNT}，整批拒绝",
            )
        }

        val illegalPriority = rules.firstOrNull {
            it.priority < ReplacePreviewHitLimits.MIN_PRIORITY ||
                it.priority > ReplacePreviewHitLimits.MAX_PRIORITY
        }
        if (illegalPriority != null) {
            return ReplacePreviewHitState.Rejected(
                reason = ReplacePreviewRejectReason.ILLEGAL_PRIORITY,
                detail = "规则 ${illegalPriority.seq} 优先级 ${illegalPriority.priority} 越界" +
                    "（合法区间 ${ReplacePreviewHitLimits.MIN_PRIORITY}.." +
                    "${ReplacePreviewHitLimits.MAX_PRIORITY}）",
                offendingSeq = illegalPriority.seq,
            )
        }

        val blankPattern = rules.firstOrNull { it.pattern.isBlank() }
        if (blankPattern != null) {
            return ReplacePreviewHitState.Rejected(
                reason = ReplacePreviewRejectReason.BLANK_PATTERN,
                detail = "规则 ${blankPattern.seq} 匹配模式为空白串，无扫描对象",
                offendingSeq = blankPattern.seq,
            )
        }

        val compiled = compileRules(rules)
        if (compiled.rejection != null) return compiled.rejection
        val hits = scanHits(compiled.rules, text)

        if (hits.isEmpty()) {
            return ReplacePreviewHitState.Rejected(
                reason = ReplacePreviewRejectReason.NO_MATCH,
                detail = "全部 ${rules.size} 条规则在正文内零命中",
            )
        }
        if (hits.size > hitLimit) {
            return ReplacePreviewHitState.Rejected(
                reason = ReplacePreviewRejectReason.HIT_LIMIT_EXCEEDED,
                detail = "命中 ${hits.size} 段超扫描上限 $hitLimit，整批拒绝",
            )
        }

        val conflicts = findConflicts(hits)
        val loserSeqs = conflicts.map { it.loserSeq }.toSet()
        val retained = hits.filter { it.ruleSeq !in loserSeqs }
            .sortedWith(compareBy({ it.start }, { it.end }))
        val replacedText = renderReplacement(text, retained)

        return ReplacePreviewHitState.Previewed(
            hits = retained.map { it.toInterval() },
            replacedText = replacedText,
            conflicts = conflicts,
            totalHits = hits.size,
        )
    }

    /** 编译逐条规则：正则编译失败落非法正则拒绝态；反向引用越界落引用不可解析拒绝态；否则回编译结果。 */
    private fun compileRules(
        rules: List<ReplacePreviewHitRule>,
    ): CompileOutcome {
        val compiled = ArrayList<CompiledRule>(rules.size)
        for (rule in rules) {
            if (!rule.isRegex) {
                compiled.add(CompiledRule(rule, regex = null))
                continue
            }
            val regex = runCatching { rule.pattern.toRegex() }.getOrNull()
                ?: return CompileOutcome(
                    rules = emptyList(),
                    rejection = ReplacePreviewHitState.Rejected(
                        reason = ReplacePreviewRejectReason.INVALID_REGEX,
                        detail = "规则 ${rule.seq} 正则模式编译失败",
                        offendingSeq = rule.seq,
                    ),
                )
            val groupCount = regex.toPattern().matcher("").groupCount()
            val badRef = maxBackref(rule.replacement)
            if (badRef != null && badRef > groupCount) {
                return CompileOutcome(
                    rules = emptyList(),
                    rejection = ReplacePreviewHitState.Rejected(
                        reason = ReplacePreviewRejectReason.UNRESOLVABLE_BACKREF,
                        detail = "规则 ${rule.seq} 替换串引用组号 $badRef 超过正则捕获组数 $groupCount",
                        offendingSeq = rule.seq,
                    ),
                )
            }
            compiled.add(CompiledRule(rule, regex))
        }
        return CompileOutcome(compiled, rejection = null)
    }

    /** 字面扫描：非重叠顺序命中，元字符按普通字符处理；正则扫描：findAll 全量命中。 */
    private fun scanHits(
        compiled: List<CompiledRule>,
        text: String,
    ): List<ScannedHit> {
        val hits = mutableListOf<ScannedHit>()
        for (entry in compiled) {
            val rule = entry.rule
            if (entry.regex == null) {
                var index = 0
                while (index <= text.length) {
                    val start = text.indexOf(rule.pattern, index)
                    if (start < 0) break
                    val end = start + rule.pattern.length
                    hits.add(
                        ScannedHit(
                            ruleSeq = rule.seq,
                            priority = rule.priority,
                            start = start,
                            end = end,
                            matchedText = text.substring(start, end),
                            replacedText = rule.replacement,
                        ),
                    )
                    index = end
                }
            } else {
                entry.regex.findAll(text).forEach { match ->
                    hits.add(
                        ScannedHit(
                            ruleSeq = rule.seq,
                            priority = rule.priority,
                            start = match.range.first,
                            end = match.range.last + 1,
                            matchedText = match.value,
                            replacedText = substitute(match, rule.replacement),
                        ),
                    )
                }
            }
        }
        return hits
    }

    /**
     * 跨规则区间两两比对：半开区间 [start, end) 相交即记冲突对；同规则自身多段不构成规则间冲突。
     * 裁决键：优先级降序，同优先级序号升序；冲突对按优先方序号、重叠段起始稳定排列。
     */
    private fun findConflicts(hits: List<ScannedHit>): List<ReplacePreviewConflictPair> {
        val conflicts = mutableListOf<ReplacePreviewConflictPair>()
        for (i in hits.indices) {
            for (j in i + 1 until hits.size) {
                val a = hits[i]
                val b = hits[j]
                if (a.ruleSeq == b.ruleSeq) continue
                if (!overlaps(a, b)) continue
                val winner = if (a.priority > b.priority ||
                    (a.priority == b.priority && a.ruleSeq <= b.ruleSeq)
                ) {
                    a
                } else {
                    b
                }
                val loser = if (winner === a) b else a
                conflicts.add(
                    ReplacePreviewConflictPair(
                        winnerSeq = winner.ruleSeq,
                        loserSeq = loser.ruleSeq,
                        overlapStart = maxOf(a.start, b.start),
                        overlapEnd = minOf(a.end, b.end),
                    ),
                )
            }
        }
        return conflicts.sortedWith(
            compareBy({ it.winnerSeq }, { it.overlapStart }),
        )
    }

    /** 区间相交判定：半开区间相交当且仅当双方起点都小于对方终点。 */
    private fun overlaps(a: ScannedHit, b: ScannedHit): Boolean =
        a.start < b.end && b.start < a.end

    /** 按保留命中在正文上展开替换后文本：命中间隙原样保留，命中段写展开后的替换文本。 */
    private fun renderReplacement(
        text: String,
        retained: List<ScannedHit>,
    ): String {
        val buffer = StringBuilder()
        var cursor = 0
        for (hit in retained) {
            if (hit.start < cursor) continue
            buffer.append(text, cursor, hit.start)
            buffer.append(hit.replacedText)
            cursor = hit.end
        }
        buffer.append(text, cursor, text.length)
        return buffer.toString()
    }

    /** 提取替换串内最大引用组号；无引用写法返回 `null`。 */
    private fun maxBackref(replacement: String): Int? {
        val matcher = REF_PATTERN.matcher(replacement)
        var max: Int? = null
        while (matcher.find()) {
            val ref = (matcher.group(1) ?: matcher.group(2)).toInt()
            max = if (max == null) ref else maxOf(max, ref)
        }
        return max
    }

    /** 按匹配结果展开反向引用：`$0` / `${0}` 取整段命中，`$n` 取第 n 个捕获组；缺组按空串处理。 */
    private fun substitute(match: MatchResult, replacement: String): String {
        val matcher = REF_PATTERN.matcher(replacement)
        val buffer = StringBuffer()
        while (matcher.find()) {
            val ref = (matcher.group(1) ?: matcher.group(2)).toInt()
            val value = if (ref == 0) {
                match.value
            } else {
                match.groups[ref]?.value.orEmpty()
            }
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(value))
        }
        matcher.appendTail(buffer)
        return buffer.toString()
    }

    /** 编译结果：通过时持规则条目清单；任一闸失败时持对应拒绝态，规则清单为空。 */
    private data class CompileOutcome(
        val rules: List<CompiledRule>,
        val rejection: ReplacePreviewHitState.Rejected?,
    )

    /** 编译后的规则条目：正则规则持编译结果，字面规则 `regex` 为 `null`。 */
    private data class CompiledRule(
        val rule: ReplacePreviewHitRule,
        val regex: Regex?,
    )

    /** 扫描后的命中条目：携带裁决权重，供冲突比对与区间展开。 */
    private data class ScannedHit(
        val ruleSeq: Int,
        val priority: Int,
        val start: Int,
        val end: Int,
        val matchedText: String,
        val replacedText: String,
    ) {
        /** 转为对外留痕区间：丢弃裁决权重，只回挂预览视图所需字段。 */
        fun toInterval() = ReplacePreviewHitInterval(
            ruleSeq = ruleSeq,
            start = start,
            end = end,
            matchedText = matchedText,
            replacedText = replacedText,
        )
    }
}
