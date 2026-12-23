package io.legado.app.core.sourcedeepen.stale

/**
 * 单条规则检测回执：判定结论、原因分组键与命中率并列。
 *
 * @param rule 原始输入记录，原样回挂便于回查
 * @param verdict 判定结论，见 [Verdict]
 * @param cause 失效 / 不足原因，可用时为 [Cause.NONE]
 * @param hitRate 命中率（0..1）；零样本记 0.0，不做除零
 */
data class StaleEntry(
    val rule: StaleRule,
    val verdict: Verdict,
    val cause: Cause,
    val hitRate: Double,
)

/**
 * 批量检测封闭结果：成功 / 空表 / 参数非法，三态互斥禁 `null`。
 */
sealed interface StalePlan {

    /**
     * 成功：全部记录已判定并按原因分组。
     *
     * @param entries 回执序列，按入参顺序排列
     * @param groups 原因分组：仅含非 NONE 的原因，值为对应规则 id 清单（入参顺序）
     * @param freshCount 判定可用的条数
     * @param staleCount 判失效的条数
     * @param insufficientCount 样本不足的条数
     * @param recordedAtMs 检测时刻；由接线层以 nowMs 传入，本件不读系统钟
     */
    data class Success(
        val entries: List<StaleEntry>,
        val groups: Map<Cause, List<String>>,
        val freshCount: Int,
        val staleCount: Int,
        val insufficientCount: Int,
        val recordedAtMs: Long,
    ) : StalePlan

    /**
     * 空表：入参记录为空，出空回执而非崩溃。
     *
     * @param reason 空表原因短句（中文，可回源展示）
     */
    data class Empty(val reason: String) : StalePlan

    /**
     * 参数非法：坏 id、计数越界或阈值 / 下限非法，未进入判定。
     *
     * @param reason 非法原因短句（中文，可回源展示）
     * @param badIds 坏 id 清单，去重升序留痕；参数级非法时可为空表
     */
    data class InvalidParameter(
        val reason: String,
        val badIds: List<String>,
    ) : StalePlan
}
