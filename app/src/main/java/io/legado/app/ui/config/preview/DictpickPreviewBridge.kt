package io.legado.app.ui.config.preview

import io.legado.app.core.host.dictpick.DictpickHost
import io.legado.app.core.host.dictpick.DictpickStats
import io.legado.app.core.host.dictpick.PickCandidate
import io.legado.app.core.host.dictpick.PickEvent
import io.legado.app.core.host.dictpick.PickMark
import io.legado.app.core.host.dictpick.PickStage

/**
 * 取词清洗预览桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把选区文本 / 候选列表翻译成 core `dictpick` 事件；剥标点、异体归并、最长候选挑选
 *    等收口规则全部留在 [DictpickHost]，本桥不复制规则、不就地改成品词。
 *  - 对照侧 [DictpickPreviewView.passthrough] 留存 app 既有链路的原始透传片段：
 *    既有查词弹窗（DictDialog）直接拿选区原文检索，不剥首尾标点、不做异体归并、不挑最长候选；
 *    本预览面板只并排展示两套口径，不改既有查词链路。
 */
class DictpickPreviewBridge(
    private val host: DictpickHost = DictpickHost(),
) {

    /** 最近一帧对照视图；初始为 core 空载 Empty 态。 */
    private var view: DictpickPreviewView = emptyView()

    /** 从源文本 [raw] 的 [start, end) 区间取词并清洗；区间非法 / 清洗后为空由 core 落态并给 reason。 */
    fun parse(raw: String, start: Int, end: Int): DictpickPreviewView {
        val passthrough = if (start in 0..end && end <= raw.length) raw.substring(start, end) else ""
        val result = host.accept(PickEvent.Parse(raw, start, end))
        view = DictpickPreviewView(
            passthrough = passthrough,
            word = result.word,
            normalized = result.normalized,
            mark = result.mark,
            stage = host.stage(),
            reason = reasonOf(result.mark),
            stats = host.stats(),
        )
        return view
    }

    /** 在候选列表中保留最长有效词；对照侧留存各候选原始词面（app 透传口径不做挑选）。 */
    fun pickLongest(candidates: List<PickCandidate>): DictpickPreviewView {
        val result = host.accept(PickEvent.Candidates(candidates))
        view = DictpickPreviewView(
            passthrough = candidates.joinToString("、") { it.raw },
            word = result.word,
            normalized = result.normalized,
            mark = result.mark,
            stage = host.stage(),
            reason = reasonOf(result.mark),
            stats = host.stats(),
        )
        return view
    }

    /** 复位到初始空载；累计统计不清零（core 口径）。 */
    fun reset(): DictpickPreviewView {
        host.accept(PickEvent.Reset)
        view = emptyView()
        return view
    }

    /** 当前对照视图只读快照。 */
    fun snapshot(): DictpickPreviewView = view

    private fun emptyView(): DictpickPreviewView = DictpickPreviewView(
        passthrough = "",
        word = "",
        normalized = "",
        mark = PickMark.OK,
        stage = PickStage.Empty,
        reason = null,
        stats = DictpickStats.Empty,
    )

    private fun reasonOf(mark: PickMark): String? = when (mark) {
        PickMark.INVALID -> "区间非法：负下标、起讫颠倒或越界，结果词置空"
        PickMark.EMPTY -> "剥除首尾标点与空白后无有效词"
        PickMark.OK, PickMark.STRIPPED, PickMark.VARIANT -> null
    }
}

/**
 * 一帧取词清洗对照视图（app 上屏模型，纯数据）。
 *
 * @property passthrough app 既有链路原始透传片段（未加工）。
 * @property word core 清洗后上屏词面。
 * @property normalized 异体字归并后的标准形态。
 * @property mark core 清洗判定标记。
 * @property stage core 显式四态。
 * @property reason 空态 / 非法态的人读原因；常规态为 null。
 * @property stats core 累计统计只读快照。
 */
data class DictpickPreviewView(
    val passthrough: String,
    val word: String,
    val normalized: String,
    val mark: PickMark,
    val stage: PickStage,
    val reason: String?,
    val stats: DictpickStats,
)
