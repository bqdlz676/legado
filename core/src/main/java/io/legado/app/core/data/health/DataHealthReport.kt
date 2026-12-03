package io.legado.app.core.data.health

import io.legado.app.core.data.DataDomain

/**
 * 数据体检报告模型：一轮探测全库资产健康度的封闭结论（纯 JVM、零平台依赖、不可变快照）。
 *
 * 为什么独立成模型件：报告要被状态栏 / 日志 / 卡片多层消费，模型与探测动作分开，
 * 消费方只读快照不改探测件；分级口径对齐 source 层四级降级（Healthy / Unlisted /
 * Drifted / Missing），新增展示字段不动探针逻辑。
 */

/**
 * 单条问题：归属路径 + 分级 + 人话原因。
 *
 * @param path 代表性路径（同因合并组的首条明细）；timeout 级落域名 wire 文案。
 * @param level 问题分级，取值见 [Issue.LEVEL_*]。
 * @param reason 降级 / 异常原因文案，回源 resolver 的 degradeReason。
 * @param count 同因合并后的条目总数；超过 [DataHealthProbe.MAX_SAMPLES_PER_ISSUE] 时与 samples 长度不一致。
 * @param samples 保留的明细路径（最多 20 条，升序去重）；超出部分回源由接线层再拉全量。
 */
data class Issue(
    val path: String,
    val level: String,
    val reason: String,
    val count: Int = 1,
    val samples: List<String> = emptyList(),
) {

    companion object {
        /** 文件缺失：契约 / 清单登记但不在场，无可读句柄。 */
        const val LEVEL_MISSING: String = "missing"

        /** 字节漂移：清单在登但实测字节数与清单不符，降级可读。 */
        const val LEVEL_DRIFTED: String = "drifted"

        /** 清单未登记：文件在场但清单 / 契约均无登记，降级可读。 */
        const val LEVEL_UNLISTED: String = "unlisted"

        /** 域探测超时：单域超出时间预算，剩余条目未核对，不中断整轮。 */
        const val LEVEL_TIMEOUT: String = "timeout"
    }
}

/**
 * 单域体检结论。
 *
 * @param files 本域实际核对过的件数；超时收口时不含未核条目。
 * @param healthy 清单登记且字节相符。
 * @param unlisted 在场但清单未登记。
 * @param drifted 清单在登但字节数不符。
 * @param missing 文件不在场。
 * @param rows 回源清单登记行数合计；不取业务表实测行数（大表不进内存）。
 */
data class DomainHealth(
    val domain: DataDomain,
    val files: Int,
    val healthy: Int,
    val unlisted: Int,
    val drifted: Int,
    val missing: Int,
    val rows: Long,
)

/**
 * 全库汇总：三类非健康件与总数对账。
 * [balanced] 守住一致性硬线：正常 + 降级 + 缺失必须等于总件数，单测据此断言。
 */
data class Summary(
    val totalFiles: Int,
    val healthyFiles: Int,
    val degradedFiles: Int,
    val missingFiles: Int,
) {
    /** 一致性硬线判定：三类合计与总数不符即破线，消费方不得采信本汇总。 */
    val balanced: Boolean
        get() = healthyFiles + degradedFiles + missingFiles == totalFiles
}

/**
 * 一轮体检的封闭报告。
 *
 * @param generatedAtUtc 生成时刻（UTC 文案）；幂等比对时唯一允许不同的字段。
 * @param domains 逐域结论，顺序与入参域表一致。
 * @param issues 归并后的问题清单；同因合并计数，明细截断到上限。
 * @param summary 全库三类计数与总数对账。
 */
data class DataHealthReport(
    val generatedAtUtc: String,
    val domains: List<DomainHealth>,
    val issues: List<Issue>,
    val summary: Summary,
)
