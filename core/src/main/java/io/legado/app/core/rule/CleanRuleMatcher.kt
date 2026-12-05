package io.legado.app.core.rule

import java.util.regex.Matcher
import java.util.regex.Pattern

/**
 * 站点净化规则匹配（纯规则内核，零平台依赖）。为什么归 core：书源抓到页面后按一组净化
 * 规则删 / 改标题、正文、下一章链接、替换字串里的广告水印尾巴；只依赖 `java.util.regex`，
 * 可纯 JVM 单测。本件不取网、不存规则、不读全局状态，不 import `android.*`、`androidx.*`
 * 与 `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）；抓取、
 * 持久化、多源合并归接线层，本件只对已摘出的四段文本出封闭匹配 / 替换结论。
 *
 * 〔口径冻结〕作用域四类互不相串，规则按入参顺序逐条应用，同作用域后条在前条改完的文本上续扫；
 * 规则三类：正则删除、正则替换（`$1` / `${1}` 反向引用，组号不得超捕获组数）、纯字串替换
 * （字面匹配，元字符按普通字符）。留痕含规则序、命中次数、首命中区间，同规则只留前
 * [TRACE_LIMIT] 处。边界一律落封闭 [CleanDecision]：正则非法、引用越界、无规则、空文本、
 * 命中超量（返已完成部分并标截断）；禁 `null`、禁静默降级、禁空白态。纯函数确定性：不读
 * 时钟、不改入参、不依赖哈希遍历序，同入参两次调用逐字段一致。
 */
object CleanRuleMatcher {

    /**
     * 单条规则命中留痕上限（含本值）。
     *
     * 依据：单条规则在长文里可能命中成百上千处，逐处存区间会把留痕表撑爆；超过上限后
     * 继续计数但不再留区间，回源核对看首区间 + 总数即可。阈值集中此处，分支内不散落魔法数。
     */
    const val TRACE_LIMIT: Int = 50

    /**
     * 单条规则命中总量上限（含本值；超过即判命中超量）。
     *
     * 依据：正则在病态长文 / 病态规则上扫描成本随命中数线性增长，超过上限整版截断并回传
     * 已完成部分，交接线层缩小规则范围；本件不在内部抽样降级。阈值集中此处。
     */
    const val MAX_HITS: Int = 5000

    /**
     * 规则作用域：决定该规则只扫哪一段入参，四类互不相串。
     *
     * 为什么枚举封闭：作用域漏分类一定会出现「书名规则误伤正文」这类串用，枚举 + when
     * 穷尽后编译器 / 验收都能拦住漏分支。
     */
    enum class RuleScope {
        /** 书名：只作用于书名字段入参。 */
        BOOK_TITLE,

        /** 正文：只作用于正文字段入参。 */
        BODY,

        /** 下一章链接：只作用于下一章链接字段入参。 */
        NEXT_LINK,

        /** 替换字串：只作用于替换字段入参。 */
        REPLACE,
    }

    /**
     * 规则类型封闭三态：正则删除 / 正则替换 / 纯字串替换。
     *
     * 为什么 sealed：三类规则的编译校验、扫描与替换路径各不相同，漏一类就会落静默分支；
     * 接线层按类型穷尽构造。
     */
    sealed interface RuleType {

        /** 正则删除：命中片段整体删去，不产生替换串。 */
        data class RegexDelete(val pattern: String) : RuleType

        /**
         * 正则替换：命中片段按 [replacement] 改写。
         *
         * [replacement] 走 Java 反向引用语义：`$1` / `${1}` 取第 1 个捕获组；组号
         * 必须 ≤ 正则捕获组数，越界落 [CleanDecision.ReferenceOutOfRange]。
         */
        data class RegexReplace(val pattern: String, val replacement: String) : RuleType

        /** 纯字串替换：[literal] 按字面匹配、字面替换，正则元字符（`. * + ?` 等）不具特殊含义。 */
        data class LiteralReplace(val literal: String, val replacement: String) : RuleType
    }

