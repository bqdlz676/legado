package io.legado.app.ui.replace

/**
 * 替换模板捕获组引用校验纯函数：逐字符扫描 `$n` 与 `${n}` 两种反向引用写法，做空模板 / 组数 / 语法 / 序号 /
 * 引用数 / 越界校验，输出 [CaptureRefState] 终端态。
 *
 * 为什么存在：把校验从 ViewModel 抽成无状态纯函数——同一输入两次调用结论逐字段一致（幂等）；不联网、不读时钟、
 * 不持有可变状态、不回写入参模板文本；本件不编译正则、不执行替换、不落库、不接视图。捕获组数由调用方按正则
 * `groupCount()` 口径传入，本件不承担正则编译职责。
 *
 * 校验顺序（前置闸在前，任一闸命中即返回，不继续往下扫描）：
 * 模板空 / 纯空白 → 捕获组数非正 → 捕获组数超上限 → 模板超长 → 逐字符扫描（非法语法优先）→
 * 序号为 0 → 无引用 → 引用数超上限 → 序号越界清单 → 已校验。
 *
 * 扫描口径：
 *  - `$n`：`$` 后紧跟数字串为引用；`$` 后为字母 / 其他字符 / 结尾时按字面美元符处理，不误判为引用；
 *  - `${n}`：`$` 后紧跟 `{`，花括号内必须为非空纯数字；空花括号 / 含字母 / 未闭合 / 整数溢出均记非法语法；
 *  - 合法引用按模板从左到右的出现顺序稳定输出，结论不依赖哈希遍历序；重复引用各自留痕，不去重。
 */
object CaptureRefValidator {

    /**
     * 校验入口：纯函数，输入替换模板与捕获组数，输出终端态；入参模板不被修改。
     *
     * @param template 替换模板原文（只读）
     * @param groupCount 该正则实际捕获组数（调用方按 `groupCount()` 口径传入，要求 ≥1）
     * @return 已校验 / 越界 / 拒绝之一的终端态
     */
    fun validate(template: String, groupCount: Int): CaptureRefState {
        if (template.isBlank()) {
            return CaptureRefState.Rejected(
                reason = CaptureRejectReason.EMPTY_TEMPLATE,
                message = "替换模板为空或纯空白，无可校验引用",
                receivedCount = 0,
                limit = CaptureRefLimits.MAX_TEMPLATE_LENGTH,
            )
        }
        if (groupCount <= 0) {
            return CaptureRefState.Rejected(
                reason = CaptureRejectReason.GROUP_COUNT_NON_POSITIVE,
                message = "捕获组数 $groupCount 非正，正则没有可引用的捕获组",
                receivedCount = groupCount,
                limit = null,
            )
        }
        if (groupCount > CaptureRefLimits.MAX_GROUP_COUNT) {
            return CaptureRefState.Rejected(
                reason = CaptureRejectReason.GROUP_COUNT_OVER_LIMIT,
                message = "捕获组数 $groupCount 超过上限 ${CaptureRefLimits.MAX_GROUP_COUNT}",
                receivedCount = groupCount,
                limit = CaptureRefLimits.MAX_GROUP_COUNT,
            )
        }
        if (template.length > CaptureRefLimits.MAX_TEMPLATE_LENGTH) {
            return CaptureRefState.Rejected(
                reason = CaptureRejectReason.TEMPLATE_TOO_LONG,
                message = "模板长度 ${template.length} 超过上限 ${CaptureRefLimits.MAX_TEMPLATE_LENGTH}",
                receivedCount = template.length,
                limit = CaptureRefLimits.MAX_TEMPLATE_LENGTH,
            )
        }

        val scan = scan(template)

        if (scan.malformed.isNotEmpty()) {
            val bad = scan.malformed.first()
            return CaptureRefState.Rejected(
                reason = CaptureRejectReason.NON_DIGIT_GROUP,
                message = bad.message,
                receivedCount = scan.malformed.size,
                limit = null,
            )
        }

        val refs = scan.refs
        if (refs.isEmpty()) {
            return CaptureRefState.Rejected(
                reason = CaptureRejectReason.NO_REFERENCES,
                message = "模板内没有可识别的捕获组引用",
                receivedCount = 0,
                limit = CaptureRefLimits.MAX_REFERENCES,
            )
        }

        val zeroRef = refs.firstOrNull { it.group == 0 }
        if (zeroRef != null) {
            return CaptureRefState.Rejected(
                reason = CaptureRejectReason.ZERO_GROUP,
                message = "引用序号 0 非法（美元符零号取整段匹配，本口径拒绝），位置 [${zeroRef.start}, ${zeroRef.end})",
                receivedCount = refs.count { it.group == 0 },
                limit = null,
            )
        }

        if (refs.size > CaptureRefLimits.MAX_REFERENCES) {
            return CaptureRefState.Rejected(
                reason = CaptureRejectReason.REF_COUNT_OVER_LIMIT,
                message = "模板内引用 ${refs.size} 处超过上限 ${CaptureRefLimits.MAX_REFERENCES}",
                receivedCount = refs.size,
                limit = CaptureRefLimits.MAX_REFERENCES,
            )
        }

        val outOfRange = refs.filter { it.group > groupCount }
        if (outOfRange.isNotEmpty()) {
            val maxRefGroup = refs.maxOf { it.group }
            return CaptureRefState.OutOfRange(
                outOfRange = outOfRange,
                groupCount = groupCount,
                maxRefGroup = maxRefGroup,
                reason = "引用序号 ${outOfRange.joinToString(",") { it.group.toString() }} 超过可用捕获组数 $groupCount",
            )
        }

        return CaptureRefState.Validated(
            refs = refs,
            groupCount = groupCount,
            maxRefGroup = refs.maxOf { it.group },
            refCount = refs.size,
        )
    }

