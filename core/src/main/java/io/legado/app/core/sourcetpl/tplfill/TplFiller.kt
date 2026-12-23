package io.legado.app.core.sourcetpl.tplfill

/**
 * 书源模板填充器：按上下文把占位符替换为值（纯 JVM 纯函数，不持运行时状态）。
 *
 * 〔职责边界〕本件只做取值填充与兜底留痕；占位识别归 tplparse，报错与修复建议归
 * tplcheck。三包同概念件按 FQN 隔离，本件不引用 tplparse / tplcheck 符号。
 *
 * 〔兜底口径〕
 * - 缺键：上下文未提供 → 兜底空串，记 [FillTraceKind.MISSING_KEY]，不抛异常。
 * - 非法键：键名含花括号 / 空格 / 空串 → 兜底空串，记 [FillTraceKind.INVALID_KEY]。
 * - 循环 / 超限：代入值里再次出现占位，逐轮再展开；超过 [MAX_ROUNDS] 轮仍有残留，
 *   剩余占位一律截断为空串，记 [FillTraceKind.CYCLE_LIMIT]，防止套娃死循环。
 *
 * 〔纯函数承诺〕不修改入参 [context]；不读时钟 / 日志 / 随机；时间戳只取自上下文入参。
 */
object TplFiller {

    /**
     * 嵌套 / 循环展开轮次上限：超过后剩余占位截断。
     * 取 3 轮覆盖常规「外层地址 → 中间路径 → 末段 ID」链路，又能拦住 A↔B 互套。
     */
    const val MAX_ROUNDS: Int = 3

    /** 单层扫描正则：键内不允许再出现花括号；嵌套展开靠多轮替换完成。 */
    private val PLACEHOLDER: Regex = Regex("\\{\\{([^{}]+)}}")

    /** 合法键字符集；与 tplparse 口径一致但本地自持，避免子包间反向依赖。 */
    private val KEY_RE: Regex = Regex("[A-Za-z0-9_.-]+")

    /**
     * 按上下文填充模板。
     *
     * @param raw 模板原文
     * @param context 键值表与调用方时间戳；入参不被修改
     */
    fun fill(raw: String, context: FillContext): FillPlan {
        val traces = mutableListOf<FillTrace>()
        var text = raw
        var round = 0
        var substituted = 0
        var missing = 0
        var invalid = 0
        var truncated = 0

        while (true) {
            val pending = PLACEHOLDER.findAll(text).toList()
            if (pending.isEmpty()) break
            round += 1
            if (round > MAX_ROUNDS) {
                // 循环套娃兜底：剩余占位全部截断为空串并留痕，不再进入下一轮。
                text = PLACEHOLDER.replace(text) { m ->
                    truncated += 1
                    traces.add(
                        FillTrace(
                            kind = FillTraceKind.CYCLE_LIMIT,
                            key = m.groupValues[1].trim(),
                            raw = m.value,
                            note = "嵌套展开超过上限 ${MAX_ROUNDS} 轮，占位截断为空串",
                            atMs = context.nowMs,
                        ),
                    )
                    ""
                }
                break
            }
            val next = PLACEHOLDER.replace(text) { m ->
                val key = m.groupValues[1].trim()
                when {
                    !KEY_RE.matches(key) -> {
                        invalid += 1
                        traces.add(
                            FillTrace(
                                kind = FillTraceKind.INVALID_KEY,
                                key = key,
                                raw = m.value,
                                note = "键名含非法字符，按空串兜底",
                                atMs = context.nowMs,
                            ),
                        )
                        ""
                    }
                    !context.vars.containsKey(key) -> {
                        missing += 1
                        traces.add(
                            FillTrace(
                                kind = FillTraceKind.MISSING_KEY,
                                key = key,
                                raw = m.value,
                                note = "上下文未提供该键，按空串兜底",
                                atMs = context.nowMs,
                            ),
                        )
                        ""
                    }
                    else -> {
                        substituted += 1
                        context.vars[key] ?: ""
                    }
                }
            }
            // 一轮替换后文本无变化说明已是不动点，停止展开，避免空转。
            if (next == text) break
            text = next
        }
        return FillPlan(
            text = text,
            traces = traces.toList(),
            substitutedCount = substituted,
            missingCount = missing,
            invalidCount = invalid,
            truncatedCount = truncated,
        )
    }
}
