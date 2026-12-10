package io.legado.app.ui.map.chronicle

import io.legado.app.core.host.chronoscan.ScanEvent
import io.legado.app.core.host.chronoscan.ScanStage
import io.legado.app.core.host.omenread.ReadStage
import io.legado.app.help.SystemClockPort

/** 面板输入的一条编年事件（文案态；年份文案尚未归一）。 */
data class ChronicleEventInput(
    val id: String,
    val label: String,
    val yearText: String,
)

/** 编年时间轴一行展示态。 */
data class ChronicleRow(
    val yearLabel: String,
    val label: String,
    val unknown: Boolean,
)

/** 编年查阅面板视图态（不可变，外部只读）。 */
data class ChronicleView(
    /** 宿主收口态；模型尚未发起任何排布时为 null。 */
    val stage: ScanStage?,
    /** Empty / Failed / Degraded 携带的可读原因；常规态为 null。 */
    val reason: String?,
    /** 已排布条目行（被 core 拒收者不在其内）。 */
    val rows: List<ChronicleRow>,
    val known: Int,
    val unknown: Int,
    val rejected: Int,
    val deduped: Int,
)

/** 异象命中一行展示态。 */
data class OmenRow(
    val lemma: String,
    val category: String,
    val confidence: Int,
    val start: Int,
    val end: Int,
)

/** 谶兆查阅面板视图态（不可变，外部只读）。 */
data class OmenView(
    val stage: ReadStage?,
    val reason: String?,
    val rows: List<OmenRow>,
    val hitCount: Int,
    val scoredCount: Int,
)

/**
 * 天象 / 谶兆编年查阅面板 · 纯 JVM 视图模型。
 *
 * 职责边界：文案归一（年份文案 → 可空整数）在模型层；排布 / 拒收 / 去重 / 命中消解规则
 * 单一源在 core Host，本类不复制第二份。非法 / 缺源输入经 core Failed 收口，reason 原样上屏。
 */
class ChronicleModel(
    private val bridge: ChronicleBridge = ChronicleBridge(SystemClockPort),
) {

    /** 提交一批编年事件做排布；空 id / 空标签 / 重复 id 由 core 拒收与去重计数。 */
    fun submitChronicle(items: List<ChronicleEventInput>): ChronicleView {
        val events = items.map { input ->
            ScanEvent(
                id = input.id.trim(),
                label = input.label.trim(),
                year = input.yearText.trim().toIntOrNull(),
            )
        }
        bridge.chronicleDataReady(events)
        return chronicleSnapshot()
    }

    /** 编年事件源缺失：落 core Failed，reason 上屏。 */
    fun chronicleMissing(reason: String): ChronicleView {
        bridge.chronicleMissing(reason)
        return chronicleSnapshot()
    }

    private fun chronicleSnapshot(): ChronicleView {
        val state = bridge.chronicleState()
        return ChronicleView(
            stage = bridge.chronicleStage(),
            reason = bridge.chronicleReason(),
            rows = state.entries.map {
                ChronicleRow(yearLabel = it.yearLabel, label = it.event.label, unknown = it.unknown)
            },
            known = state.knownCount,
            unknown = state.unknownCount,
            rejected = bridge.chronicleStats().rejectedCount,
            deduped = bridge.chronicleStats().dedupedCount,
        )
    }

    /** 识别一段异象段落；空段落 / 零命中由 core 落 Empty，词表缺失落 Failed。 */
    fun analyzeOmen(text: String): OmenView {
        bridge.analyze(text)
        return omenSnapshot()
    }

    /** 征兆词表缺失：落 core Failed，reason 上屏。 */
    fun omenMissing(reason: String): OmenView {
        bridge.omenMissing(reason)
        return omenSnapshot()
    }

    private fun omenSnapshot(): OmenView {
        val state = bridge.omenState()
        return OmenView(
            stage = bridge.omenStage(),
            reason = bridge.omenReason().ifEmpty { null },
            rows = state.hits.map {
                OmenRow(
                    lemma = it.lemma,
                    category = it.category,
                    confidence = it.confidence,
                    start = it.startOffset,
                    end = it.endOffset,
                )
            },
            hitCount = state.hitCount,
            scoredCount = state.scoredCount,
        )
    }

    companion object {
        /** 面板首屏示例编年事件（仅展示用种子；规则口径仍以 core 为准）。 */
        fun sampleChronicle(): List<ChronicleEventInput> = listOf(
            ChronicleEventInput("e1", "武王克商", "-1046"),
            ChronicleEventInput("e2", "平王东迁", "-770"),
            ChronicleEventInput("e3", "践土之盟", "-632"),
        )

        /** 面板首屏示例异象段落（仅展示用种子；规则口径仍以 core 为准）。 */
        fun sampleOmenText(): String = "彗星见于东方，星孛长丈余"
    }
}