    /**
     * 一条净化规则（不可变纯数据；匹配函数只读它，不就地改字段）。
     *
     * @param order 规则在入参列表中的原序号（0 起始），留痕与报错回源都用它。
     * @param scope 作用域：本规则只扫对应入参。
     * @param type 规则类型：删除 / 正则替换 / 字串替换。
     */
    data class CleanRule(
        val order: Int,
        val scope: RuleScope,
        val type: RuleType,
    )

    /**
     * 单处命中区间（0 起始半开区间 `[start, end)`，相对该规则应用时所见文本）。
     *
     * 为什么留区间：接线层要能回源核对规则打在哪一段；区间基准是「本规则应用前的文本」，
     * 同作用域前序规则改写造成的位移不回填到本区间。
     *
     * @param start 命中起始下标（含）。
     * @param end 命中结束下标（不含）。
     * @param matchedText 命中片段原文。
     */
    data class MatchHit(
        val start: Int,
        val end: Int,
        val matchedText: String,
    )

    /**
     * 单条规则的命中留痕：规则序、作用域、命中总数、首命中区间、前 [TRACE_LIMIT] 处区间。
     *
     * 为什么留痕：净化不是黑盒，接线层要按规则序与区间回源核对本次删 / 换依据；未命中的
     * 规则也留一条 `hitCount = 0`、`firstHit = null` 的空痕，便于核对规则是否被跳过。
     */
    data class RuleTrace(
        val ruleIndex: Int,
        val scope: RuleScope,
        val hitCount: Int,
        val firstHit: MatchHit?,
        val retainedHits: List<MatchHit>,
    )

    /**
     * 匹配判定封闭结果：成功应用态 + 五类边界态，穷尽无遗漏。
     *
     * 为什么 sealed：边界不写进类型就一定会漏成 `null` 或静默降级；接线层按分支穷尽处理。
     */
    sealed class CleanDecision {

        /**
         * 成功应用：四段文本按各自作用域规则处理完毕，留痕见 [traces]。
         *
         * @param title 处理后书名；未命中书名规则时与入参逐字一致。
         * @param body 处理后正文。
         * @param nextLink 处理后下一章链接。
         * @param replaceText 处理后替换字串。
         * @param traces 逐条规则留痕，顺序与入参规则序一致。
         * @param truncated 是否发生过截断：命中超量态回传的已完成部分标 `true`；正常完成为 `false`。
         */
        data class Applied(
            val title: String,
            val body: String,
            val nextLink: String,
            val replaceText: String,
            val traces: List<RuleTrace>,
            val truncated: Boolean,
        ) : CleanDecision()

        /** 无规则：入参规则集为空；无可执行动作，原样回传四段文本与空留痕。 */
        data class NoRules(val reason: String) : CleanDecision()

        /** 空文本：四段入参全为空串；无可匹配内容，不产留痕。 */
        data class EmptyInput(val reason: String) : CleanDecision()

        /**
         * 正则非法：某条正则编译失败（语法错误 / 不支持的结构）；整版拒绝，交接线层修规则。
         *
         * @param ruleIndex 失败规则序（0 起始）。
         * @param pattern 编译失败的正则原文。
         */
        data class RegexInvalid(
            val ruleIndex: Int,
            val pattern: String,
            val reason: String,
        ) : CleanDecision()

        /**
         * 引用越界：正则替换串引用的组号超过该正则捕获组数；整版拒绝，交接线层修替换串。
         *
         * @param ruleIndex 越界规则序（0 起始）。
         * @param replacement 越界的替换串原文。
         * @param groupCount 该正则实际捕获组数。
         */
        data class ReferenceOutOfRange(
            val ruleIndex: Int,
            val replacement: String,
            val groupCount: Int,
            val reason: String,
        ) : CleanDecision()

        /**
         * 规则残缺：规则类型自身构造不合法（如字串替换的待匹配字面为空，会造成空匹配死循环）。
         *
         * @param ruleIndex 残缺规则序（0 起始）。
         */
        data class MalformedRule(val ruleIndex: Int, val reason: String) : CleanDecision()