    /**
     * 事件迁移：纯函数；提交事件当场校验，重置事件回到空模板基线拒绝态，不保留上一批引用清单。
     *
     * @param state 当前状态（只读，不被修改）
     * @param event 待处理事件
     * @return 迁移后的状态
     */
    fun reduce(
        state: CaptureRefState,
        event: CaptureRefEvent,
    ): CaptureRefState = when (event) {
        is CaptureRefEvent.RefSubmitted -> validate(event.template, event.groupCount)
        CaptureRefEvent.Reset -> CaptureRefState.Rejected(
            reason = CaptureRejectReason.EMPTY_TEMPLATE,
            message = "已重置，无待校验替换模板",
            receivedCount = 0,
            limit = CaptureRefLimits.MAX_TEMPLATE_LENGTH,
        )
    }

    /** 逐字符扫描模板：收集合法引用与非法语法片段；两类清单均按出现顺序排列。 */
    private fun scan(template: String): ScanResult {
        val refs = ArrayList<CaptureRef>()
        val malformed = ArrayList<MalformedToken>()
        var i = 0
        while (i < template.length) {
            if (template[i] != '$') {
                i++
                continue
            }
            val next = i + 1
            when {
                next < template.length && template[next] == '{' -> {
                    val close = template.indexOf('}', next + 1)
                    if (close < 0) {
                        malformed.add(
                            MalformedToken(
                                start = i,
                                end = template.length,
                                message = "花括号引用未闭合：缺少右 `}`，片段「${template.substring(i)}」",
                            ),
                        )
                        break
                    }
                    val content = template.substring(next + 1, close)
                    val number = content.toIntOrNull()
                    if (content.isEmpty() || !content.all { it.isDigit() } || number == null) {
                        malformed.add(
                            MalformedToken(
                                start = i,
                                end = close + 1,
                                message = "花括号内序号非纯数字：「${template.substring(i, close + 1)}」",
                            ),
                        )
                    } else {
                        refs.add(CaptureRef(number, i, close + 1, RefForm.BRACE_N))
                    }
                    i = close + 1
                }

                next < template.length && template[next].isDigit() -> {
                    var k = next
                    while (k < template.length && template[k].isDigit()) k++
                    val content = template.substring(next, k)
                    val number = content.toIntOrNull()
                    if (number == null) {
                        malformed.add(
                            MalformedToken(
                                start = i,
                                end = k,
                                message = "引用序号超出整数范围：「${template.substring(i, k)}」",
                            ),
                        )
                    } else {
                        refs.add(CaptureRef(number, i, k, RefForm.DOLLAR_N))
                    }
                    i = k
                }

                else -> i++ // 字面美元符：$ 后非花括号、非数字，按普通字符处理，不误判为引用
            }
        }
        return ScanResult(refs = refs.toList(), malformed = malformed.toList())
    }

    /** 非法语法片段：位置与人读明细一并带回，供拒绝态回挂定位。 */
    private data class MalformedToken(
        val start: Int,
        val end: Int,
        val message: String,
    )

    /** 扫描中间产物：合法引用清单与非法语法清单互不全等，各自按出现顺序稳定排列。 */
    private data class ScanResult(
        val refs: List<CaptureRef>,
        val malformed: List<MalformedToken>,
    )
}
