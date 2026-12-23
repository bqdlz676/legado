package io.legado.app.core.pack

/**
 * 一批规划结论：本轮可下片 + 推迟片及原因 + 自动带上的依赖片。
 *
 * @param downloads 本轮可下片，按清单原始次序；编排器逐片消费。
 * @param deferred 推迟片 packId → 原因；已装片不进本表（不是推迟，是已就绪）。
 * @param addedDependencies 因依赖关系自动带上的片 packId；用户未显式选中，UI 须明示
 * 「为下 A 也要下 B」，不得混进用户自选口径。
 */
data class Plan(
    val downloads: List<PackSpec>,
    val deferred: Map<String, String>,
    val addedDependencies: List<String>,
)

/** 依赖解析结果：是否被卡住 + 自动带上片的字节合计（用于扣本批预算）。 */
private data class DepOutcome(val blocked: Boolean, val addedBytes: Long)

/**
 * 下载规划器：给定已装片集合、当前时机快照与用户选择，算出下一批可下片。
 *
 * 判定闸口按次序收口（前一道不过就不看后一道，原因不互相覆盖）：
 * 已装 → 跳过；未显式选中 → 推迟「未选中」；档位开关 / 全局网络充电开关 / 档位时机不符
 * → 推迟；前置片未就绪 → 推迟；依赖未选中且自动带上关闭 → 推迟；单片超单片预算 → 推迟；
 * 空间预检不过 → 推迟；累计超本批总预算 → 推迟。空清单 / 无网 / 存储不足一律给 reason，
 * 不抛异常。
 *
 * 预算口径：单片预算对齐契约第三节 P2 单片 ≤40 MiB；总预算由装配层按前台 / 闲时策略注入。
 */