        /**
         * 命中超量：某条规则命中数 > [MAX_HITS]；照常返回此前已完成部分（[partial] 标截断），
         * 不做内部抽样降级。
         *
         * @param ruleIndex 超量规则序（0 起始）。
         * @param hitCount 扫描到超量阈值时已观察到的命中数。
         * @param partial 超量前已完成的处理结果，`Applied.truncated = true`。
         */
        data class HitOverflow(
            val ruleIndex: Int,
            val hitCount: Int,
            val partial: Applied,
            val reason: String,
        ) : CleanDecision()
    }

    /** 替换串反向引用扫描：`${n}` 与 `$n` 两种写法；组号交给 [maxBackref] 提取。 */
    private val REF_PATTERN: Pattern = Pattern.compile("""\$\{(\d+)\}|\$(\d+)""")

    /**
     * 对四段文本跑整组净化规则，出封闭判定结论。
     *
     * 校验顺序（前置闸在前，任一闸命中即返回，不继续往下应用）：
     * 规则集为空 → 四段全空 → 逐条编译 / 引用校验 → 逐条按作用域应用。
     * 纯函数：不读网络、不读写存储、不改入参；同一入参两次调用结论逐字段一致。
     *
     * @param title 书名入参。
     * @param body 正文入参。
     * @param nextLink 下一章链接入参。
     * @param replaceText 替换字串入参。
     * @param rules 净化规则列表；顺序即应用顺序，0 起始序号回源。
     */
    fun match(
        title: String,
        body: String,
        nextLink: String,
        replaceText: String,
        rules: List<CleanRule>,
    ): CleanDecision {
        if (rules.isEmpty()) {
            return CleanDecision.NoRules("规则集为空")
        }
        if (title.isEmpty() && body.isEmpty() && nextLink.isEmpty() && replaceText.isEmpty()) {
            return CleanDecision.EmptyInput("书名 / 正文 / 下一章链接 / 替换字串四段入参全为空，无可匹配文本")
        }

        // 校验遍：先把所有规则编译 / 引用 / 残缺校验做完，任一失败即整版拒绝，不在半应用状态上返回。
        val compiled = ArrayList<CompiledRule>(rules.size)
        for (rule in rules) {
            when (val type = rule.type) {
                is RuleType.RegexDelete -> {
                    val outcome = tryCompile(rule.order, type.pattern)
                    val pattern = when (outcome) {
                        is CompileOutcome.Fail -> return outcome.decision
                        is CompileOutcome.Ok -> outcome.pattern
                    }
                    compiled.add(CompiledRule(rule, CompiledRegex(pattern, replacement = null)))
                }
                is RuleType.RegexReplace -> {
                    val outcome = tryCompile(rule.order, type.pattern)
                    val pattern = when (outcome) {
                        is CompileOutcome.Fail -> return outcome.decision
                        is CompileOutcome.Ok -> outcome.pattern
                    }
                    val groupCount = pattern.matcher("").groupCount()
                    val badRef = maxBackref(type.replacement)
                    if (badRef != null && badRef > groupCount) {
                        return CleanDecision.ReferenceOutOfRange(
                            ruleIndex = rule.order,
                            replacement = type.replacement,
                            groupCount = groupCount,
                            reason = "替换串引用组号 ${badRef} 超过正则捕获组数 $groupCount",
                        )
                    }
                    compiled.add(CompiledRule(rule, CompiledRegex(pattern, type.replacement)))
                }
                is RuleType.LiteralReplace -> {
                    if (type.literal.isEmpty()) {
                        return CleanDecision.MalformedRule(
                            ruleIndex = rule.order,
                            reason = "字串替换的待匹配字面为空，空字面会造成空匹配死循环",
                        )
                    }
                    compiled.add(CompiledRule(rule, CompiledLiteral(type.literal, type.replacement)))
                }
            }
        }

        // 应用遍：按规则序逐条作用于各自作用域文本；前序规则改完的文本供同作用域后序规则继续扫。
        var currentTitle = title
        var currentBody = body
        var currentNextLink = nextLink
        var currentReplaceText = replaceText
        val traces = ArrayList<RuleTrace>()

        for (compiledRule in compiled) {
            val rule = compiledRule.rule
            val source = textOf(rule.scope, currentTitle, currentBody, currentNextLink, currentReplaceText)
            val outcome = when (val prepared = compiledRule.prepared) {
                is CompiledRegex -> applyRegex(rule.order, rule.scope, prepared, source)
                is CompiledLiteral -> applyLiteral(rule.order, rule.scope, prepared, source)
            }
            if (outcome.overflow) {
                val partial = CleanDecision.Applied(
                    title = currentTitle,
                    body = currentBody,
                    nextLink = currentNextLink,
                    replaceText = currentReplaceText,
                    traces = traces.toList(),
                    truncated = true,
                )
                return CleanDecision.HitOverflow(
                    ruleIndex = rule.order,
                    hitCount = outcome.hitCount,
                    partial = partial,
                    reason = "规则 ${rule.order} 命中数 ${outcome.hitCount} 超过上限 $MAX_HITS，已截断并返回已完成部分",
                )
            }
            when (rule.scope) {
                RuleScope.BOOK_TITLE -> currentTitle = outcome.text
                RuleScope.BODY -> currentBody = outcome.text
                RuleScope.NEXT_LINK -> currentNextLink = outcome.text
                RuleScope.REPLACE -> currentReplaceText = outcome.text
            }
            traces.add(outcome.trace)
        }

        return CleanDecision.Applied(
            title = currentTitle,
            body = currentBody,
            nextLink = currentNextLink,
            replaceText = currentReplaceText,
            traces = traces.toList(),
            truncated = false,
        )
    }

