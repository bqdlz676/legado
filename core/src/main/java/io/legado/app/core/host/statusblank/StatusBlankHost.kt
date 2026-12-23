package io.legado.app.core.host.statusblank

/**
 * 顶栏空态迁移器（纯 JVM，可单测）。
 *
 * 判据对应：
 * - 时刻缺失：文案键 blank.time-missing，建议等待系统时刻回填；
 * - 电量未知：文案键 blank.batt-unknown，建议等待电量广播回填；
 * - 时长非法：文案键 blank.duration-illegal，建议阅读时长读数回填后再提示；
 * - 未登记类型码走 Degraded 兜底留白；描述符缺失走 Empty；损坏类型码走 Failed。
 */
class StatusBlankHost {

    /** 最近一次收口结果；初始为未登记空态，不使用 null。 */
    var outcome: BlankOutcome = BlankOutcome.Empty(
        reasonKey = "blank.initial",
        suggestion = "空态描述尚未登记，先按通用留白处理",
    )
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: StatusBlankStats = StatusBlankStats.Empty
        private set

    /** 时刻缺失空态。 */
    fun timeMissing(): BlankOutcome {
        return emitReady(
            kind = BlankKind.TIME_MISSING,
            reasonKey = "blank.time-missing",
            suggestion = "等待系统时刻回填，顶栏时钟先留空",
        )
    }

    /** 电量未知空态。 */
    fun battUnknown(): BlankOutcome {
        return emitReady(
            kind = BlankKind.BATT_UNKNOWN,
            reasonKey = "blank.batt-unknown",
            suggestion = "等待电量广播回填，电量图标先留空",
        )
    }

    /** 时长非法空态。 */
    fun durationIllegal(): BlankOutcome {
        return emitReady(
            kind = BlankKind.DURATION_ILLEGAL,
            reasonKey = "blank.duration-illegal",
            suggestion = "阅读时长读数非法，休息提示先留空",
        )
    }

    /** 按类型码收口空态描述；未登记码兜底 Degraded，哨兵分别落 Empty / Failed。 */
    fun resolve(code: Int): BlankOutcome {
        return when (code) {
            BlankConst.CODE_TIME -> emitReady(
                kind = BlankKind.TIME_MISSING,
                reasonKey = "blank.time-missing",
                suggestion = "等待系统时刻回填，顶栏时钟先留空",
            )
            BlankConst.CODE_BATT -> emitReady(
                kind = BlankKind.BATT_UNKNOWN,
                reasonKey = "blank.batt-unknown",
                suggestion = "等待电量广播回填，电量图标先留空",
            )
            BlankConst.CODE_DURATION -> emitReady(
                kind = BlankKind.DURATION_ILLEGAL,
                reasonKey = "blank.duration-illegal",
                suggestion = "阅读时长读数非法，休息提示先留空",
            )
            BlankConst.CODE_MISSING -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                stats = stats.copy(emptyCount = stats.emptyCount + 1)
                outcome = BlankOutcome.Empty(
                    reasonKey = "blank.descriptor-missing",
                    suggestion = "空态描述符缺失，使用兜底留白建议",
                )
                outcome
            }
            BlankConst.CODE_CORRUPT -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                stats = stats.copy(failedCount = stats.failedCount + 1)
                outcome = BlankOutcome.Failed(
                    errorKey = "blank.code-corrupt",
                    suggestion = "空态类型码损坏，丢弃本次空态请求",
                )
                outcome
            }
            else -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                outcome = BlankOutcome.Degraded(
                    reasonKey = "blank.unknown-kind",
                    suggestion = "未登记的空态类型，按通用留白处理",
                    note = "kind-code-unrecognized",
                )
                outcome
            }
        }
    }

    /** 登记种类的常规收口：累计 ready 计数并落结果。 */
    private fun emitReady(kind: BlankKind, reasonKey: String, suggestion: String): BlankOutcome {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        stats = stats.copy(readyCount = stats.readyCount + 1)
        outcome = BlankOutcome.Ready(kind = kind, reasonKey = reasonKey, suggestion = suggestion)
        return outcome
    }
}