class PackPlanner(
    private val storageGuard: StorageGuard,
    /** 本批总下载字节封顶；超过的片顺延到下一批。 */
    private val totalBudgetBytes: Long,
    /** 单片字节上限；契约 P2 单片 ≤40 MiB，P3 单部 ≤20 MiB 由装配层按档收紧。 */
    private val perPackBudgetBytes: Long = DEFAULT_PER_PACK_BUDGET,
) {

    /**
     * 规划一批。
     *
     * @param manifest 数据包清单；畸形回落空清单时返空 Plan。
     * @param installed 已装片 packId 集合（来自 [PackStore]）。
     * @param network 当前网络快照。
     * @param power 当前电量快照。
     * @param selection 用户选择；缺省为空选择（一片未选，不默认全量）。
     */
    fun plan(
        manifest: PackManifest,
        installed: Set<String>,
        network: NetworkState,
        power: PowerState,
        selection: PackSelection = PackSelection.empty(),
    ): Plan {
        if (!manifest.available || manifest.specs.isEmpty()) {
            return Plan(emptyList(), emptyMap(), emptyList())
        }

        val downloads = ArrayList<PackSpec>()
        val deferred = LinkedHashMap<String, String>()
        val addedDeps = LinkedHashSet<String>()
        var budgetLeft = totalBudgetBytes.coerceAtLeast(0L)

        for (spec in manifest.specs) {
            if (spec.packId in installed) continue
            // 废弃片不参与规划：已登记 deprecated 的片既不下也不自动带上，避免旧片回流。
            if (!spec.usable) {
                deferred[spec.packId] = "已废弃片：${spec.deprecationReason ?: "清单标记 deprecated"}"
                continue
            }
            // 已作为依赖被上层自动带上并入下载集：不再走未选中闸，避免重复记 deferred。
            if (spec.packId in addedDeps) continue

            if (!selection.isChosen(spec.packId)) {
                deferred[spec.packId] = "未选中：用户未显式选择该片"
                continue
            }

            val reason = gateReason(spec, network, power, selection, budgetLeft)
            if (reason != null) {
                deferred[spec.packId] = reason
                continue
            }

            val dep = resolveDependencies(
                spec, manifest, installed, network, power, selection,
                downloads, deferred, addedDeps, budgetLeft,
            )
            if (dep.blocked) continue
            budgetLeft -= dep.addedBytes

            downloads.add(spec)
            budgetLeft -= spec.bytes
        }
        return Plan(downloads, deferred, addedDeps.toList())
    }

    /**
     * 依赖解析：前置片已装不算缺；已选未装的前置片留待下一批；未选前置片按开关自动带上。
     * 自动带上只解一层，传递依赖由下一批规划补齐，避免本轮递归扩出用户选择范围。
     */
    private fun resolveDependencies(
        spec: PackSpec,
        manifest: PackManifest,
        installed: Set<String>,
        network: NetworkState,
        power: PowerState,
        selection: PackSelection,
        downloads: ArrayList<PackSpec>,
        deferred: LinkedHashMap<String, String>,
        addedDeps: LinkedHashSet<String>,
        budgetLeft: Long,
    ): DepOutcome {
        val missing = spec.requires.filter { it !in installed }
        if (missing.isEmpty()) return DepOutcome(blocked = false, addedBytes = 0L)

        val chosenPending = missing.filter { it in selection.chosen }
        if (chosenPending.isNotEmpty()) {
            deferred[spec.packId] = "前置片未就绪：${chosenPending.joinToString("、")}"
            return DepOutcome(blocked = true, addedBytes = 0L)
        }

        val unchosen = missing.filter { it !in selection.chosen }
        if (unchosen.isNotEmpty() && !selection.autoIncludeDependencies) {
            deferred[spec.packId] = "依赖未选中：${unchosen.joinToString("、")}（自动带上已关闭）"
            return DepOutcome(blocked = true, addedBytes = 0L)
        }

        var addedBytes = 0L
        for (depId in unchosen) {
            val depSpec = manifest.specOf(depId)
            if (depSpec == null) {
                deferred[spec.packId] = "前置片未登记：$depId"
                return DepOutcome(blocked = true, addedBytes = 0L)
            }
            val depReason = gateReason(depSpec, network, power, selection, budgetLeft - addedBytes)
            if (depReason != null) {
                deferred[depId] = depReason
                deferred[spec.packId] = "依赖未就绪：$depId"
                return DepOutcome(blocked = true, addedBytes = 0L)
            }
            addedDeps.add(depId)
            downloads.add(depSpec)
            addedBytes += depSpec.bytes
        }
        return DepOutcome(blocked = false, addedBytes = addedBytes)
    }

    /** 逐闸口算推迟原因；null 表示本批可下。 */
    private fun gateReason(
        spec: PackSpec,
        network: NetworkState,
        power: PowerState,
        selection: PackSelection,
        budgetLeft: Long,
    ): String? {
        if (!selection.isTierEnabled(spec.tier)) return "档位 ${spec.tier.name} 未启用"

        if (!network.online) return "无可用网络，推迟到联网时机"
        if (selection.wifiOnly && !network.wifi) return "全局仅 WiFi：当前为蜂窝网络"
        if (!selection.allowMetered && !network.wifi) return "未允许蜂窝下载：当前为蜂窝网络"
        if (selection.chargingOnly && !power.charging) return "全局仅充电：当前未充电"

        spec.tier.eligibilityReason(network, power)?.let { return it }

        if (spec.bytes > perPackBudgetBytes) {
            return "单片超预算：${spec.bytes} 字节，上限 $perPackBudgetBytes 字节"
        }

        when (val guard = storageGuard.ensure(spec.bytes)) {
            is StorageGuard.GuardResult.Denied -> return guard.reason
            StorageGuard.GuardResult.Ok -> Unit
        }

        if (spec.bytes > budgetLeft) {
            return "本批总预算封顶：剩余 $budgetLeft 字节，本片 ${spec.bytes} 字节"
        }
        return null
    }

    companion object {
        /** 默认单片上限 40 MiB：契约第三节 P2 闲时增量单片口径。 */
        const val DEFAULT_PER_PACK_BUDGET: Long = 40L * 1024L * 1024L
    }
}
