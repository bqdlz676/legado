package io.legado.app.core.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TtsFallbackResolver] 引擎降级链与音色补偿裁决单测（纯 JVM，只用 org.junit，不引平台 / UI
 * 类型）。断言落到选中引擎 id、音色 id、降级级数、语种替换、音高 / 语速补偿、是否需提示；
 * 每条标注「改坏哪条规则会让它红」。
 */
class TtsFallbackResolverTest {

    private fun voice(id: String, lang: Set<String> = setOf("zh-CN")) =
        TtsVoice(voiceId = id, label = id, languages = lang)

    private fun engine(
        id: String, lang: Set<String>, voices: List<TtsVoice>,
        offline: Boolean = false, quality: VoiceQuality = VoiceQuality.STANDARD,
        systemDefault: Boolean = false,
    ) = TtsEngineCapability(id, lang, voices, offline, quality, systemDefault)

    private fun resolve(
        lang: String = "zh-CN", voiceId: String = "v-wan", engineId: String = "e-a",
        engines: List<TtsEngineCapability>, network: NetworkState = NetworkState.Online,
        pitch: Int = 0, speed: Int = 0,
    ) = TtsFallbackResolver.resolve(
        TtsFallbackRequest(lang, voiceId, engineId, engines, network, TtsPreference(pitch, speed)),
    )

    /** 取 Normal 分支；非 Normal 直接红，避免空断言冒充通过。 */
    private fun normal(outcome: TtsFallbackOutcome): TtsFallbackOutcome.Normal {
        assertTrue(outcome is TtsFallbackOutcome.Normal)
        return outcome as TtsFallbackOutcome.Normal
    }

    /** 取 Degraded 分支；非 Degraded 直接红。 */
    private fun degraded(outcome: TtsFallbackOutcome): TtsFallbackOutcome.Degraded {
        assertTrue(outcome is TtsFallbackOutcome.Degraded)
        return outcome as TtsFallbackOutcome.Degraded
    }

    /** 取 Unreadable 分支；非 Unreadable 直接红。 */
    private fun unreadable(outcome: TtsFallbackOutcome): TtsFallbackOutcome.Unreadable {
        assertTrue(outcome is TtsFallbackOutcome.Unreadable)
        return outcome as TtsFallbackOutcome.Unreadable
    }

    // ---- 主路径：首选命中 ----

    @Test
    fun `首选引擎首选音色精确命中出正常裁决`() {
        // 红点：首选被误判降级，或选中错误引擎 / 音色，本断言红。
        val engines = listOf(
            engine("e-a", setOf("zh-CN"), listOf(voice("v-wan"), voice("v-yu"))),
            engine("e-b", setOf("zh-CN"), listOf(voice("v-wan"))),
        )
        val out = normal(resolve(engines = engines))
        assertEquals("e-a", out.engineId)
        assertEquals("v-wan", out.voiceId)
        assertEquals(FallbackLevel.PREFERRED, out.level)
        assertEquals("zh-CN", out.resolvedLanguage)
        assertFalse(out.languageReplaced)
        assertFalse(out.voiceReplaced)
        assertEquals(0, out.pitchCompensation)
        assertEquals(0, out.speedCompensation)
        assertFalse(out.promptUser)
        assertFalse(out.preferenceClamped)
    }

    @Test
    fun `首选引擎不支持语种退同族其他引擎`() {
        // 红点：首选引擎语种不匹配时被静默沿用，或跳到最末级，本断言红。
        val engines = listOf(
            engine("e-a", setOf("ja-JP"), listOf(voice("v-wan", setOf("ja-JP")))),
            engine("e-b", setOf("zh-CN"), listOf(voice("v-yu"))),
        )
        val out = degraded(resolve(engines = engines))
        assertEquals("e-b", out.engineId)
        assertEquals(FallbackLevel.SAME_ENGINE_FAMILY, out.level)
        assertTrue(out.promptUser)
    }

