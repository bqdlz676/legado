package io.legado.app.core.data.health.wire

/**
 * 体检报告 → 可执行建议：按件分级翻成修复动作，每条附一句依据。
 *
 * 为什么独立件：建议口径（哪类问题走哪条修复链）要在手动重检、后台体检、卡片提示之间
 * 复用，收口一处；探针与汇总不直接产出动作，避免策略改了文案漏改。本件不触发下载 /
 * 解包，只出结构化建议，执行归接线层与 pack 链。
 */

/** 修复动作密封分型；新增动作必须同步补映射口径与单测。 */
sealed interface HealthAction {

    /** 缺件：重新下载所属包；[packId] 在本层留 null，由接线层回源 PackStore 定位所属包后回填。 */
    data class Redownload(
        val packId: String?,
        val path: String,
        val reason: String,
    ) : HealthAction

    /** 字节漂移：在场可读但口径不符，从已装包内重新抽取该件对齐清单。 */
    data class Reextract(val path: String, val reason: String) : HealthAction

    /** 清单未登记：在场可读，不自动动作，只留痕观察，避免误删用户侧带入文件。 */
    data class Ignore(val path: String, val reason: String) : HealthAction

    /** 探针自身异常：尚未定性降级档，只上报留痕，不自动修复，待下一轮体检复核。 */
    data class ReportOnly(val path: String, val reason: String) : HealthAction

    companion object {
        /**
         * 报告翻建议内核（纯函数，不改入参）。
         */

        /**
         * 按逐件结果出动作清单；全部健康时返空表。条目顺序与探针结果序一致，两轮一致。
         *
         * 映射口径：Missing → [HealthAction.Redownload]；Drifted → [HealthAction.Reextract]；
         * Unlisted → [HealthAction.Ignore]；探针 Error → [HealthAction.ReportOnly]；
         * Healthy 不产生建议。
         */
        fun plan(report: HealthReport): List<HealthAction> {
            val actions = mutableListOf<HealthAction>()
            for (result in report.results) {
                val action = when (result.status) {
                    ProbeStatus.Missing -> HealthAction.Redownload(
                        packId = null,
                        path = result.path,
                        reason = "清单登记但文件不在场，无读取句柄；回源包库定位所属包后重新下载",
                    )
                    ProbeStatus.Drifted -> HealthAction.Reextract(
                        path = result.path,
                        reason = "清单在登但字节数不符（清单 ${result.expectedBytes} 字节，实测 ${result.actualBytes} 字节）；从已装包内重新抽取对齐清单",
                    )
                    ProbeStatus.Unlisted -> HealthAction.Ignore(
                        path = result.path,
                        reason = "文件在场但清单未登记；降级可读，不自动动作，留痕观察",
                    )
                    is ProbeStatus.Error -> HealthAction.ReportOnly(
                        path = result.path,
                        reason = result.detail ?: "探针执行异常，尚未定性；待下一轮体检复核",
                    )
                    ProbeStatus.Healthy -> null
                }
                if (action != null) actions += action
            }
            return actions
        }
    }
}

