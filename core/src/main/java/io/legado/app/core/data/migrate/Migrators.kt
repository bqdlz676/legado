package io.legado.app.core.data.migrate

/**
 * 一步迁移的产出：迁移后的清单视图 + 本步补的字段 + 本步丢的字段。
 *
 * 为什么不直接返 Map：只返 Map 就补了什么、丢了什么都留不下痕，[MigrateReport] 无米下锅；
 * 三类清单随产出一起交回，执行层据此逐步留痕。
 */
data class MigrationOutcome(
    val next: Map<String, Any?>,
    val patched: List<String>,
    val dropped: List<DroppedField>,
)

/**
 * 迁移函数签名：旧清单 Map 进，[MigrationOutcome] 出。
 *
 * 纯函数硬约束：不得改写入参 Map、不读写磁盘、不读时钟、不碰网络；同一输入两次产出一致。
 * 入参复制由各迁移函数自行保证（先包一层 LinkedHashMap 再改）。
 */
typealias MigrateFn = (Map<String, Any?>) -> MigrationOutcome

/**
 * 注册表一条版本边：[from] 版本经 [fn] 升到 [to] 版本；[label] 进报告留痕。
 */
data class MigrationEntry(
    val from: SchemaVersion,
    val to: SchemaVersion,
    val label: String,
    val fn: MigrateFn,
)

/**
 * 迁移注册表与执行器：按 `from→to` 登记纯函数迁移，装配可达链并逐步落地。
 *
 * 为什么注册表可注入：判定闸默认走内置 [DEFAULT]；测试与未来接线方可自建小注册表
 * 验证多跳链序，不必为造链去改内置示例。注册表本身不持有磁盘句柄，全部动作收在内存 Map。
 */
class Migrators(
    private val entries: List<MigrationEntry>,
) {

    /**
     * 装配从 [start] 到 [target] 的邻接链；无可达路径返回空表。
     *
     * 口径：起点 ≥ 终点不迁移；每步取与当前起点相接、且版本高于当前的边；中途断边、
     * 成环或步数超出注册边数即判无链，不硬凑一条半程链交回判定层。
     */
    fun chain(start: SchemaVersion, target: SchemaVersion): List<MigrationStep> {
        if (!start.valid || !target.valid) return emptyList()
        if (start >= target) return emptyList()

        val byFrom = entries.groupBy { it.from }
        val steps = mutableListOf<MigrationStep>()
        var current = start
        repeat(entries.size + 1) {
            if (current >= target) return steps
            val edge = byFrom[current]?.firstOrNull { it.to > current } ?: return emptyList()
            steps += MigrationStep(edge.from, edge.to)
            current = edge.to
        }
        return emptyList()
    }

    /**
     * 按 [chain] 逐步执行迁移，汇总成 [MigrateReport]；链为空时原样回带数据并记空跑。
     *
     * 入参 Map 不被改写：每步函数先复制再改，链执行完原始视图仍保持调用方交入时的样子。
     */
    fun applyChain(data: Map<String, Any?>, chain: List<MigrationStep>): MigrateReport {
        if (chain.isEmpty()) {
            return MigrateReport(
                startedFrom = SchemaVersion.INVALID,
                endedAt = SchemaVersion.INVALID,
                steps = emptyList(),
                patchedFields = emptyList(),
                droppedFields = emptyList(),
                notes = listOf("迁移链为空，清单未改动"),
            )
        }

        var current = data
        val stepReports = mutableListOf<StepReport>()
        val allPatched = mutableListOf<String>()
        val allDropped = mutableListOf<DroppedField>()

        for (step in chain) {
            val entry = entries.firstOrNull { it.from == step.from && it.to == step.to }
                ?: continue
            val outcome = entry.fn(current)
            current = outcome.next
            stepReports += StepReport(step.from, step.to, outcome.patched, outcome.dropped)
            allPatched += outcome.patched
            allDropped += outcome.dropped
        }

        return MigrateReport(
            startedFrom = chain.first().from,
            endedAt = chain.last().to,
            steps = stepReports,
            patchedFields = allPatched.distinct(),
            droppedFields = allDropped.map { it.field }.distinct(),
            notes = stepReports.map { it.to.canonical },
        )
    }

    companion object {

        /** 内置注册表：现仅登记 0→1 示例迁移；后续新 schema 边在此追加，不另开注册表。 */
        val DEFAULT: Migrators = Migrators(listOf(migration0To1()))

        /**
         * 0→1 示例迁移：旧清单缺域计数时补保守默认值；同时移除已废弃的顶层单串域标签位。
         *
         * 背景：0 版清单根没有域计数字段，1 版以 `domainCount` 收口域汇总计数；旧表缺键不猜
         * 实测值，补 0 交体检层后续核对。旧顶层 `legacyDomainLabel` 自 1 版起域标签归
         * `domains` 段各域自带 label，该单串位废弃，移出清单并在报告点名。
         */
        private fun migration0To1(): MigrationEntry {
            val from = SchemaVersion.parse(0)
            val to = SchemaVersion.parse(1)
            return MigrationEntry(
                from = from,
                to = to,
                label = "0→1：补域计数默认值，移除废弃顶层域标签",
            ) { input ->
                // 先复制再改：入参 Map 保持原样，满足纯函数口径。
                val next = LinkedHashMap<String, Any?>(input)
                val patched = mutableListOf<String>()
                val dropped = mutableListOf<DroppedField>()

                if (!next.containsKey("domainCount")) {
                    next["domainCount"] = 0
                    patched += "domainCount"
                }
                if (!next.containsKey("entryCount")) {
                    next["entryCount"] = 0
                    patched += "entryCount"
                }

                val deprecatedKey = "legacyDomainLabel"
                if (next.remove(deprecatedKey) != null) {
                    dropped += DroppedField(
                        field = deprecatedKey,
                        reason = "1 版起域标签归 domains 段各域 label，顶层单串位废弃",
                    )
                }

                MigrationOutcome(next, patched, dropped)
            }
        }
    }
}
