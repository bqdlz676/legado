package io.legado.app.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字幕多语言轨状态机单测（纯 JVM，只用 org.junit，不引 Android / androidx / 播放器类型）。
 *
 * 覆盖口径：选主轨、选副轨、仅主轨态、副轨同语种拒绝、同轨兼主副拒绝、轨 id 重复拒绝、语种代码空拒绝、
 * 轨数为 0 拒绝、轨数超上限拒绝、语种代码归一（zh-CN 与 ZH_cn）、切换副轨回报上一副轨、同输入幂等、
 * 单轨、三轨切换、大样本抽样、确定序；另补语种超长、主 / 副轨找不到、空白轨 id、清除副轨、拒绝保留前快照、
 * 听障标记登记、reduce 事件归并、归一空值边界。断言全部针对真实裁决结果。
 */
class SubtitleTrackSelectorTest {

    private val selector = SubtitleTrackSelector

    private fun track(id: String, lang: String, hearingImpaired: Boolean = false) =
        SubtitleTrack(id = id, languageCode = lang, hearingImpaired = hearingImpaired)

    private fun roster(vararg tracks: SubtitleTrack): List<SubtitleTrack> = tracks.toList()

    private fun selected(state: SubtitleTrackState) = state as SubtitleTrackState.Selected

    private fun primaryOnly(state: SubtitleTrackState) = state as SubtitleTrackState.PrimaryOnly

    private fun rejected(state: SubtitleTrackState) = state as SubtitleTrackState.Rejected

    @Test
    fun `selectPrimary_onlyPrimaryState`() {
        val state = selector.select(
            roster(track("zh", "zh-CN"), track("en", "en-US")),
            primaryId = "zh",
        )
        val only = primaryOnly(state)
        assertEquals("zh", only.primary.id)
        assertFalse(only.primary.hearingImpaired)
    }

    @Test
    fun `selectPrimaryAndSecondary_selectedState`() {
        val state = selector.select(
            roster(track("zh", "zh-CN"), track("en", "en-US")),
            primaryId = "zh",
            secondaryId = "en",
        )
        val selected = selected(state)
        assertEquals("zh", selected.primary.id)
        assertEquals("en", selected.secondary.id)
    }

    @Test
    fun `primaryOnlyState_hasNoSecondary`() {
        val state = selector.select(
            roster(track("zh", "zh-CN")),
            primaryId = "zh",
        )
        val only = primaryOnly(state)
        assertEquals("zh", only.primary.id)
    }

    @Test
    fun `secondarySameLanguage_rejected`() {
        val state = selector.select(
            roster(track("zh1", "zh-CN"), track("zh2", "ZH_cn")),
            primaryId = "zh1",
            secondaryId = "zh2",
        )
        val reason = rejected(state).reason
        assertTrue(reason is TrackRejectReason.SecondarySameLanguage)
        val same = reason as TrackRejectReason.SecondarySameLanguage
        assertEquals("zh-cn", same.primaryLang)
        assertEquals("zh-cn", same.secondaryLang)
    }

    @Test
    fun `sameTrackAsPrimaryAndSecondary_rejected`() {
        val state = selector.select(
            roster(track("zh", "zh-CN"), track("en", "en-US")),
            primaryId = "zh",
            secondaryId = "zh",
        )
        val reason = rejected(state).reason
        assertTrue(reason is TrackRejectReason.SameTrackAsPrimaryAndSecondary)
        assertEquals("zh", (reason as TrackRejectReason.SameTrackAsPrimaryAndSecondary).sharedId)
    }

    @Test
    fun `duplicateTrackId_rejected`() {
        val state = selector.select(
            roster(track("dup", "zh-CN"), track("dup", "en-US")),
            primaryId = "dup",
        )
        val reason = rejected(state).reason
        assertTrue(reason is TrackRejectReason.DuplicateTrackId)
        assertEquals("dup", (reason as TrackRejectReason.DuplicateTrackId).trackId)
    }

    @Test
    fun `emptyLanguageCode_rejected`() {
        val state = selector.select(
            roster(track("t1", "   "), track("t2", "en-US")),
            primaryId = "t2",
        )
        val reason = rejected(state).reason
        assertTrue(reason is TrackRejectReason.EmptyLanguageCode)
        assertEquals("t1", (reason as TrackRejectReason.EmptyLanguageCode).trackId)
    }