    /** 编译产物：正则型持有 Pattern 与可选替换串；字串型持有字面与替换串。 */
    private sealed interface Prepared
    private data class CompiledRegex(val pattern: Pattern, val replacement: String?) : Prepared
    private data class CompiledLiteral(val literal: String, val replacement: String) : Prepared
    private data class CompiledRule(val rule: CleanRule, val prepared: Prepared)

    /** 单条规则应用结果：处理后文本、留痕、是否超量截断、观察到的命中总数。 */
    private class Outcome(
        val text: String,
        val trace: RuleTrace,
        val overflow: Boolean,
        val hitCount: Int,
    )

    /** 编译结果封闭态：成功持 Pattern，失败持可直接回传的非法正则决策；不借成员变量暂存错误。 */
    private sealed interface CompileOutcome {
        data class Ok(val pattern: Pattern) : CompileOutcome
        data class Fail(val decision: CleanDecision.RegexInvalid) : CompileOutcome
    }

    /** 编译正则；失败时返回带规则序与原文的非法正则决策，供校验遍整版拒绝。 */
    private fun tryCompile(ruleIndex: Int, pattern: String): CompileOutcome {
        return try {
            CompileOutcome.Ok(Pattern.compile(pattern))
        } catch (e: Exception) {
            CompileOutcome.Fail(
                CleanDecision.RegexInvalid(
                    ruleIndex = ruleIndex,
                    pattern = pattern,
                    reason = e.message ?: "正则编译失败",
                ),
            )
        }
    }

    /** 取替换串中最大的反向引用组号；无引用返回 `null`。`$0` 引用整段匹配，恒合法。 */
    private fun maxBackref(replacement: String): Int? {
        val matcher = REF_PATTERN.matcher(replacement)
        var max: Int? = null
        while (matcher.find()) {
            val group = matcher.group(1) ?: matcher.group(2)
            val number = group?.toIntOrNull()
            if (number != null) {
                max = if (max == null) number else maxOf(max, number)
            }
        }
        return max
    }

