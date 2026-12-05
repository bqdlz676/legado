package io.legado.app.core.a2.cron2

/**
 * 字段范围辅助件：单字段 token 解析（`*`、单值、`a-b`、步长 `/n`、逗号并集）与区间
 * 枚举收口在此，表达式内核只做五段拼装与触发匹配。
 *
 * 为什么单拆：步长兜底、端点反转、越界数字三类口径在五个字段上重复出现；口径散点
 * 容易一处漏判，故收口为纯函数，内核与测试只对枚举集合做匹配。
 */
internal object CronField2 {

    /** 步长缺省值：解析到 `/n` 且 n≤0 时夹回 1，不出现零步长死循环。 */
    const val FALLBACK_STEP: Int = 1

    /** 单字段解析结果：合法取值集合 + 回执标记。 */
    internal data class FieldOutcome(val values: Set<Int>, val mark: CronMark2)

    /**
     * 解析单字段 token。
     *
     * 支持口径：`*`、`n`、`a-b`、`*`/n、`a-b/n`、逗号并列；不支持别名与 `?`/`L`/`#`。
     * - 数字越出 [min,max]：整段判 [CronMark2.INVALID]，集合回空。
     * - 步长 n≤0：夹回 [FALLBACK_STEP]，记 [CronMark2.CLAMPED]。
     * - 区间端点 a>b：按交换后的 [lo, hi] 收口，记 [CronMark2.CLAMPED]。
     */
    fun parse(token: String, min: Int, max: Int): FieldOutcome {
        val parts = token.trim().split(",")
        val all = LinkedHashSet<Int>()
        var clamped = false
        for (part in parts) {
            val stepBody = part.split("/")
            val rangeTok = stepBody[0]
            val stepTok = stepBody.getOrNull(1)
            val step = when {
                stepTok == null -> 1
                else -> stepTok.toIntOrNull() ?: return FieldOutcome(emptySet(), CronMark2.INVALID)
            }
            val effStep = if (step <= 0) {
                clamped = true
                FALLBACK_STEP
            } else {
                step
            }
            val range = parseRange(rangeTok, min, max) ?: return FieldOutcome(emptySet(), CronMark2.INVALID)
            if (range.first > range.last) clamped = true
            val lo = minOf(range.first, range.last)
            val hi = maxOf(range.first, range.last)
            for (v in lo..hi step effStep) all.add(v)
        }
        if (all.isEmpty()) return FieldOutcome(emptySet(), CronMark2.INVALID)
        val mark = if (clamped) CronMark2.CLAMPED else CronMark2.PLAIN
        return FieldOutcome(all, mark)
    }

    /** 解析 `n` 或 `a-b`；越界数字与不可解析文本回 null。 */
    private fun parseRange(tok: String, min: Int, max: Int): IntRange? {
        val dash = tok.split("-")
        return when (dash.size) {
            1 -> {
                val n = dash[0].toIntOrNull() ?: return null
                if (n !in min..max) return null
                n..n
            }
            2 -> {
                val a = dash[0].toIntOrNull() ?: return null
                val b = dash[1].toIntOrNull() ?: return null
                if (a !in min..max || b !in min..max) return null
                a..b
            }
            else -> null
        }
    }
}
