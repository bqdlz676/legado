package io.legado.app.model.unresolved

/**
 * 自愈探测分桶（对齐 `data_scripts/retry-unresolved.py` 五类口径，互不混计）：
 *
 * - [SOLVED_CANDIDATE] 候选命中：候选页可达、取回正文且命中对象；证据落 `_evidence/` 候选区，
 *   只进复核清单，**不回写主表**；
 * - [SOURCE_DEAD] 源站不可达：5xx / 限流 / 隧道失败 / DNS / 连接拒绝 / 超时握手；
 * - [PAGE_NOT_FOUND] 页面无此条：站点可达、正文取回，但内容里查不到该对象；
 * - [PARSE_FAIL] 解析失败：可达但正文为空 / 二进制乱码 / Content-Type 不可用 / 鉴权受限；
 * - [NO_URL] 辅助桶：nextSources 全是本地派生源（URL=-），本轮无可探测 URL。
 */
enum class SelfHealBucket(val label: String) {
    SOLVED_CANDIDATE("SOLVED-CANDIDATE"),
    SOURCE_DEAD("SOURCE-DEAD"),
    PAGE_NOT_FOUND("PAGE-NOT-FOUND"),
    PARSE_FAIL("PARSE-FAIL"),
    NO_URL("NO-URL");

    companion object {
        /** 按脚本分桶标签反查；未登记标签返 null。 */
        fun fromLabel(label: String): SelfHealBucket? =
            entries.firstOrNull { it.label == label }
    }
}

/**
 * 单源探测明细（对齐脚本逐源留痕口径）：源名 / URL / 既有结果留痕。
 */
data class ProbeSource(
    val name: String,
    val url: String,
    val priorResult: String,
)

/**
 * 自愈探测回执（应用私有流水记录，非 assets、不回写主表 / manifest）。
 *
 * schema（方案 §5.3 回执口径）：
 * - [ledgerId] 锚定台账条目 id；[domain] 域冗余快照；
 * - [sourceName] / [sourceUrl] 命中 / 判定所依据的候选源；
 * - [bucket] 分桶标签（见 [SelfHealBucket]；骨架占位态用 [SKELETON_SKIPPED_LABEL]，不属于五桶）；
 * - [probedAtUtc] 探测时间（UTC ISO 串）；[evidenceName] 候选证据件名（仅件名，本体归流水线落 `_evidence/`）；
 * - [policy] / [attemptsAtProbe] 探测时策略与轮次快照；[note] 留痕说明。
 */
data class SelfHealReceipt(
    val ledgerId: String,
    val domain: String,
    val sourceName: String,
    val sourceUrl: String,
    val bucket: String,
    val probedAtUtc: String,
    val evidenceName: String,
    val policy: String,
    val attemptsAtProbe: Int,
    val note: String,
) {
    companion object {
        /** 骨架 / 离线跳过占位标签：不是脚本五桶之一，仅用于本轮假实现留痕，不参与分桶计数。 */
        const val SKELETON_SKIPPED_LABEL = "SKIPPED-SKELETON"
    }
}

/**
 * 单条探测结果：分桶 + 逐源明细 + 候选证据件名；命中态由执行体收口为候选标记，不落主表。
 */
data class ProbeOutcome(
    val bucket: SelfHealBucket?,
    val sources: List<ProbeSource> = emptyList(),
    val evidenceName: String = "",
    val note: String = "",
)