    @Test
    fun `繁体退简体显式标记语种替换并提示`() {
        // 红点：zh-TW 退 zh-CN 被静默（languageReplaced=false），本断言红。
        val engines = listOf(engine("e-a", setOf("zh-CN"), listOf(voice("v-wan"))))
        val out = degraded(resolve(lang = "zh-TW", engines = engines))
        assertEquals("e-a", out.engineId)
        assertEquals("zh-CN", out.resolvedLanguage)
        assertTrue(out.languageReplaced)
        assertTrue(out.promptUser)
    }

    @Test
    fun `其他引擎保留同 id 音色不判音色替换`() {
        // 红点：跨引擎同 id 音色被当成默认音色替换，本断言红。
        val engines = listOf(
            engine("e-a", setOf("zh-CN"), listOf(voice("v-yu"))),
            engine("e-b", setOf("zh-CN"), listOf(voice("v-wan"))),
        )
        val out = degraded(resolve(engines = engines))
        assertEquals("e-b", out.engineId)
        assertEquals("v-wan", out.voiceId)
        assertFalse(out.voiceReplaced)
    }

    @Test
    fun `全部引擎无请求音色回落默认音色并标记替换`() {
        // 红点：音色不存在被静默沿用请求 id，本断言红。
        val engines = listOf(engine("e-a", setOf("zh-CN"), listOf(voice("v-yu"))))
        val out = degraded(resolve(voiceId = "v-miss", engines = engines))
        assertEquals("v-yu", out.voiceId)
        assertTrue(out.voiceReplaced)
        assertTrue(out.promptUser)
    }

    // ---- 网络与离线 ----

    @Test
    fun `离线状态仅选离线可用引擎`() {
        // 红点：离线时选中在线引擎，本断言红。
        val engines = listOf(
            engine("e-a", setOf("zh-CN"), listOf(voice("v-wan")), offline = false),
            engine("e-b", setOf("zh-CN"), listOf(voice("v-yu")), offline = true),
        )
        val out = degraded(resolve(engines = engines, network = NetworkState.Offline))
        assertEquals("e-b", out.engineId)
    }

    @Test
    fun `离线且无离线引擎判不可朗读`() {
        // 红点：离线无候选时回退在线引擎，本断言红。
        val engines = listOf(engine("e-a", setOf("zh-CN"), listOf(voice("v-wan")), offline = false))
        val out = unreadable(resolve(engines = engines, network = NetworkState.Offline))
        assertTrue(out.trace.isNotEmpty())
    }

    @Test
    fun `网络未知从严先取离线池`() {
        // 红点：未知网络默认假定有网而先取在线引擎，本断言红。
        val engines = listOf(
            engine("e-a", setOf("zh-CN"), listOf(voice("v-wan")), offline = false),
            engine("e-b", setOf("zh-CN"), listOf(voice("v-yu")), offline = true),
        )
        val out = degraded(resolve(engines = engines, network = NetworkState.Unknown))
        assertEquals("e-b", out.engineId)
    }

    @Test
    fun `网络未知离线池空放开在线池并提示`() {
        // 红点：放开在线池后不留提示标记，本断言红。
        val engines = listOf(engine("e-a", setOf("zh-CN"), listOf(voice("v-wan")), offline = false))
        val out = normal(resolve(engines = engines, network = NetworkState.Unknown))
        assertEquals("e-a", out.engineId)
        assertTrue(out.promptUser)
    }

    // ---- 边界：空表 / 空语种 / 空能力 ----

    @Test
    fun `能力表为空判数据不足`() {
        // 红点：空表补默认引擎冒充就绪，本断言红。
        val out = resolve(engines = emptyList())
        assertTrue(out is TtsFallbackOutcome.DataInsufficient)
    }

    @Test
    fun `请求语种空串判不可受理`() {
        // 红点：空语种猜默认语种照算，本断言红。
        val engines = listOf(engine("e-a", setOf("zh-CN"), listOf(voice("v-wan"))))
        val out = resolve(lang = "", engines = engines)
        assertTrue(out is TtsFallbackOutcome.NotAdmissible)
    }

