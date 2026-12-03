package io.legado.app.core.annotate

import io.legado.app.core.annotate.ExportVolumeState.ExportVolume
import io.legado.app.core.annotate.ExportVolumeState.VolumeConfig
import io.legado.app.core.annotate.ExportVolumeState.VolumeEntry
import io.legado.app.core.annotate.ExportVolumeState.VolumeSplitState
import io.legado.app.core.annotate.ExportVolumeState.VOLUME_NAME_ORDINAL_WIDTH

/**
 * 导出分卷切分器：给定条目清单与卷容量配置，按条数 / 字符量双阈值贪心装卷的纯函数内核。
 *
 * 纯函数：不读时钟、不联网、不写文件系统、不就地改动入参列表；状态模型与阈值常量见
 * [ExportVolumeState]。本件只做批次级分卷，条目分组排序归 [AnnotationListGrouper] 一侧，
 * 字段裁剪归 [ExportTemplateState] 一侧，条目去重与文本渲染归 [AnnotationExport]，交互回显归接线层。
 *
 * 〔装卷口径〕
 * - 贪心：当前卷已装条目时，下一条目装入后若条数超 [VolumeConfig.entriesPerVolume] 或
 *   字符合计超 [VolumeConfig.charsPerVolume]，先闭当前卷再开新卷；两条阈值谁先到谁触发闭卷。
 * - 单条字符超字符上限：整单拒绝（[VolumeSplitState.Rejected.EntryOverCharLimit]），不拆条、不静默丢弃。
 * - 末卷原样保留：条目与字符量不足一卷也不回填、不与他卷合并。
 * - 总卷数：贪心实算卷数超过 [VolumeConfig.maxVolumes] 即整单拒绝，拒绝分支携带需卷数。
 * - 定序与幂等：卷内条目次序与输入列表一致；同一输入两次调用状态、卷清单、卷名与下标区间完全一致，
 *   不依赖输入原序之外的 hash 序；入参列表只读不改。
 */
object ExportVolumeSplitter {

    /**
     * 切分入口：空条目闸 → 条数上限闸 → 字符上限闸 → 前缀闸 → 单条超限闸 → 贪心装卷 → 总卷数闸。
     *
     * @param entries 待导出条目清单；次序即卷内次序，不重排
     * @param config 卷容量配置；缺省取 [VolumeConfig.default()]，默认阈值见 [ExportVolumeState] 常量区
     */
    fun split(
        entries: List<VolumeEntry>,
        config: VolumeConfig = VolumeConfig.default(),
    ): VolumeSplitState {
        if (entries.isEmpty()) {
            return VolumeSplitState.EmptyEntries("条目数为 0，无内容可切分")
        }
        if (config.entriesPerVolume <= 0) {
            return VolumeSplitState.NonPositiveEntryLimit(
                declaredLimit = config.entriesPerVolume,
                reason = "每卷条数上限非正（${config.entriesPerVolume}），装卷口径非法",
            )
        }
        if (config.charsPerVolume <= 0) {
            return VolumeSplitState.NonPositiveCharLimit(
                declaredLimit = config.charsPerVolume,
                reason = "每卷字符上限非正（${config.charsPerVolume}），装卷口径非法",
            )
        }
        if (config.namePrefix.isBlank()) {
            return VolumeSplitState.BlankPrefix("卷名前缀为空白，卷名无法构成；未猜默认前缀")
        }
        entries.firstOrNull { it.charCount > config.charsPerVolume }?.let { over ->
            return VolumeSplitState.EntryOverCharLimit(
                entryOrdinal = over.ordinal,
                charCount = over.charCount,
                limit = config.charsPerVolume,
                reason = "条目 ${over.ordinal} 共 ${over.charCount} 字，超单卷字符上限 " +
                    "${config.charsPerVolume}，单条无法成卷，整单拒绝（未静默丢弃）",
            )
        }

        val volumes = mutableListOf<ExportVolume>()
        var startIndex = 0
        var entryCount = 0
        var charTotal = 0

        for (index in entries.indices) {
            val entry = entries[index]
            val wouldCount = entryCount + 1
            val wouldChars = charTotal + entry.charCount
            if (entryCount > 0 &&
                (wouldCount > config.entriesPerVolume || wouldChars > config.charsPerVolume)
            ) {
                volumes += buildVolume(
                    ordinal = volumes.size + 1,
                    startIndex = startIndex,
                    endIndexExclusive = index,
                    entryCount = entryCount,
                    charTotal = charTotal,
                    prefix = config.namePrefix,
                )
                startIndex = index
                entryCount = 0
                charTotal = 0
            }
            entryCount += 1
            charTotal += entry.charCount
        }
        if (entryCount > 0) {
            volumes += buildVolume(
                ordinal = volumes.size + 1,
                startIndex = startIndex,
                endIndexExclusive = entries.size,
                entryCount = entryCount,
                charTotal = charTotal,
                prefix = config.namePrefix,
            )
        }

        if (volumes.size > config.maxVolumes) {
            return VolumeSplitState.MaxVolumesExceeded(
                maxVolumes = config.maxVolumes,
                neededVolumes = volumes.size,
                reason = "按阈值实算需 ${volumes.size} 卷，超总卷数上限 ${config.maxVolumes}；" +
                    "整批拒绝，未静默裁尾条目",
            )
        }

        return VolumeSplitState.Split(volumes = volumes, totalEntryCount = entries.size)
    }

    /**
     * 组装一卷：序号 1 起始，卷名 = 前缀 + 三位补零序号；序号超三位按原值展开，不截断高位。
     */
    private fun buildVolume(
        ordinal: Int,
        startIndex: Int,
        endIndexExclusive: Int,
        entryCount: Int,
        charTotal: Int,
        prefix: String,
    ): ExportVolume = ExportVolume(
        ordinal = ordinal,
        startIndex = startIndex,
        endIndexExclusive = endIndexExclusive,
        entryCount = entryCount,
        charTotal = charTotal,
        name = prefix + ordinal.toString().padStart(VOLUME_NAME_ORDINAL_WIDTH, '0'),
    )
}
