package io.legado.app.core.a2.glob2

/**
 * 通配匹配内核画像只读快照：匹配轮次、各类 token 用量、三态分桶与命中计数。
 *
 * 为什么用不可变快照：匹配在选书 / 过滤链路持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param matchCalls 匹配调用总轮次
 * @param starCalls 段内 `*` 出现次数
 * @param qmarkCalls `?` 出现次数
 * @param classCalls 字符类出现次数
 * @param starStarCalls 跨段 `**` 出现次数
 * @param hitCount 命中轮次
 * @param assumedCount 推定态轮次（空模式）
 * @param clampedCount 钳制态轮次（回溯重试 / 未闭合类收口）
 * @param invalidCount 非法输入轮次
 */
data class Glob2Stats2(
    val matchCalls: Long,
    val starCalls: Long,
    val qmarkCalls: Long,
    val classCalls: Long,
    val starStarCalls: Long,
    val hitCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Glob2Stats2 = Glob2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：匹配回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；模式解析与匹配归 [Glob2]。
 */
class Glob2Stats2Recorder {

    private var matchCalls = 0L
    private var starCalls = 0L
    private var qmarkCalls = 0L
    private var classCalls = 0L
    private var starStarCalls = 0L
    private var hitCount = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L

    /** 上报一次匹配回执；token 用量按解析段另行入账。 */
    fun record(result: Glob2Result) {
        matchCalls++
        if (result.matched) hitCount++
        when (result.mark) {
            Glob2Mark.ASSUMED -> assumed++
            Glob2Mark.CLAMPED -> clamped++
            Glob2Mark.INVALID -> invalid++
            Glob2Mark.PLAIN -> Unit
        }
    }

    /** 上报解析出的 token 用量（按段汇总）。 */
    fun recordTokens(segments: List<Glob2Seg>) {
        for (seg in segments) {
            if (seg.starStar) starStarCalls++
            for (tok in seg.toks) {
                when (tok) {
                    Glob2Tok.Star -> starCalls++
                    Glob2Tok.QMark -> qmarkCalls++
                    is Glob2Tok.CharClass -> classCalls++
                    is Glob2Tok.Literal -> Unit
                }
            }
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Glob2Stats2 =
        Glob2Stats2(
            matchCalls = matchCalls,
            starCalls = starCalls,
            qmarkCalls = qmarkCalls,
            classCalls = classCalls,
            starStarCalls = starStarCalls,
            hitCount = hitCount,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
        )
}
