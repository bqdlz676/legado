package io.legado.app.ui.map.globe.astro.contract

import io.legado.app.core.anomaly.AnomalyDirector
import io.legado.app.core.anomaly.AnomalyLexiconContract

/**
 * 编排产物 → 宿主五槽状态 DTO 映射件（纯 JVM；只搬运字段，不重排关键帧、不做判定）。
 *
 * 〔分工〕W253 [AnomalyDirector] 出时间轴 / 关键帧 / 复位基线；本件把当前关键帧与
 * 三段时长、降档留痕、史源锚点快照折叠成 [AnomalyStageState] 不可变快照，供渲染层
 * 五槽直读。段键 / 裁层键按字符串透传，不复制内核枚举（W22：同义实现禁静默并存）。
 *
 * 〔边界〕锚点四字段缺项落 null / 空表，不补占位串；复位基线六字段逐字段取自编排复位
 * 快照，演出结束一字不差复原。未在播状态直接取 [AnomalyStageState.IDLE]，不经本件。
 */
object AnomalyStageStateMapper {

    /**
     * 由当前关键帧 + 时间轴折叠五槽快照。
     *
     * @param anomalyId 异象稳定标识（词表类型 wire 名）。
     * @param timeline 编排成功产物（三段时长 / 复位基线 / 降档留痕）。
     * @param keyframe 当前帧对应关键帧（高亮 / 脉冲 / 特效迹 / 文案键 / 段）。
     * @param anchor 史源锚点快照；null = 无有源出处，注记只出文案行。
     * @param progressMs 当前演出进度（毫秒，入参）。
     * @param pulseStartMs 呼吸环起算时刻（毫秒）；帧时钟基准对齐渲染入口 nowMs。
     */
    fun fromKeyframe(
        anomalyId: String,
        timeline: AnomalyDirector.AnomalyTimeline,
        keyframe: AnomalyDirector.AnomalyKeyframe,
        anchor: AnomalyLexiconContract.SourceAnchor?,
        progressMs: Long,
        pulseStartMs: Long,
    ): AnomalyStageState = AnomalyStageState(
        anomalyId = anomalyId,
        highlightIds = keyframe.highlightIds,
        pulseIds = keyframe.pulseIds,
        pulseStartMs = pulseStartMs,
        galaxyOn = keyframe.galaxyOn,
        dustOn = keyframe.dustOn,
        meteorOn = keyframe.meteorOn,
        trimmedLayers = timeline.trimmed.map { it.layer.name },
        textKey = keyframe.textKey,
        sourceBook = anchor?.bookName?.ifBlank { null },
        sourceSection = anchor?.sectionName?.ifBlank { null },
        sourceLineNo = anchor?.lineNo,
        sourceQuote = anchor?.quote?.ifBlank { null },
        sourceResolved = anchor?.sourceResolved == true,
        segment = AnomalyStageState.segmentOf(keyframe.segment.name),
        progressMs = progressMs,
        totalDurationMs = timeline.totalDurationMs,
        alreadyPlaying = true,
        resetSelectedId = timeline.reset.selectedId,
        resetCenterRaDeg = timeline.reset.centerRaDeg,
        resetCenterDecDeg = timeline.reset.centerDecDeg,
        resetFovDeg = timeline.reset.fovDeg,
        resetSkyBlend = timeline.reset.skyBlend,
        resetMagLimit = timeline.reset.magLimit,
    )
}
