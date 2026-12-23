package io.legado.app.core.settings.items.store

import io.legado.app.core.settings.items.model.SettingValue

/**
 * 旧版本迁移：缺键补默认、废弃键清理并留痕（纯 JVM，纯函数）。
 *
 * 为什么两步都留痕：补缺是「新认识的键给了出厂值」，清理是「旧版本残留键被移除」；
 * 两类痕迹都要能回查，避免用户看到某项突然出现 / 消失却找不到来源。本件不读时钟，
 * 新快照时间戳由 [apply] 的 `nowMs` 入参带入。
 */
object SettingMigrate {

    /** 迁移留痕封闭族。 */
    sealed interface MigrationTrace {
        /** 缺键补默认：[key] 在旧快照缺失，按 [default] 补上。 */
        data class MissingKeyFilled(val key: String, val default: SettingValue) : MigrationTrace

        /** 废弃键清理：[key] 为旧版本残留，[oldValue] 为被移除时的原值（留痕不丢弃信息）。 */
        data class DeprecatedKeyRemoved(val key: String, val oldValue: SettingValue) : MigrationTrace
    }

    /**
     * 迁移计划：补缺表、清理表与留痕清单；不可变。
     * @param sourceVersion 迁移前快照版本号。
     * @param targetVersion 迁移目标版本号。
     */
    data class MigrationPlan(
        val sourceVersion: Int,
        val targetVersion: Int,
        val filled: Map<String, SettingValue>,
        val removed: List<String>,
        val trace: List<MigrationTrace>,
    )

    /**
     * 计算迁移计划（不落盘、不改快照）。
     *
     * @param snapshot 旧快照。
     * @param defaults 当前版本认识的键及其出厂默认；缺键从中补。
     * @param deprecatedKeys 废弃键清单；旧快照中命中即清理。
     * @param targetVersion 迁移目标版本号。
     */
    fun plan(
        snapshot: SettingSnapshot,
        defaults: Map<String, SettingValue>,
        deprecatedKeys: Set<String>,
        targetVersion: Int,
    ): MigrationPlan {
        val filled = defaults.filterKeys { key -> !snapshot.contains(key) }
        val removed = snapshot.keys().filter { it in deprecatedKeys }.sorted()

        val trace = mutableListOf<MigrationTrace>()
        filled.forEach { (key, default) ->
            trace.add(MigrationTrace.MissingKeyFilled(key, default))
        }
        removed.forEach { key ->
            snapshot[key]?.let { old ->
                trace.add(MigrationTrace.DeprecatedKeyRemoved(key, old))
            }
        }

        return MigrationPlan(
            sourceVersion = snapshot.version,
            targetVersion = targetVersion,
            filled = filled.toMap(),
            removed = removed,
            trace = trace.toList(),
        )
    }

    /**
     * 把计划落到一份新快照：去掉废弃键、补上缺键默认，版本号与时间戳刷新。
     * 原快照不被修改；[nowMs] 由调用方入参。
     */
    fun apply(plan: MigrationPlan, snapshot: SettingSnapshot, nowMs: Long): SettingSnapshot {
        val base = snapshot.entries - plan.removed
        val merged = base + plan.filled
        return SettingSnapshot(
            version = plan.targetVersion,
            timestampMs = nowMs,
            values = merged,
        )
    }
}