    @Test
    fun `emptyRoster_rejected`() {
        val state = selector.select(emptyList(), primaryId = "nope")
        assertTrue(rejected(state).reason is TrackRejectReason.EmptyRoster)
    }

    @Test
    fun `tooManyTracks_rejected`() {
        val many = (0..SubtitleTrackPolicy.MAX_TRACKS).map { index ->
            track("t$index", "lang-$index")
        }
        val state = selector.select(many, primaryId = "t0")
        val reason = rejected(state).reason
        assertTrue(reason is TrackRejectReason.TooManyTracks)
        val over = reason as TrackRejectReason.TooManyTracks
        assertEquals(SubtitleTrackPolicy.MAX_TRACKS + 1, over.actual)
        assertEquals(SubtitleTrackPolicy.MAX_TRACKS, over.limit)
    }

    @Test
    fun `languageCode_normalizesCaseAndUnderscore`() {
        assertEquals("zh-cn", selector.normalizeLanguageCode("zh-CN"))
        assertEquals("zh-cn", selector.normalizeLanguageCode("ZH_cn"))
        assertEquals(
            selector.normalizeLanguageCode("zh-CN"),
            selector.normalizeLanguageCode("ZH_cn"),
        )
    }

    @Test
    fun `switchSecondary_reportsPreviousSecondary`() {
        val initial = selected(
            selector.select(
                roster(track("zh", "zh-CN"), track("en", "en-US"), track("ja", "ja-JP")),
                primaryId = "zh",
                secondaryId = "en",
            ),
        )
        val report = selector.switchSecondary(initial, roster(
            track("zh", "zh-CN"), track("en", "en-US"), track("ja", "ja-JP"),
        ), secondaryId = "ja")
        assertEquals("en", report.previousSecondary?.id)
        val after = selected(report.state)
        assertEquals("ja", after.secondary.id)
        assertEquals("zh", after.primary.id)
    }

    @Test
    fun `sameInput_isIdempotent`() {
        val a = selector.select(
            roster(track("zh", "zh-CN"), track("en", "en-US")),
            primaryId = "zh",
            secondaryId = "en",
        )
        val b = selector.select(
            roster(track("zh", "zh-CN"), track("en", "en-US")),
            primaryId = "zh",
            secondaryId = "en",
        )
        assertEquals(a, b)
    }

    @Test
    fun `singleTrack_selectPrimary_onlyPrimary`() {
        val state = selector.select(roster(track("zh", "zh-CN")), primaryId = "zh")
        val only = primaryOnly(state)
        assertEquals("zh", only.primary.id)
    }

    @Test
    fun `threeTracks_switchSecondaryThroughAll`() {
        val r = roster(track("zh", "zh-CN"), track("en", "en-US"), track("ja", "ja-JP"))
        val first = selected(selector.select(r, primaryId = "zh", secondaryId = "en"))

        val toJa = selector.switchSecondary(first, r, "ja")
        assertEquals("en", toJa.previousSecondary?.id)
        assertEquals("ja", selected(toJa.state).secondary.id)

        val backToEn = selector.switchSecondary(toJa.state, r, "en")
        assertEquals("ja", backToEn.previousSecondary?.id)
        assertEquals("en", selected(backToEn.state).secondary.id)
    }

    @Test
    fun `largeSample_selectAndRepeat_isStable`() {
        val n = SubtitleTrackPolicy.MAX_TRACKS
        val sample = (0 until n).map { index ->
            track("t$index", "lang-$index")
        }
        val first = selector.select(sample, primaryId = "t0", secondaryId = "t1")
        val second = selector.select(sample, primaryId = "t0", secondaryId = "t1")
        assertEquals(first, second)
        assertEquals("t0", selected(first).primary.id)
        assertEquals("t1", selected(first).secondary.id)
    }

    @Test
    fun `deterministicOrder_rosterSwappedSelectionStillMatchesById`() {
        val a = selector.select(
            roster(track("zh", "zh-CN"), track("en", "en-US")),
            primaryId = "zh",
            secondaryId = "en",
        )
        val b = selector.select(
            roster(track("en", "en-US"), track("zh", "zh-CN")),
            primaryId = "zh",
            secondaryId = "en",
        )
        assertEquals(selected(a).primary.id, selected(b).primary.id)
        assertEquals(selected(a).secondary.id, selected(b).secondary.id)
    }

