package io.legado.app.core.a2.export2

/**
 * 导出画像只读快照：导出次数、各格式次数与四类异常计数。
 *
 * 为什么用不可变快照：计数在导出链路里持续累加，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，各项指标基于同一帧数字对账。
 *
 * @param exportCount 导出上报总次数
 * @param txtCount TXT 导出次数
 * @param epubCount EPUB 导出次数
 * @param mdCount MD 导出次数
 * @param metaMissingCount EPUB 缺元数据补默认的次数
 * @param truncatedCount 文件名超长被截断的次数
 * @param renamedCount 文件名重名追加序号的次数
 * @param invalidCount 未知格式回落 TXT 的次数
 */
data class ExportStats(
    val exportCount: Long,
    val txtCount: Long,
    val epubCount: Long,
    val mdCount: Long,
    val metaMissingCount: Long,
    val truncatedCount: Long,
    val renamedCount: Long,
    val invalidCount: Long,
) {
    companion object {
        /** 空基线：八项归零，避免下游对 null 快照拆字段。 */
        val Empty: ExportStats = ExportStats(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 导出统计累加器：格式支路、元数据支路、文件名支路就地递增，取 [snapshot] 冻结一帧。
 *
 * 为什么分三个 record 入口：格式裁决、元数据兜底、文件名修整在导出流程的不同节点
 * 到达；合在一个入口会强迫上层先凑齐三项再上报，中间状态无法入账。
 */
class ExportStatsRecorder {

    private var exportCount = 0L
    private var txtCount = 0L
    private var epubCount = 0L
    private var mdCount = 0L
    private var metaMissingCount = 0L
    private var truncatedCount = 0L
    private var renamedCount = 0L
    private var invalidCount = 0L

    /** 上报一次格式解析：计导出次数、格式分布与 invalid 回落次数。 */
    fun recordFormat(resolved: ResolvedFormat) {
        exportCount++
        if (!resolved.invalid) {
            when (resolved.format) {
                ExportFormat.TXT -> txtCount++
                ExportFormat.EPUB -> epubCount++
                ExportFormat.MD -> mdCount++
            }
        }
        if (resolved.invalid) invalidCount++
    }

    /** 上报一次元数据填充：仅 EPUB 缺元数据计入 metaMissing。 */
    fun recordMeta(resolution: MetaResolution) {
        if (resolution.metaMissing) metaMissingCount++
    }

    /** 上报一次文件名生成：截断与重名避让分别计数。 */
    fun recordName(result: FileNameResult) {
        if (result.truncated) truncatedCount++
        if (result.renamed) renamedCount++
    }

    /** 取当前计数只读快照；各格式次数之和应等于导出总次数。 */
    fun snapshot(): ExportStats {
        return ExportStats(
            exportCount = exportCount,
            txtCount = txtCount,
            epubCount = epubCount,
            mdCount = mdCount,
            metaMissingCount = metaMissingCount,
            truncatedCount = truncatedCount,
            renamedCount = renamedCount,
            invalidCount = invalidCount,
        )
    }
}
