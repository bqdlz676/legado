package io.legado.app.audio.tts

import io.legado.app.audio.TtsIssue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [TtsFallbackPolicy] 引擎可用性裁决纯 JVM 验收。 */
class TtsFallbackPolicyTest {

    @Test
    fun `可用路径`() {
        val decision = TtsFallbackPolicy.decide(hasEngine = true, voicePackOk = true, initOk = true)
        assertEquals(TtsFallback.AVAILABLE, decision)
        assertFalse(TtsFallbackPolicy.textOnly(decision))
        assertNull(TtsFallbackPolicy.issueOf(decision))
    }

    @Test
    fun `三类不可用分别落对应边界`() {
        assertEquals(TtsFallback.NO_ENGINE, TtsFallbackPolicy.decide(false, true, true))
        assertEquals(TtsFallback.VOICE_PACK_MISSING, TtsFallbackPolicy.decide(true, false, true))
        assertEquals(TtsFallback.INIT_FAILED, TtsFallbackPolicy.decide(true, true, false))
        assertEquals(TtsIssue.NO_ENGINE, TtsFallbackPolicy.issueOf(TtsFallback.NO_ENGINE))
        assertEquals(TtsIssue.VOICE_PACK_MISSING, TtsFallbackPolicy.issueOf(TtsFallback.VOICE_PACK_MISSING))
        assertEquals(TtsIssue.INIT_FAILED, TtsFallbackPolicy.issueOf(TtsFallback.INIT_FAILED))
    }

    @Test
    fun `不可用一律纯文字高亮兜底`() {
        listOf(TtsFallback.NO_ENGINE, TtsFallback.VOICE_PACK_MISSING, TtsFallback.INIT_FAILED)
            .forEach { assertTrue(TtsFallbackPolicy.textOnly(it)) }
    }
}