    @Test
    fun `deterministicOrder_duplicateReportedAtSecondOccurrence`() {
        val state = selector.select(
            roster(track("a", "zh-CN"), track("b", "en-US"), track("a", "ja-JP")),
            primaryId = "b",
        )
        val reason = rejected(state).reason as TrackRejectReason.DuplicateTrackId
        assertEquals("a", reason.trackId)
    }

    @Test
    fun `oversizedLanguageCode_rejected`() {
        val tooLong = "x".repeat(SubtitleTrackPolicy.MAX_LANG_CODE_LENGTH + 1)
        val state = selector.select(roster(track("t1", tooLong)), primaryId = "t1")
        val reason = rejected(state).reason
        assertTrue(reason is TrackRejectReason.OversizedLanguageCode)
        val over = reason as TrackRejectReason.OversizedLanguageCode
        assertEquals(SubtitleTrackPolicy.MAX_LANG_CODE_LENGTH + 1, over.actualLength)
        assertEquals(SubtitleTrackPolicy.MAX_LANG_CODE_LENGTH, over.limit)
    }

    @Test
    fun `primaryNotFound_rejected`() {
        val state = selector.select(
            roster(track("zh", "zh-CN"), track("en", "en-US")),
            primaryId = "missing",
        )
        val reason = rejected(state).reason
        assertTrue(reason is TrackRejectReason.PrimaryNotFound)
        assertEquals("missing", (reason as TrackRejectReason.PrimaryNotFound).requested)
    }

    @Test
    fun `secondaryNotFound_rejected`() {
        val state = selector.select(
            roster(track("zh", "zh-CN"), track("en", "en-US")),
            primaryId = "zh",
            secondaryId = "missing",
        )
        val reason = rejected(state).reason
        assertTrue(reason is TrackRejectReason.SecondaryNotFound)
        assertEquals("missing", (reason as TrackRejectReason.SecondaryNotFound).requested)
    }

    @Test
    fun `blankTrackId_rejected`() {
        val state = selector.select(
            roster(track("  ", "zh-CN"), track("en", "en-US")),
            primaryId = "en",
        )
        assertTrue(rejected(state).reason is TrackRejectReason.BlankTrackId)
    }

    @Test
    fun `clearSecondary_returnsPrimaryOnly`() {
        val r = roster(track("zh", "zh-CN"), track("en", "en-US"))
        val initial = selected(selector.select(r, primaryId = "zh", secondaryId = "en"))
        val cleared = selector.reduce(initial, SubtitleTrackEvent.ClearSecondary(r))
        assertEquals("zh", primaryOnly(cleared).primary.id)
    }

    @Test
    fun `rejected_preservesPreviousSnapshot`() {
        val r = roster(track("zh", "zh-CN"), track("en", "en-US"))
        val good = selected(selector.select(r, primaryId = "zh", secondaryId = "en"))
        val bad = selector.select(
            r,
            primaryId = "zh",
            secondaryId = "zh",
            previous = SubtitleTrackSelection(good.primary, good.secondary),
        )
        val reject = rejected(bad)
        assertEquals("zh", reject.previous?.primary?.id)
        assertEquals("en", reject.previous?.secondary?.id)
    }

    @Test
    fun `switchSecondary_toSameSecondary_isIdempotent`() {
        val r = roster(track("zh", "zh-CN"), track("en", "en-US"))
        val initial = selected(selector.select(r, primaryId = "zh", secondaryId = "en"))
        val report = selector.switchSecondary(initial, r, "en")
        assertEquals("en", report.previousSecondary?.id)
        assertEquals("en", selected(report.state).secondary.id)
    }

    @Test
    fun `hearingImpaired_flag_isPreserved`() {
        val state = selector.select(
            roster(track("sdh", "en-US", hearingImpaired = true)),
            primaryId = "sdh",
        )
        assertTrue(primaryOnly(state).primary.hearingImpaired)
    }

    @Test
    fun `normalize_nullAndBlank_toEmpty`() {
        assertEquals("", selector.normalizeLanguageCode(null))
        assertEquals("", selector.normalizeLanguageCode("   "))
    }

    @Test
    fun `reduce_selectEvent_producesSelected`() {
        val event = SubtitleTrackEvent.Select(
            roster(track("zh", "zh-CN"), track("en", "en-US")),
            primaryId = "zh",
            secondaryId = "en",
        )
        val state = selector.reduce(SubtitleTrackState.PrimaryOnly(track("placeholder", "xx")), event)
        assertEquals("zh", selected(state).primary.id)
        assertEquals("en", selected(state).secondary.id)
    }
}
