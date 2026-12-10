package io.legado.app.ui.font

/**
 * 字体字形覆盖缺失率与回退候选择优裁决器（WB286）：纯函数状态机，不读文件系统、不碰 Android、
 * 不读全局状态 / 时钟 / 随机源；同输入两次调用逐字段一致，入参不被修改。
 *
 * 为什么存在：字体预览与装配层需要一个与平台无关的口径，把「一段文本需要哪些码位」与
 * 「各候选字体覆盖哪些码位」算成覆盖率 / 缺失率，按门槛判定是否缺字超标需回退，并在候选间
 * 择优选出覆盖最优者；覆盖表与字符集均由入参传入，真实字形度量与字体文件读取归接线层。
 *
 * 〔分域 · W22〕本件只算覆盖缺失率与回退候选选择：行框几何度量归 [PreviewMetricCalculator]，
 * 名称宽度裁剪归 [FontNameClamper]，子集体积预算归 [FontSubsetBudgeter]，回退链指针图裁决归
 * [FallbackChainResolver]，逐级区间试配命中率归 [FontFallbackMachine]；对比度选色归
 * `ui/theme/ThemeContrastResolver`，连字折叠归 `core/lang/LigatureFoldMapper`，各件口径不互通。
 *
 * 校验顺序固定：门槛闸 → 空文本闸 → 代理对闸 → 空白 / 分母零闸 → 空候选表闸 → 空白键闸；
 * 任一非法落 [FontGlyphCoverageState.Rejected] 并带非空原因，不按 0 / 默认值静默兜底。
 */
object FontGlyphCoverageJudger {

    /**
     * 状态迁移主入口：按事件在既有状态上推进，返回新的不可变状态。
     *
     * @param state 当前状态；首次裁决传任意占位状态，本入口只消费 [FontGlyphCoverageEvent.JudgeRequested]。
     * @param event 裁决事件，见 [FontGlyphCoverageEvent]。
     * @return 迁移后的显式分型状态；非法输入不抛异常、不返回 `null`。
     */
    fun reduce(
        state: FontGlyphCoverageState,
        event: FontGlyphCoverageEvent,
    ): FontGlyphCoverageState = when (event) {
        is FontGlyphCoverageEvent.JudgeRequested -> judge(event.text, event.candidates)
        else -> state
    }

