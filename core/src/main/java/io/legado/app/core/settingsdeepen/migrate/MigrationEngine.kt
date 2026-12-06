package io.legado.app.core.settingsdeepen.migrate

import io.legado.app.core.settings.items.model.SettingValue

/**
 * 迁移编排引擎：映射回填 → 冲突裁决 → 合并出新快照值表（纯 JVM，不读时钟不碰 IO）。
 *
 * 为什么回填与冲突分两步走：回填管「新键缺值」，冲突管「新旧都在」；两步结论各自留痕，
 * 合并表只做最终汇总，避免一条路径同时负责补缺和取舍而互相覆盖。
 */
object MigrationEngine {

    /**
     * 迁移回执：合并后的值表 + 回填留痕 + 冲突留痕 + 版本与时间戳。
     *
     * @param merged 合并后的新键值表；新值优先，缺键由旧值回填。
     * @param backfilled 本次补缺的回填留痕清单。
     * @param conflicts 新旧并存且保留新值的冲突清单；旧值在此留痕备查。
     * @param version 迁移目标版本号；不得为负。
     * @param migratedAtMs 迁移时间戳（毫秒）；由调用方入参，本件不读系统时钟。
     */
    data class MigrationReport(
        val merged: Map<String, SettingValue>,
        val backfilled: List<MigrationBackfill.Backfilled>,
        val conflicts: List<MigrationConflict.Outcome.KeptNew>,
        val version: Int,
        val migratedAtMs: Long,
    ) {
        /** 合并后键值条数。 */
        fun size(): Int = merged.size
    }

    /**
     * 执行一次迁移。
     *
     * @param mapping 旧 → 新映射表。
     * @param oldValues 旧快照键值表（旧键名）。
     * @param currentNewValues 当前新快照键值表（新键名）；迁移基准，不被修改。
     * @param targetVersion 迁移目标版本号。
     * @param nowMs 迁移时间戳（毫秒）。
     */
    fun run(
        mapping: MigrationMap,
        oldValues: Map<String, SettingValue>,
        currentNewValues: Map<String, SettingValue>,
        targetVersion: Int,
        nowMs: Long,
    ): MigrationReport {
        require(targetVersion >= 0) { "迁移版本号不得为负: $targetVersion" }
        require(nowMs >= 0) { "时间戳不得为负: $nowMs" }

        // 第一步：缺键回填；已有新键不被回填覆盖。
        val backfill = MigrationBackfill.fill(mapping, oldValues, currentNewValues)

        // 第二步：新旧并存的冲突逐条裁决；新值优先，旧值留痕。
        val conflicts = mutableListOf<MigrationConflict.Outcome.KeptNew>()
        mapping.entries.forEach { entry ->
            val oldValue = oldValues[entry.oldKey]
            val newValue = currentNewValues[entry.newKey]
            when (val outcome = MigrationConflict.resolve(entry.newKey, oldValue, newValue)) {
                is MigrationConflict.Outcome.KeptNew -> conflicts.add(outcome)
                else -> Unit
            }
        }

        // 第三步：新快照为底，叠回填；冲突键保留新值，不进合并覆盖。
        val merged = currentNewValues + backfill.filled

        return MigrationReport(
            merged = merged,
            backfilled = backfill.traces.toList(),
            conflicts = conflicts.toList(),
            version = targetVersion,
            migratedAtMs = nowMs,
        )
    }
}
