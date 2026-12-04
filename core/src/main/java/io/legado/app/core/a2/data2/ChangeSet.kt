package io.legado.app.core.a2.data2

/** 变更口径：全量重灌、增量追加、新旧混杂。 */
enum class ChangeKind { FULL, INCREMENTAL, MIXED }

/** 原始行：键、行版本、载荷。解析层已把文本转成结构，非法行在规划层隔离。 */
data class RawRow(
    val key: String,
    val version: Long,
    val payload: String,
)

/** 被隔离的坏行：键与隔离原因，不进正式变更集。 */
data class QuarantinedRow(
    val key: String,
    val reason: String,
)

/**
 * 变更规划回执：口径分类、可用行、隔离行、基版本与目标版本。
 *
 * 为什么坏行隔离而不是整批拒收：单行写坏不应拖垮整域同步；隔离行单列，上层可按原因修数。
 */
data class ChangePlan(
    val kind: ChangeKind,
    val okRows: List<RawRow>,
    val quarantined: List<QuarantinedRow>,
    val baseVersion: Long,
    val targetVersion: Long,
)

/**
 * 变更集规划器：先隔离非法行，再按行版本相对基版本判全量/增量/混杂。
 *
 * 判定口径：可用行版本都高于基版本为增量；都不高于为全量；两者都有为混杂。
 * 空可用行默认全量，避免空集被误判成增量。
 */
object ChangePlanner {

    /**
     * @param rows 待规划原始行。
     * @param baseVersion 上一同步基版本；行版本高于它视为增量行。
     * @param targetVersion 本次目标版本，仅留痕不改写行。
     */
    fun plan(rows: List<RawRow>, baseVersion: Long, targetVersion: Long): ChangePlan {
        val okRows = mutableListOf<RawRow>()
        val quarantined = mutableListOf<QuarantinedRow>()

        for (row in rows) {
            when {
                row.key.isBlank() -> quarantined += QuarantinedRow(row.key, "键为空")
                row.version < 0L -> quarantined += QuarantinedRow(row.key, "版本号为负")
                else -> okRows += row
            }
        }

        val hasIncremental = okRows.any { it.version > baseVersion }
        val hasFull = okRows.any { it.version <= baseVersion }
        val kind = when {
            okRows.isEmpty() -> ChangeKind.FULL
            hasIncremental && hasFull -> ChangeKind.MIXED
            hasIncremental -> ChangeKind.INCREMENTAL
            else -> ChangeKind.FULL
        }

        return ChangePlan(
            kind = kind,
            okRows = okRows,
            quarantined = quarantined,
            baseVersion = baseVersion,
            targetVersion = targetVersion,
        )
    }
}
