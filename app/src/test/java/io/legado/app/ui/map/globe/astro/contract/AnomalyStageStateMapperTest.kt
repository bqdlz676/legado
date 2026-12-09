package io.legado.app.ui.map.globe.astro.contract

import io.legado.app.core.anomaly.AnomalyDirector
import io.legado.app.core.anomaly.AnomalyLexiconContract.SourceAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编排产物 → 宿主五槽状态映射件 [AnomalyStageStateMapper] 单测（纯 JVM；内存时间轴夹具）。
 *
 * 覆盖：关键帧 / 时间轴 / 锚点字段逐字段折叠、有源锚点四字段回写、无锚点与空白字段落 null、
 * 裁层键名透传、段键归一、复位基线六字段搬运、空态快照口径。不触渲染 / 平台栈。
 */
class AnomalyStageStateMapperTest {

    private val reset = AnomalyDirector.AnomalyResetSnapshot(
        selectedId = "star:1",
        centerRaDeg = 120.0,
        centerDecDeg = 30.0,
        fovDeg = 60.0,
        skyBlend = 0.4f,
        magLimit = 6.5f,
    )

    private val timeline = AnomalyDirector.AnomalyTimeline(
        keyframes = emptyList(),
        openingMs = 1000,
        climaxMs = 2000,
        closingMs = 1000,
        totalDurationMs = 4000,
        fastForwardRate = 1.0,
        reset = reset,
        trimmed = listOf(
            AnomalyDirector.TrimmedEffect(AnomalyDirector.CutLayer.METEOR, 1, "远距 LOD0 降档"),
        ),
        tier = AnomalyDirector.PerformanceTier.HEAVY,
    )

    private val keyframe = AnomalyDirector.AnomalyKeyframe(
        offsetMs = 500L,
        segment = AnomalyDirector.Segment.CLIMAX,
        skyBlend = 0.6f,
        magLimit = 7.0f,
        centerRaDeg = 120.0,
        centerDecDeg = 30.0,
        fovDeg = 50.0,
        highlightIds = setOf("body:mars"),
        pulseIds = setOf("body:mars"),
        textKey = "anomaly.yinghuo_shouxin.climax",
        galaxyOn = true,
        dustOn = true,
        meteorOn = false,
    )

    private val anchor = SourceAnchor(
        bookName = "春秋左传",
        sectionName = "春秋传（昭公十七年）",
        lineNo = 3194,
        quote = "有星孛于大辰",
        sourceResolved = true,
        fallbackReason = "",
    )

    @Test
    fun `关键帧时间轴锚点逐字段折叠进五槽快照`() {
        val state = AnomalyStageStateMapper.fromKeyframe(
            anomalyId = "MARS_RETROGRADE_COR",
            timeline = timeline,
            keyframe = keyframe,
            anchor = anchor,
            progressMs = 500L,
            pulseStartMs = 100L,
        )
        assertEquals("MARS_RETROGRADE_COR", state.anomalyId)
        assertEquals(setOf("body:mars"), state.highlightIds)
        assertEquals(setOf("body:mars"), state.pulseIds)
        assertEquals(100L, state.pulseStartMs)
        assertTrue(state.galaxyOn)
        assertTrue(state.dustOn)
        assertFalse(state.meteorOn)
        assertEquals(listOf("METEOR"), state.trimmedLayers)
        assertEquals("anomaly.yinghuo_shouxin.climax", state.textKey)
        assertEquals("春秋左传", state.sourceBook)
        assertEquals("春秋传（昭公十七年）", state.sourceSection)
        assertEquals(3194, state.sourceLineNo)
        assertEquals("有星孛于大辰", state.sourceQuote)
        assertTrue(state.sourceResolved)
        assertEquals(AnomalyStageState.SEGMENT_CLIMAX, state.segment)
        assertEquals(500L, state.progressMs)
        assertEquals(4000L, state.totalDurationMs)
        assertTrue(state.alreadyPlaying)
        assertEquals("star:1", state.resetSelectedId)
        assertEquals(120.0, state.resetCenterRaDeg, 0.0)
        assertEquals(30.0, state.resetCenterDecDeg, 0.0)
        assertEquals(60.0, state.resetFovDeg, 0.0)
        assertEquals(0.4f, state.resetSkyBlend, 0.0f)
        assertEquals(6.5f, state.resetMagLimit, 0.0f)
        assertTrue(state.isActive)
    }

    @Test
    fun `无锚点时史源字段落 null 且不标记有源`() {
        val state = AnomalyStageStateMapper.fromKeyframe(
            anomalyId = "SOLAR_ECLIPSE",
            timeline = timeline,
            keyframe = keyframe,
            anchor = null,
            progressMs = 0L,
            pulseStartMs = 0L,
        )
        assertNull(state.sourceBook)
        assertNull(state.sourceSection)
        assertNull(state.sourceLineNo)
        assertNull(state.sourceQuote)
        assertFalse(state.sourceResolved)
    }

    @Test
    fun `锚点空白字段落 null 不补占位串`() {
        val blankAnchor = SourceAnchor("", "", null, "", false, "内置兜底占位")
        val state = AnomalyStageStateMapper.fromKeyframe(
            anomalyId = "SKY_DOG",
            timeline = timeline,
            keyframe = keyframe,
            anchor = blankAnchor,
            progressMs = 0L,
            pulseStartMs = 0L,
        )
        assertNull(state.sourceBook)
        assertNull(state.sourceSection)
        assertNull(state.sourceLineNo)
        assertNull(state.sourceQuote)
        assertFalse(state.sourceResolved)
    }

    @Test
    fun `空态快照段键 IDLE 且不活跃`() {
        assertFalse(AnomalyStageState.IDLE.isActive)
        assertEquals(AnomalyStageState.SEGMENT_IDLE, AnomalyStageState.IDLE.segment)
        assertTrue(AnomalyStageState.IDLE.highlightIds.isEmpty())
    }
}
