package io.legado.app.core.ruby.pinyin

/**
 * 注音夹批 · 多音字取音门面（纯 JVM 编排，零平台依赖）。
 *
 * 编排顺序：非法字符闸 → 候选去重 → 空候选兜底闸 → 词频全零兜底闸 → 打分择优。
 * 任何分支都回传 [PinyinChoice] 回执并留痕，禁 `null`、禁抛异常；时间戳由 [nowMs] 注入，
 * 本门面不读系统钟、不打日志、不造随机。
 */
object PinyinPicker {

    /**
     * 对一个多音字取落定读音。
     * @param char 被取音汉字。
     * @param candidates 候选读音表（可含重复读音，内部先去重）。
     * @param contexts 上下文窗口搭配词；只取词形集合参与消歧。
     * @param nowMs 上层注入的回执时间戳（毫秒）；纯度约束：不读系统钟。
     * @return 三态回执 [PinyinChoice]。
     */
    fun pick(
        char: Char,
        candidates: List<PinyinCandidate>,
        contexts: List<PinyinContext>,
        nowMs: Long,
    ): PinyinChoice {
        // 闸 1：非汉字 / 空白不参与取音；落 INVALID，不猜读音。
        if (!PinyinFallback.isHanChar(char)) {
            return PinyinFallback.invalid(
                char,
                "非汉字（或空白）字符，无多音字读音可解；按 INVALID 留痕，不进注音排版",
                nowMs,
            )
        }

        // 去重先于打分：重复读音不得虚增打分。
        val distinct = PinyinFallback.dedupe(candidates)

        // 闸 2：无候选音 → 回落原字兜底并留痕。
        if (distinct.isEmpty()) {
            return PinyinFallback.fallback(
                char,
                "候选音表为空：无读音可择，回落原字兜底，待上层语料补候选",
                nowMs,
            )
        }

        // 闸 3：词频全零（含负权重脏数据）→ 视为无有效词频，回落原字兜底。
        if (distinct.all { it.weight <= 0.0 }) {
            return PinyinFallback.fallback(
                char,
                "候选音词频全为非正：无有效频次基线，回落原字兜底，不按零频猜读音",
                nowMs,
            )
        }

        val contextWords = contexts.map { it.word }.toSet()
        val best = PinyinScorer.pick(distinct, contextWords)
            // 防御收口：去重后非空，择优不应返空；万一返空仍走兜底，不留崩溃路径。
            ?: return PinyinFallback.fallback(
                char,
                "择优未收敛：打分环节未返回候选，回落原字兜底并留痕",
                nowMs,
            )

        val hits = best.collocations.count { it in contextWords }
        val score = PinyinScorer.score(best, contextWords)
        return PinyinChoice(
            char = char,
            reading = best.reading,
            mark = PinyinMark.PLAIN,
            score = score,
            contextHits = hits,
            reason = "词频 + 搭配打分择优：选中 ${best.reading}（打分 $score，命中搭配 $hits 处）",
            recordedAtMs = nowMs,
        )
    }
}