    @Test
    fun `语种集合为空的引擎被剔除并留证据`() {
        // 红点：空语种集合引擎被当成可用候选，本断言红。
        val engines = listOf(engine("e-a", emptySet(), listOf(voice("v-wan"))))
        val out = unreadable(resolve(engines = engines))
        assertTrue(out.trace.any { it.contains("语种集合为空") })
    }

    @Test
    fun `仅一个引擎且不支持语种判不可朗读`() {
        // 红点：不支持语种仍被选中，本断言红。
        val engines = listOf(engine("e-a", setOf("ja-JP"), listOf(voice("v-wan", setOf("ja-JP")))))
        val out = unreadable(resolve(engines = engines))
        assertTrue(out.trace.isNotEmpty())
    }

    @Test
    fun `音色列表为空的引擎按不可用剔除`() {
        // 红点：空音色列表引擎被选中出空音色，本断言红。
        val engines = listOf(engine("e-a", setOf("zh-CN"), emptyList()))
        val out = unreadable(resolve(engines = engines))
        assertTrue(out.trace.any { it.contains("音色列表为空") })
    }

    // ---- 偏好钳位 ----

    @Test
    fun `偏好正二百钳到一百并留痕提示`() {
        // 红点：越界偏好原样透出超范围补偿，本断言红。
        val engines = listOf(engine("e-a", setOf("zh-CN"), listOf(voice("v-wan"))))
        val out = normal(resolve(engines = engines, pitch = 200, speed = 200))
        assertEquals(100, out.pitchCompensation)
        assertEquals(100, out.speedCompensation)
        assertTrue(out.preferenceClamped)
        assertTrue(out.promptUser)
    }

    @Test
    fun `偏好负二百钳到负一百`() {
        val engines = listOf(engine("e-a", setOf("zh-CN"), listOf(voice("v-wan"))))
        val out = normal(resolve(engines = engines, pitch = -200, speed = -200))
        assertEquals(-100, out.pitchCompensation)
        assertEquals(-100, out.speedCompensation)
        assertTrue(out.preferenceClamped)
    }

    // ---- 决胜 ----

    @Test
    fun `同质量档同分按引擎 id 字典序稳定决胜`() {
        // 红点：同分并列时选择不确定或按列表序而非字典序，本断言红。
        val engines = listOf(
            engine("e-b", setOf("zh-CN"), listOf(voice("v-other-1"))),
            engine("e-a", setOf("zh-CN"), listOf(voice("v-other-2"))),
        )
        val out = degraded(resolve(engineId = "", voiceId = "v-miss", engines = engines))
        assertEquals("e-a", out.engineId)
    }

    @Test
    fun `高质量档优先于字典序`() {
        // 红点：决胜只看字典序不看质量档，本断言红。
        val engines = listOf(
            engine("e-a", setOf("zh-CN"), listOf(voice("v-other-1")), quality = VoiceQuality.LOW),
            engine("e-b", setOf("zh-CN"), listOf(voice("v-other-2")), quality = VoiceQuality.HIGH),
        )
        val out = degraded(resolve(engineId = "", voiceId = "v-miss", engines = engines))
        assertEquals("e-b", out.engineId)
    }

    @Test
    fun `系统默认引擎标记在默认级优先选中`() {
        // 红点：systemDefault 标记不参与优先，本断言红。
        val engines = listOf(
            engine("e-a", setOf("zh-CN"), listOf(voice("v-yu")), systemDefault = true),
            engine("e-b", setOf("ja-JP"), listOf(voice("v-jp", setOf("ja-JP")))),
        )
        val out = degraded(resolve(engineId = "e-a", voiceId = "v-wan", engines = engines))
        assertEquals("e-a", out.engineId)
        assertEquals(FallbackLevel.SYSTEM_DEFAULT, out.level)
    }

    // ---- 降级链末级与补偿 ----

