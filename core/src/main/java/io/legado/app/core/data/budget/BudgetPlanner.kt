package io.legado.app.core.data.budget

/**
 * 内存档位裁决结果：常驻内存 / 仅留索引 / 点击按需加载。
 *
 * 三档互斥，与打包下载的 [io.legado.app.core.pack.PackTier]（时机档位）解耦：
 * 本件只回答「这份数据在内存里留到什么程度」，不回答「包什么时候下」。
 */
enum class ResidentTier(val label: String) {
    /** 全量数据常驻堆内，查询零落盘。 */
    RESIDENT("常驻"),

    /** 只留条目 id 与定位偏移，正文 / 注文用时再读。 */
    INDEX_ONLY("索引"),

    /** 内存里不留副本，点击触发时才加载。 */
    ON_DEMAND("按需"),
}

/**
 * 单个数据域的裁决条目：档位 + 实际占用字节 + 未够档时的缺口与挤占来源。
 *
 * @param domainId 对应 [BudgetRequest.domainId]
 * @param tier 裁决档位
 * @param usedBytes 本档实际占用字节；按需档为 0
 * @param residentShortfallBytes 未进常驻时距常驻名额还差的字节；已常驻为 0
 * @param indexShortfallBytes 未进索引档时距索引名额还差的字节；已进索引或常驻为 0
 * @param blockedBy 先于本域装入常驻、把名额挤掉的域 id 清单（按装入顺序）；常驻档为空
 * @param reason 一句裁决说明，可直接回源展示
 */
data class PlanEntry(
    val domainId: String,
    val tier: ResidentTier,
    val usedBytes: Long,
    val residentShortfallBytes: Long,
    val indexShortfallBytes: Long,
    val blockedBy: List<String>,
    val reason: String,
)

/**
 * 一次预算裁决的完整结果：设备快照 + 各域条目 + 剩余字节。
 *
 * @param device 裁决所用设备预算（钳制后的快照）
 * @param entries 裁决条目；顺序为「常驻装入顺序 → 索引候选顺序」，同输入两次一致
 * @param remainingBytes 裁决后剩余可动用字节；永不为负
 */
data class Plan(
    val device: DeviceBudget,
    val entries: List<PlanEntry>,
    val remainingBytes: Long,
) {
    /** 按域 id 取条目；未登记返回 null，由上层结论件兜底。 */
    fun entryOf(domainId: String): PlanEntry? =
        entries.firstOrNull { it.domainId == domainId }
}

/**
 * 数据面内存预算贪心裁决内核（纯函数、零平台依赖，可纯 JVM 单测）。
 *
 * 为什么贪心够用：数据域数量是个位数到几十（注疏 / 典故 / 人物出场 / 字典 / 字表等），
 * 且单域不可切分——要么整域常驻、要么整域退索引，不存在「切一半字节装进去」的中间态；
 * 这种 0/1 装箱按「优先档高者先装、同档小字节先装」贪心，即可得到可解释、可复现的裁决，
 * 不需要背包求解。排序兜底键取 domainId 升序，保证同输入两次 plan 逐序一致。
 *
 * 裁决次序：
 * 1. 归一：负字节钳 0，优先档钳入 [0,9]；入参集合另建容器，不改写调用方原集合。
 * 2. 常驻轮：按排序逐个尝试，装得下才扣字节；装不下的记入索引候选，并记下当时已占常驻
 *    名额的域清单作为挤占来源。
 * 3. 索引轮：候选按同一顺序逐个尝试索引字节；仍装不下的落按需。
 * 4. 剩余字节输出前再钳一次非负，杜绝任何路径产生负剩余。
 */
object BudgetPlanner {

    /** 索引候选的内部载体：原始请求 + 常驻缺口 + 当时的挤占来源清单。 */
    private data class Deferred(
        val request: BudgetRequest,
        val residentShortfallBytes: Long,
        val blockedBy: List<String>,
    )

    /**
     * 对一批域诉求做内存档位裁决。
     *
     * @param requests 各域诉求快照；空清单返回剩余 = 设备可用字节的空计划
     * @param device 设备内存预算；非法入参已在 [DeviceBudget] 内钳制并标 sane
     */
    fun plan(requests: List<BudgetRequest>, device: DeviceBudget): Plan {
        // 归一：负字节钳 0，优先档越界钳入闭区间；copy 出副本，后续排序筛选不碰原对象。
        val normalized = requests.map { req ->
            req.copy(
                residentBytes = req.residentBytes.coerceAtLeast(0L),
                indexOnlyBytes = req.indexOnlyBytes.coerceAtLeast(0L),
                priority = req.priority.coerceIn(
                    BudgetRequest.PRIORITY_MIN,
                    BudgetRequest.PRIORITY_MAX,
                ),
            )
        }

        // 确定性排序：优先档降序；同档常驻字节少者优先；再同按 domainId 升序兜底。
        val ordered = normalized.sortedWith(
            compareBy(
                { -it.priority },
                { it.residentBytes },
                { it.domainId },
            ),
        )

        var remaining = device.availableBytes
        val residentIds = mutableListOf<String>()
        val entries = mutableListOf<PlanEntry>()
        val deferred = mutableListOf<Deferred>()

        // 第一轮：常驻。装得下才扣字节；装不下或未申请常驻的进索引候选。
        for (req in ordered) {
            val canTryResident = req.wantResident && req.residentBytes <= remaining
            if (canTryResident) {
                remaining -= req.residentBytes
                residentIds += req.domainId
                entries += PlanEntry(
                    domainId = req.domainId,
                    tier = ResidentTier.RESIDENT,
                    usedBytes = req.residentBytes,
                    residentShortfallBytes = 0L,
                    indexShortfallBytes = 0L,
                    blockedBy = emptyList(),
                    reason = "优先档 ${req.priority}，常驻名额内装入",
                )
            } else {
                val residentShortfall = if (req.wantResident) {
                    (req.residentBytes - remaining).coerceAtLeast(0L)
                } else {
                    0L
                }
                deferred += Deferred(
                    request = req,
                    residentShortfallBytes = residentShortfall,
                    blockedBy = residentIds.toList(),
                )
            }
        }

        // 第二轮：索引。候选按常驻轮同一顺序贪心；仍装不下的落按需。
        for (item in deferred) {
            val req = item.request
            if (req.indexOnlyBytes <= remaining) {
                remaining -= req.indexOnlyBytes
                val prefix = if (req.wantResident) "常驻名额不足，退回仅索引" else "未申请常驻，仅留索引"
                entries += PlanEntry(
                    domainId = req.domainId,
                    tier = ResidentTier.INDEX_ONLY,
                    usedBytes = req.indexOnlyBytes,
                    residentShortfallBytes = item.residentShortfallBytes,
                    indexShortfallBytes = 0L,
                    blockedBy = item.blockedBy,
                    reason = prefix,
                )
            } else {
                val indexShortfall = (req.indexOnlyBytes - remaining).coerceAtLeast(0L)
                val prefix = if (req.wantResident) "常驻与索引名额均不足" else "未申请常驻，索引名额亦不足"
                entries += PlanEntry(
                    domainId = req.domainId,
                    tier = ResidentTier.ON_DEMAND,
                    usedBytes = 0L,
                    residentShortfallBytes = item.residentShortfallBytes,
                    indexShortfallBytes = indexShortfall,
                    blockedBy = item.blockedBy,
                    reason = "$prefix，按需加载",
                )
            }
        }

        return Plan(
            device = device,
            entries = entries.toList(),
            remainingBytes = remaining.coerceAtLeast(0L),
        )
    }
}
