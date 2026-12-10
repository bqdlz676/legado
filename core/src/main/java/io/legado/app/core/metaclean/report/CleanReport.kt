package io.legado.app.core.metaclean.report

import io.legado.app.core.metaclean.dedupe.MetaConflict

/**
 * 一轮清洗的汇总结果。
 * cleaned: 规整字段数；merged: 合并掉的重复字段数；conflicts: 待人工确认的冲突；skipped: 跳过数；
 * builtAtMs: 报告构建时刻（由调用方以系统时钟取后传入，本类不读时钟）。
 */
data class CleanReport(
    val cleaned: Int,
    val merged: Int,
    val conflicts: List<MetaConflict>,
    val skipped: Int,
    val builtAtMs: Long
)