    @Test
    fun `在线引擎不支持语种时离线包级兜底并叠减速补偿`() {
        // 红点：末级补偿偏移缺失，或离线包被提前跳过，本断言红。
        val engines = listOf(
            engine("e-a", setOf("ja-JP"), listOf(voice("v-jp", setOf("ja-JP"))), offline = false),
            engine("e-b", setOf("zh-CN"), listOf(voice("v-yu")), offline = true),
        )
        val out = degraded(resolve(engines = engines))
        assertEquals("e-b", out.engineId)
        assertEquals(FallbackLevel.OFFLINE_PACKAGE, out.level)
        assertEquals(-2, out.pitchCompensation)
        assertEquals(-5, out.speedCompensation)
        assertTrue(out.promptUser)
    }

    @Test
    fun `古文朗读标记退中文普通话族`() {
        // 红点：古文标记无族回退直接判不可朗读，本断言红。
        val engines = listOf(engine("e-a", setOf("zh-CN"), listOf(voice("v-wan"))))
        val out = degraded(resolve(lang = "classical-zh", engines = engines))
        assertEquals("zh-CN", out.resolvedLanguage)
        assertTrue(out.languageReplaced)
    }

    @Test
    fun `日语 ja-JP 退 ja 族语种`() {
        val engines = listOf(engine("e-a", setOf("ja"), listOf(voice("v-jp"))))
        val out = degraded(resolve(lang = "ja-JP", engines = engines))
        assertEquals("ja", out.resolvedLanguage)
        assertTrue(out.languageReplaced)
    }

    @Test
    fun `未指定引擎未指定音色走同族决胜并标记音色替换`() {
        // 红点：空请求 id 触发不可受理，或不标记默认音色替换，本断言红。
        val engines = listOf(engine("e-a", setOf("zh-CN"), listOf(voice("v-yu"))))
        val out = degraded(resolve(engineId = "", voiceId = "", engines = engines))
        assertEquals("e-a", out.engineId)
        assertEquals("v-yu", out.voiceId)
        assertEquals(FallbackLevel.SAME_ENGINE_FAMILY, out.level)
        assertTrue(out.voiceReplaced)
    }

    @Test
    fun `补偿叠加级别偏移后仍钳在声明范围内`() {
        // 红点：偏好满格叠偏移后越出 [-100,100]，本断言红。
        val engines = listOf(
            engine("e-a", setOf("ja-JP"), listOf(voice("v-jp", setOf("ja-JP"))), offline = false),
            engine("e-b", setOf("zh-CN"), listOf(voice("v-yu")), offline = true),
        )
        val out = degraded(resolve(engines = engines, pitch = 100, speed = 100))
        assertTrue(out.pitchCompensation in TtsFallbackResolver.PREFERENCE_MIN..TtsFallbackResolver.PREFERENCE_MAX)
        assertTrue(out.speedCompensation in TtsFallbackResolver.PREFERENCE_MIN..TtsFallbackResolver.PREFERENCE_MAX)
        assertEquals(98, out.pitchCompensation)
        assertEquals(95, out.speedCompensation)
    }

    @Test
    fun `系统默认级补偿音高减二语速减三`() {
        val engines = listOf(
            engine("e-a", setOf("zh-CN"), listOf(voice("v-yu")), systemDefault = true),
            engine("e-b", setOf("ja-JP"), listOf(voice("v-jp", setOf("ja-JP")))),
        )
        val out = degraded(resolve(engineId = "e-a", voiceId = "v-wan", engines = engines, pitch = 0, speed = 0))
        assertEquals(FallbackLevel.SYSTEM_DEFAULT, out.level)
        assertEquals(-2, out.pitchCompensation)
        assertEquals(-3, out.speedCompensation)
    }

    @Test
    fun `不可朗读结论逐级证据链可回溯`() {
        // 红点：不可朗读无 trace 留痕，验收无法回溯每级跳过原因，本断言红。
        val engines = listOf(engine("e-a", setOf("fr-FR"), listOf(voice("v-fr", setOf("fr-FR")))))
        val out = unreadable(resolve(engines = engines))
        assertTrue(out.trace.any { it.startsWith("L0") })
        assertTrue(out.trace.any { it.startsWith("L1") })
    }
}
