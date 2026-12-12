package io.legado.app.core.a2.preset2

/**
 * 单步迁移定义。
 *
 * @param fromVersion 迁移起始版本
 * @param toVersion 迁移目标版本
 * @param transform 版本间配置变换；纯函数，不持有外部状态
 */
data class MigrationStep(
    val fromVersion: Int,
    val toVersion: Int,
    val transform: (PresetConfig) -> PresetConfig,
)

/**
 * 迁移结果回执。
 *
 * @param result 迁移后的预设；未达目标时为止步时的配置
 * @param applied 实际应用的目标版本序列
 * @param tag 三态标记：已达目标 / 止步钳制 / 非法输入
 */
data class MigrateResult(
    val result: PresetConfig,
    val applied: List<Int>,
    val tag: EntryTag,
)

/**
 * 预设版本迁移器：按步骤链逐级升到目标版本。
 *
 * 为什么步骤显式成链而不是按版本号批量改：跨版本字段改名 / 缺项补齐必须逐版
 * 留痕，跳版迁移容易丢中间变换；本件只沿给定步骤走，不臆造未定义的迁移。
 */
object PresetMigrator {

    /**
     * 把 [config] 沿 [steps] 迁到 [targetVersion]。
     * 版本非正或要求降级时不执行变换，收口原配置并标 INVALID。
     */
    fun migrate(config: PresetConfig, targetVersion: Int, steps: List<MigrationStep>): MigrateResult {
        if (config.version <= 0 || targetVersion <= 0) {
            return MigrateResult(config, emptyList(), EntryTag.INVALID)
        }
        if (targetVersion < config.version) {
            return MigrateResult(config, emptyList(), EntryTag.INVALID)
        }
        var current = config
        val applied = mutableListOf<Int>()
        var cursor = config.version
        while (cursor < targetVersion) {
            val step = steps.firstOrNull { it.fromVersion == cursor } ?: break
            // 迁移器负责升版本：transform 只改取值不动 version，若此处不落 toVersion，
            // 结果版本会停在起点，下次迁移会把同一步再跑一遍（重复补项）。
            current = step.transform(current).copy(version = step.toVersion)
            cursor = step.toVersion
            applied += cursor
        }
        val tag = when {
            cursor == targetVersion -> EntryTag.ASSUMED
            else -> EntryTag.CLAMPED
        }
        return MigrateResult(current, applied, tag)
    }

    /** 是否为降级方向：目标版本低于当前版本。 */
    fun isDowngrade(fromVersion: Int, targetVersion: Int): Boolean =
        targetVersion < fromVersion

    /**
     * 步骤链能否从当前版本走到目标版本；只判可达性，不执行变换。
     * 版本非正或降级返回 false。
     */
    fun canReach(config: PresetConfig, targetVersion: Int, steps: List<MigrationStep>): Boolean {
        if (config.version <= 0 || targetVersion <= 0 || isDowngrade(config.version, targetVersion)) return false
        var cursor = config.version
        while (cursor < targetVersion) {
            val step = steps.firstOrNull { it.fromVersion == cursor } ?: return false
            cursor = step.toVersion
        }
        return true
    }
}
