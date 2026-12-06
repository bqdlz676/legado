package io.legado.app.core.novelty.curio.name

/**
 * 器物名规范化门面：串起 [NameCleaner] 折叠与 [NameValidator] 校验，出 [NameDecision]。
 *
 * 为什么门面独立：上层只认一个入口拿封闭决策，不直接拼接清洗 / 校验两件；
 * 管线顺序（先折叠后过闸）集中在此件，调整步骤不动规则件。纯函数、确定性，
 * 不读时钟、不碰 IO、不持可变全局；时间类口径由调用方另行入参，本件不涉及。
 */
object NameNormalizer {

    /**
     * 规范化一条器物名。
     *
     * 管线：原文空判 → 折叠 → 过闸 → 组装记录。任一前置闸命中即返回对应决策，
     * 不继续往下走；所有非法入参落封闭分支，不抛异常、不返 `null`、不留空白态。
     *
     * @param raw 原始器物名；空白串 / 纯标点 / 超长 / 残留符号均有对应边界态。
     */
    fun normalize(raw: String): NameDecision {
        if (raw.isEmpty()) {
            return NameDecision.Empty("原文为空，无可规范化器物名")
        }

        val stats = NameCleaner.fold(raw)
        val trace = buildTrace(stats)

        return when (val gate = NameValidator.gate(stats.cleaned)) {
            is NameValidator.Gate.Empty ->
                NameDecision.Empty("去空格 / 标点后为空名，无可规范化器物名")

            is NameValidator.Gate.TooShort ->
                NameDecision.TooShort(
                    cleaned = stats.cleaned,
                    reason = "规范名 ${gate.length} 字短于下限 ${NameCleaner.MIN_NAME_LENGTH}",
                )

            is NameValidator.Gate.TooLong ->
                NameDecision.TooLong(
                    cleaned = stats.cleaned,
                    reason = "规范名 ${gate.length} 字长于上限 ${NameCleaner.MAX_NAME_LENGTH}，未截断",
                )

            is NameValidator.Gate.IllegalSymbol ->
                NameDecision.IllegalSymbol(
                    cleaned = gate.cleaned,
                    reason = "规范名残留非字母 / 数字字符：${gate.cleaned}",
                )

            is NameValidator.Gate.Ok -> {
                val record = CanonicalName(
                    raw = raw,
                    cleaned = stats.cleaned,
                    canonical = stats.cleaned,
                    trace = trace,
                    stats = stats,
                )
                NameDecision.Accepted(record)
            }
        }
    }

    /**
     * 组装折叠留痕：只登记实际发生动作的步骤，计数为 0 的步骤不落痕。
     *
     * 为什么留痕：归并不是黑盒，上层要能回源看到本次规范化动了哪些字符；
     * 步骤文案固定在此处，便于单测与回执对照。
     */
    private fun buildTrace(stats: NameCleaner.FoldResult): List<String> {
        val trace = mutableListOf<String>()
        if (stats.widthFolded > 0) trace.add("全角折半角 ×${stats.widthFolded}")
        if (stats.variantFolded > 0) trace.add("异体 / 繁简折叠 ×${stats.variantFolded}")
        if (stats.spaceDropped > 0) trace.add("空白剔除 ×${stats.spaceDropped}")
        if (stats.punctDropped > 0) trace.add("标点 / 符号剔除 ×${stats.punctDropped}")
        return trace
    }
}
