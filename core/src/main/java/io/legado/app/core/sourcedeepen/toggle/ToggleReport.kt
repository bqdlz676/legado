package io.legado.app.core.sourcedeepen.toggle

/**
 * 批量启停计数回报（纯 JVM 只读数据）。
 *
 * @param requestedExplicit 显式 id 条目数（含重复与越界，归集前口径）
 * @param matched 去重后命中库存的规则数
 * @param changed 状态被实际改写的条数
 * @param noop 已处于目标态、未改写的条数
 * @param missing 越界剔除的显式 id 数（库存中不存在）
 * @param duplicate 并集中重复出现、被去重压掉的条目数
 */
data class ToggleCounts(
    val requestedExplicit: Int,
    val matched: Int,
    val changed: Int,
    val noop: Int,
    val missing: Int,
    val duplicate: Int,
)

/**
 * 批量启停封闭结果：成功 / 空表 / 参数非法，三态互斥禁 `null`。
 */
sealed interface TogglePlan {

    /**
     * 成功：选择条件已归集、去重、越界剔除并出计数回报。
     *
     * @param action 本轮批量动作方向
     * @param snapshot 入选规则应用目标态后的快照（未回写入参库存）
     * @param matchedIds 去重后命中库存的 id 清单（首次出现顺序）
     * @param changedIds 状态被实际改写的 id 清单
     * @param noopIds 已处于目标态、未改写的 id 清单
     * @param missingIds 越界剔除的显式 id 清单（请求顺序，去重）
     * @param duplicateIds 重复出现被去重压掉的 id 清单
     * @param counts 计数回报，见 [ToggleCounts]
     */
    data class Success(
        val action: ToggleAction,
        val snapshot: List<ToggleRule>,
        val matchedIds: List<String>,
        val changedIds: List<String>,
        val noopIds: List<String>,
        val missingIds: List<String>,
        val duplicateIds: List<String>,
        val counts: ToggleCounts,
    ) : TogglePlan

    /**
     * 空表：库存为空，出空回执而非崩溃。
     *
     * @param reason 空表原因短句（中文，可回源展示）
     */
    data class Empty(val reason: String) : TogglePlan

    /**
     * 参数非法：库存坏 id 或选择条件含空白显式 id，未进入归集。
     *
     * @param reason 非法原因短句（中文，可回源展示）
     * @param badIds 坏 id 清单，去重升序留痕
     */
    data class InvalidParameter(
        val reason: String,
        val badIds: List<String>,
    ) : TogglePlan
}
