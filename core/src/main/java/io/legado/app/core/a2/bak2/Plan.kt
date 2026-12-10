package io.legado.app.core.a2.bak2

/**
 * 备份类型：全量打包清单内全部表；增量只打包自基准快照后发生变动的表。
 *
 * 为什么类型单独成枚举而不是布尔：后续若再加差异合并、归档清理等备份形态，
 * 回执与统计按枚举分支收口，避免布尔位语义随扩张漂移。
 */
enum class BackupKind {
    /** 全量：基准缺失或无任何增量依据时，必须把清单整体带走。 */
    FULL,

    /** 增量：基准可用且能逐表比对时间戳，只带走变动表。 */
    INCREMENTAL,
}

/**
 * 一张表在当前清单里的版本戳。
 *
 * @param table 表名；与基准清单同名字段对齐
 * @param modifiedAt 表内容最近修改时间戳（毫秒）；越大越新
 */
data class TableEntry(
    val table: String,
    val modifiedAt: Long,
)

/**
 * 一次备份计划的回执：类型裁决、降级标记与待打包表清单。
 *
 * 为什么把裁决结果落成回执而不是直接返表名列表：上层需要区分「这是无据可依的全量」
 * 与「基准尚在、只是本轮无变动的全量」，也要留痕空输入；静默吞掉标记会让统计与
 * 恢复对账缺一条依据。
 *
 * @param kind 裁决出的备份类型
 * @param baseMissing 基准快照缺失，已被迫降级为全量
 * @param emptyInput 输入清单为空，未产生任何打包对象
 * @param changedTables 本次计划实际待打包的表名；空清单时为空
 */
data class BackupPlan(
    val kind: BackupKind,
    val baseMissing: Boolean,
    val emptyInput: Boolean,
    val changedTables: List<String>,
)

/**
 * 备份计划裁决：按表清单与时间戳判增量；基准缺失降级全量；空清单返空。
 *
 * 为什么比对口径放在本对象内：增量判定依赖「同名表、时间戳更新即变动」这一条不变量，
 * 收口在一处可避免上层各自实现出「按表名集合差集」等口径不一致的版本。
 */
object BackupPlanner {

    /**
     * 裁决一次备份计划。
     *
     * @param current 当前待备份清单；空清单直接标 emptyInput
     * @param base 上一轮基准快照清单；null 表示基准缺失，标 baseMissing 降级全量
     */
    fun plan(current: List<TableEntry>, base: List<TableEntry>?): BackupPlan {
        if (current.isEmpty()) {
            return BackupPlan(
                kind = BackupKind.FULL,
                baseMissing = false,
                emptyInput = true,
                changedTables = emptyList(),
            )
        }

        if (base == null) {
            // 基准缺失时无任何增量依据，只能整包带走；标记 baseMissing 供上层补建基准。
            return BackupPlan(
                kind = BackupKind.FULL,
                baseMissing = true,
                emptyInput = false,
                changedTables = current.map { it.table },
            )
        }

        val baseStamp: Map<String, Long> = base.associate { it.table to it.modifiedAt }
        val changed: List<String> = current.filter { entry ->
            val stamp = baseStamp[entry.table]
            // 基准中没有该表视为新增；时间戳相等视为未变动，避免整包回带未改数据。
            stamp == null || entry.modifiedAt > stamp
        }.map { it.table }

        val kind = if (changed.isEmpty()) BackupKind.FULL else BackupKind.INCREMENTAL
        return BackupPlan(
            kind = kind,
            baseMissing = false,
            emptyInput = false,
            changedTables = changed,
        )
    }
}
