package io.legado.app.core.a2.settings2

/**
 * 迁移回执状态：MIGRATED 迁入；NO_SOURCE 源键缺失跳过；KEEP_TARGET 目标已存不覆盖；
 * INVALID_MAPPING 映射本身空键。
 */
enum class MigrateStatus { MIGRATED, NO_SOURCE, KEEP_TARGET, INVALID_MAPPING }

/** 一条旧键 → 新键映射。 */
data class MigrationMapping(val oldKey: String, val newKey: String)

/** 已迁入条目：旧键、新键、搬过去的值。 */
data class MigratedEntry(val oldKey: String, val newKey: String, val value: String)

/** 迁移结果与分状态计数。 */
data class MigrationResult(
    val migrated: List<MigratedEntry>,
    val noSource: Int,
    val keepTarget: Int,
    val invalidMapping: Int,
)

/**
 * 旧键到新键迁移器。
 *
 * 为什么目标已存不覆盖：新键可能已被新配置手写过，旧值回灌会冲掉当前选择；
 * 保留目标值，只在空位迁入，迁移才可回滚、可对账。
 */
class Migrator {

    private var noSource = 0
    private var keepTarget = 0
    private var invalidMapping = 0
    private val migrated = mutableListOf<MigratedEntry>()

    /**
     * 按映射表逐条迁移 source 中的值到新键；occupiedTargets 为已被占用的目标键集。
     * 源键缺失标 NO_SOURCE 跳过；目标已存标 KEEP_TARGET 不覆盖；空旧/新键标 INVALID_MAPPING。
     */
    fun migrate(
        mappings: List<MigrationMapping>,
        source: Map<String, String>,
        occupiedTargets: Set<String>,
    ): MigrationResult {
        migrated.clear()
        noSource = 0
        keepTarget = 0
        invalidMapping = 0
        for (mapping in mappings) {
            if (mapping.oldKey.isBlank() || mapping.newKey.isBlank()) {
                invalidMapping++
                continue
            }
            if (!source.containsKey(mapping.oldKey)) {
                noSource++
                continue
            }
            if (occupiedTargets.contains(mapping.newKey)) {
                keepTarget++
                continue
            }
            migrated.add(
                MigratedEntry(mapping.oldKey, mapping.newKey, source.getValue(mapping.oldKey)),
            )
        }
        return MigrationResult(migrated.toList(), noSource, keepTarget, invalidMapping)
    }

    /** 迁移侧计数并入登记侧快照；非法映射累计进 invalid 总账。 */
    fun snapshot(base: SettingsStats): SettingsStats = base.copy(
        noSource = noSource.toLong(),
        keepTarget = keepTarget.toLong(),
        migrated = migrated.size.toLong(),
        invalid = base.invalid + invalidMapping,
    )
}