    /**
     * 解析替换串里的 `$n` / `${n}` 反向引用：取当前匹配对应捕获组文本，未参与匹配的组回落空串；
     * 非引用字面量原样保留。组号合法性已在校验遍经 [maxBackref] 闸过。
     */
    private fun resolveRefs(replacement: String, matcher: Matcher): String {
        val refMatcher = REF_PATTERN.matcher(replacement)
        val sb = StringBuilder()
        var cursor = 0
        while (refMatcher.find()) {
            sb.append(replacement, cursor, refMatcher.start())
            val number = (refMatcher.group(1) ?: refMatcher.group(2))?.toIntOrNull()
            val refValue = if (number != null) matcher.group(number).orEmpty() else refMatcher.group()
            sb.append(refValue)
            cursor = refMatcher.end()
        }
        sb.append(replacement, cursor, replacement.length)
        return sb.toString()
    }

    /** 正则型应用：删除命中片段，或按替换串改写；逐处留痕前 [TRACE_LIMIT] 处，超 [MAX_HITS] 截断。 */
    private fun applyRegex(
        ruleIndex: Int,
        scope: RuleScope,
        prepared: CompiledRegex,
        text: String,
    ): Outcome {
        val matcher: Matcher = prepared.pattern.matcher(text)
        val retained = ArrayList<MatchHit>()
        val buffer = StringBuffer()
        var hitCount = 0
        var overflow = false

        while (matcher.find()) {
            hitCount++
            if (retained.size < TRACE_LIMIT) {
                retained.add(MatchHit(matcher.start(), matcher.end(), matcher.group()))
            }
            if (hitCount > MAX_HITS) {
                overflow = true
                break
            }
            if (prepared.replacement == null) {
                matcher.appendReplacement(buffer, "")
            } else {
                // 反向引用在本件内手动解析（`$n` 与 `${n}` 同口径）；JDK appendReplacement
                // 把花括号段当命名组，数字花括号引用会抛 IllegalArgumentException，故解析后
                // 走 quoteReplacement 上交原文字面量，不再交回 JDK 二次解析引用。
                matcher.appendReplacement(buffer, Matcher.quoteReplacement(resolveRefs(prepared.replacement, matcher)))
            }
        }
        matcher.appendTail(buffer)

        val trace = RuleTrace(
            ruleIndex = ruleIndex,
            scope = scope,
            hitCount = hitCount,
            firstHit = retained.firstOrNull(),
            retainedHits = retained.toList(),
        )
        return Outcome(buffer.toString(), trace, overflow, hitCount)
    }

    /** 字串型应用：字面扫描字面替换，不走正则；逐处留痕前 [TRACE_LIMIT] 处，超 [MAX_HITS] 截断。 */
    private fun applyLiteral(
        ruleIndex: Int,
        scope: RuleScope,
        prepared: CompiledLiteral,
        text: String,
    ): Outcome {
        val retained = ArrayList<MatchHit>()
        val buffer = StringBuilder()
        var hitCount = 0
        var overflow = false
        var cursor = 0
        var index = text.indexOf(prepared.literal)

        while (index >= 0) {
            hitCount++
            if (retained.size < TRACE_LIMIT) {
                retained.add(MatchHit(index, index + prepared.literal.length, prepared.literal))
            }
            if (hitCount > MAX_HITS) {
                overflow = true
                break
            }
            buffer.append(text, cursor, index)
            buffer.append(prepared.replacement)
            cursor = index + prepared.literal.length
            index = text.indexOf(prepared.literal, cursor)
        }
        buffer.append(text, cursor, text.length)

        val trace = RuleTrace(
            ruleIndex = ruleIndex,
            scope = scope,
            hitCount = hitCount,
            firstHit = retained.firstOrNull(),
            retainedHits = retained.toList(),
        )
        return Outcome(buffer.toString(), trace, overflow, hitCount)
    }

    /** 按作用域取当前对应文本；作用域与入参段一一对应，不串用。 */
    private fun textOf(
        scope: RuleScope,
        title: String,
        body: String,
        nextLink: String,
        replaceText: String,
    ): String = when (scope) {
        RuleScope.BOOK_TITLE -> title
        RuleScope.BODY -> body
        RuleScope.NEXT_LINK -> nextLink
        RuleScope.REPLACE -> replaceText
    }
}