    /**
     * 裁决主入口：给定文本与候选覆盖集，算字符集去重、覆盖率 / 缺失率，判定达标或需回退并择优。
     *
     * @param text 待判定文本；合法代理对整体合成一个码位，孤立半符落拒绝分支。
     * @param candidates 候选字体覆盖集列表；覆盖集由上层实测注入，空集视同无覆盖。
     * @param threshold 覆盖率门槛，须在 (0, 1]；默认 [FontGlyphCoverageLimits.MIN_GLYPH_COVERAGE]。
     * @return [FontGlyphCoverageState.Satisfied] / [FontGlyphCoverageState.NeedsFallback] /
     *   [FontGlyphCoverageState.Rejected]；不存在 `null`。
     */
    fun judge(
        text: String,
        candidates: List<FontGlyphCoverageCandidate>,
        threshold: Float = FontGlyphCoverageLimits.MIN_GLYPH_COVERAGE,
    ): FontGlyphCoverageState {
        // 门槛闸：非有限数、≤ 0 或 > 1 口径非法；门槛 0 等于全缺也达标，> 1 无定义。
        if (!threshold.isFinite() ||
            threshold <= FontGlyphCoverageLimits.MIN_THRESHOLD ||
            threshold > FontGlyphCoverageLimits.MAX_THRESHOLD
        ) {
            return FontGlyphCoverageState.Rejected.InvalidThreshold(
                "覆盖率门槛 $threshold 非法：须为 (0, 1] 内有限数；须上层回传有效门槛",
            )
        }

        // 空文本闸：无码位可判定，显式拒绝，不回落空集成功态。
        if (text.isEmpty()) {
            return FontGlyphCoverageState.Rejected.EmptyText(
                "文本为空：无码位可判定；须上层回传有效文本",
            )
        }

        // 代理对闸：孤立半代理不成码位；合法成对代理合成一个完整码位。
        val (codepoints, orphan) = parseCodepoints(text)
        if (orphan != null) {
            return FontGlyphCoverageState.Rejected.OrphanSurrogate(
                strayUnit = orphan,
                reason = "孤立半代理 U+${orphan.toString(16)}：高代理无低代理相配（或低代理开头）；" +
                    "不把半个代理冒充完整码位，须上层修正文本",
            )
        }

        // 空白 / 分母零闸：空白码位不计入字符集也不进分母；排除后为空则覆盖率分母为零。
        val charset = codepoints.filterNot { Character.isWhitespace(it) }.toSet()
        if (charset.isEmpty()) {
            return FontGlyphCoverageState.Rejected.EmptyCharset(
                "排除空白后字符集为空：覆盖率分母为零；须上层回传含可见字符的文本",
            )
        }

        // 空候选表闸：无可承接候选，显式拒绝，不猜系统默认字体兜底。
        if (candidates.isEmpty()) {
            return FontGlyphCoverageState.Rejected.EmptyCandidates(
                "候选字体列表为空：无可承接候选；须上层先装配非空候选表",
            )
        }

        // 空白键闸：名义键空白属字段缺失，按下标定位，不按对象身份判重。
        candidates.forEachIndexed { index, candidate ->
            if (candidate.name.isBlank()) {
                return FontGlyphCoverageState.Rejected.BlankCandidateName(
                    index = index,
                    reason = "候选第 $index 项名义键为空白：键字段缺失，无法标识覆盖归属；须上层补有效键",
                )
            }
        }

        val reports = candidates.map { report(it, charset) }

        // 择优确定序：覆盖数最高者入选 → 并列时名义键字典序最靠前入选；不依赖 hash 序，同输入同入选。
        // maxWith 取序内最大者：主键须用升序 compareBy 使覆盖数最大者胜出；并列兜底用名字降序，
        // 使字典序最小者在比较中胜出。
        val best = reports.maxWith(
            compareBy<FontGlyphCoverageReport> { it.coveredCount }
                .thenByDescending { it.candidateName },
        )
        val bestCandidate = candidates[reports.indexOf(best)]
        val missingCodepoints = charset.filterNot { it in bestCandidate.coveredCodepoints }

        // 达标口径：覆盖率 ≥ 门槛；覆盖率恰等于门槛落达标，不落回退。
        // 覆盖率与门槛同按浮点比较，避免门槛字面量由浮点加宽到双精度后产生正向 ε，
        // 把「恰等于门槛」的边界误判成低于门槛。
        val satisfied = best.coverageRate >= threshold

        return if (satisfied) {
            FontGlyphCoverageState.Satisfied(
                selected = bestCandidate,
                charsetSize = charset.size,
                coveredCount = best.coveredCount,
                coverageRate = best.coverageRate,
                missingRate = best.missingRate,
                missingCodepoints = missingCodepoints,
                reports = reports,
                threshold = threshold,
            )
        } else {
            FontGlyphCoverageState.NeedsFallback(
                nearest = bestCandidate,
                charsetSize = charset.size,
                coveredCount = best.coveredCount,
                coverageRate = best.coverageRate,
                missingRate = best.missingRate,
                missingCodepoints = missingCodepoints,
                reports = reports,
                threshold = threshold,
            )
        }
    }

    // ---- 内部实现 ----

    /** 单个候选覆盖回报：覆盖 / 缺失按去重字符集计，不按出现次数；分母非零（入口已拦）。 */
    private fun report(
        candidate: FontGlyphCoverageCandidate,
        charset: Set<Int>,
    ): FontGlyphCoverageReport {
        val covered = charset.count { it in candidate.coveredCodepoints }
        val missing = charset.size - covered
        val coverage = covered.toDouble() / charset.size
        return FontGlyphCoverageReport(
            candidateName = candidate.name,
            coveredCount = covered,
            missingCount = missing,
            coverageRate = coverage.toFloat(),
            missingRate = (1.0 - coverage).toFloat(),
        )
    }

    /**
     * 文本拆成码位序列：合法高 + 低代理合成一个码位；返回序列与首个孤立半代理的 Char 单元值。
     * 序列保持文本扫描序；空白过滤与去重交给上层，本函数不丢序。
     */
    private fun parseCodepoints(text: String): Pair<List<Int>, Int?> {
        val result = mutableListOf<Int>()
        var orphan: Int? = null
        var i = 0
        while (i < text.length && orphan == null) {
            val unit = text[i]
            when {
                unit.isHighSurrogate() -> {
                    if (i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                        result += Character.toCodePoint(unit, text[i + 1])
                        i += 2
                    } else {
                        orphan = unit.code
                    }
                }
                unit.isLowSurrogate() -> orphan = unit.code
                else -> {
                    result += unit.code
                    i += 1
                }
            }
        }
        return result to orphan
    }
}
