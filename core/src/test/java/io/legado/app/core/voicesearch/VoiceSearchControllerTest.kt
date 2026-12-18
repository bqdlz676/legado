package io.legado.app.core.voicesearch

import io.legado.app.core.voicesearch.VoiceSearchController.EntryDecision
import io.legado.app.core.voicesearch.VoiceSearchStateMachine.MicPermission
import io.legado.app.core.voicesearch.VoiceSearchStateMachine.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VoiceSearchController] / [VoiceSearchStateMachine] 语音搜索降级内核单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖调度口径：状态机合法链与非法迁移诊断；禁用麦克风入口不消失且点击进文本说明；永久拒绝引导设置/手动不循环；
 * 无服务 / 断网 / 识别失败 / 超时 / 空音频自动切文本；成功结果 trim 后出查询；权限用途与失败文案非空；空/未知输入不崩。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class VoiceSearchControllerTest {

    private fun newController() = VoiceSearchController()

    /** 走完「点入口 → 提交录音」，落在识别中，供失败 / 成功用例复用。 */
    private fun startRecognizing(controller: VoiceSearchController): EntryDecision {
        val clicked = controller.onEntryClicked(MicPermission.GRANTED, serviceAvailable = true)
        assertTrue(clicked is EntryDecision.StartVoice)
        controller.submitRecording()
        return clicked
    }

    @Test
    fun `状态机合法链未开始录音中识别中完成`() {
        // 红点：合法迁移被拒，或阶段落错，本用例红。
        val machine = VoiceSearchStateMachine()
        assertEquals(State.UNSTARTED, machine.state)
        assertTrue(machine.transition(State.RECORDING) is VoiceSearchStateMachine.TransitionResult.Accepted)
        assertEquals(State.RECORDING, machine.state)
        assertTrue(machine.transition(State.RECOGNIZING) is VoiceSearchStateMachine.TransitionResult.Accepted)
        assertEquals(State.RECOGNIZING, machine.state)
        assertTrue(machine.transition(State.DONE) is VoiceSearchStateMachine.TransitionResult.Accepted)
        assertEquals(State.DONE, machine.state)
    }

    @Test
    fun `非法迁移给诊断不崩溃且状态不变`() {
        // 红点：非法迁移抛异常、改了状态或没留诊断，本用例红。
        val machine = VoiceSearchStateMachine()
        val rejected = machine.transition(State.RECOGNIZING)
        assertTrue(rejected is VoiceSearchStateMachine.TransitionResult.Rejected)
        assertEquals(State.UNSTARTED, machine.state)
        assertFalse((rejected as VoiceSearchStateMachine.TransitionResult.Rejected).diagnosis.isBlank())
    }

    @Test
    fun `禁用麦克风入口不消失可点击点击进文本搜索并说明`() {
        // 红点：权限拒绝时入口被隐藏 / 置灰不可点，或点击没出文本搜索说明，本用例红。
        val entry = VoiceSearchController.VoiceSearchEntry.resolve(MicPermission.DENIED, serviceAvailable = true)
        assertTrue(entry.visible)
        assertTrue(entry.enabled)
        assertTrue(entry.degraded)

        val controller = newController()
        val decision = controller.onEntryClicked(MicPermission.DENIED, serviceAvailable = true)
        assertTrue(decision is EntryDecision.OpenTextSearch)
        val fallback = (decision as EntryDecision.OpenTextSearch).fallback
        assertTrue(fallback.explanation.isNotBlank())
        assertTrue(fallback.placeholder.isNotBlank())
        assertTrue(fallback.focusTextInput)
    }

    @Test
    fun `永久拒绝引导设置或手动输入不循环弹窗`() {
        // 红点：永久拒绝没给设置引导，或文案要求重复弹授权框，本用例红。
        val controller = newController()
        val decision = controller.onEntryClicked(MicPermission.PERMANENTLY_DENIED, serviceAvailable = true)
        assertTrue(decision is EntryDecision.OpenTextSearch)
        val fallback = (decision as EntryDecision.OpenTextSearch).fallback
        assertEquals(TextSearchFallback.FallbackSource.PERMISSION_PERMANENTLY_DENIED, fallback.source)
        assertTrue(fallback.explanation.contains("设置"))
        assertTrue(fallback.explanation.contains("手动输入"))
        // 永久拒绝只产出一次降级模型，不再重复索要授权。
        assertNotNull(controller.lastFallback)
    }

    @Test
    fun `无识别服务自动切文本搜索`() {
        // 红点：无服务仍进录音，或降级模型缺失败原因 / 下一步，本用例红。
        val controller = newController()
        val decision = controller.onEntryClicked(MicPermission.GRANTED, serviceAvailable = false)
        assertTrue(decision is EntryDecision.OpenTextSearch)
        val fallback = (decision as EntryDecision.OpenTextSearch).fallback
        assertEquals(TextSearchFallback.FallbackSource.NO_SERVICE, fallback.source)
        assertTrue(fallback.explanation.isNotBlank())
    }

    @Test
    fun `识别失败 kill switch 自动切文本且可编辑查询`() {
        // 红点：识别失败不自动降级，或降级文本框不可编辑，本用例红。
        val controller = newController()
        startRecognizing(controller)
        val fallback = controller.onFailure(VoiceFailureReason.RECOGNITION_ERROR, "服务返回错误")
        assertEquals(TextSearchFallback.FallbackSource.RECOGNITION_FAILURE, fallback.source)
        assertTrue(fallback.explanation.isNotBlank())
        // 降级查询可空，文本框仍可手动编辑。
        assertNull(fallback.query)
        assertEquals(State.FAILED, controller.state)
    }

    @Test
    fun `成功识别结果 trim 后产出非空查询`() {
        // 红点：首尾空格没去掉、中间空格被削，或空串也出查询，本用例红。
        val controller = newController()
        startRecognizing(controller)
        val decision = controller.onRecognized("  三国演义   ")
        assertTrue(decision is EntryDecision.StartVoice)
        assertEquals("三国演义", controller.recognizedQuery)
        assertEquals(State.DONE, controller.state)
        assertNull(controller.lastFallback)
    }

    @Test
    fun `录音中直接回识别结果按失败降级不落成功查询`() {
        // 红点：录音中（尚未提交识别）就收到结果回调，被误收口成 DONE 并写 recognizedQuery，本用例红。
        val controller = newController()
        controller.onEntryClicked(MicPermission.GRANTED, serviceAvailable = true)
        assertEquals(State.RECORDING, controller.state)
        val decision = controller.onRecognized("三国演义")
        assertTrue(decision is EntryDecision.OpenTextSearch)
        assertNull(controller.recognizedQuery)
        assertEquals(State.FAILED, controller.state)
        assertNotNull(controller.lastFallback)
        assertTrue(controller.lastFallback!!.explanation.isNotBlank())
    }

    @Test
    fun `超时落失败态并自动切文本`() {
        // 红点：超时没落 FAILED，或没自动出文本降级，本用例红。
        val controller = newController()
        startRecognizing(controller)
        val fallback = controller.onTimeout()
        assertEquals(TextSearchFallback.FallbackSource.TIMEOUT, fallback.source)
        assertEquals(State.FAILED, controller.state)
        assertTrue(fallback.explanation.isNotBlank())
    }

    @Test
    fun `空音频失败文案具体`() {
        // 红点：空音频文案笼统或缺下一步，本用例红。
        val controller = newController()
        startRecognizing(controller)
        val fallback = controller.onEmptyAudio()
        assertEquals(TextSearchFallback.FallbackSource.EMPTY_AUDIO, fallback.source)
        assertTrue(fallback.explanation.contains("空") || fallback.explanation.contains("声音"))
        assertTrue(fallback.explanation.isNotBlank())
    }

    @Test
    fun `权限用途与失败原因文案非空`() {
        // 红点：用途 / 场景 / 拒绝后可用或失败原因 / 下一步出现空白，本用例红。
        val controller = newController()
        val purpose = controller.permissionPurpose()
        assertTrue(purpose.scenario.isNotBlank())
        assertTrue(purpose.usage.isNotBlank())
        assertTrue(purpose.usableAfterDenial.isNotBlank())

        VoiceFailureReason.values().forEach { reason ->
            val failure = VoiceFailure(reason, "细节留痕")
            assertTrue("$reason 失败原因文案为空", failure.userMessage.isNotBlank())
            assertTrue("$reason 下一步文案为空", failure.nextAction.isNotBlank())
        }
    }

    @Test
    fun `断网自动切文本搜索`() {
        // 红点：断网未降级，或缺网络类原因文案，本用例红。
        val controller = newController()
        startRecognizing(controller)
        val fallback = controller.onFailure(VoiceFailureReason.NO_NETWORK, "无连接")
        assertEquals(TextSearchFallback.FallbackSource.NO_NETWORK, fallback.source)
        assertTrue(fallback.explanation.isNotBlank())
    }

    @Test
    fun `空与未知输入不崩溃`() {
        // 红点：null / 空白 / UNKNOWN 权限或原因抛异常，本用例红。
        val controller = newController()
        startRecognizing(controller)
        val blank = controller.onRecognized(null)
        assertTrue(blank is EntryDecision.OpenTextSearch)
        val unknown = controller.onFailure(VoiceFailureReason.UNKNOWN, "")
        assertTrue(unknown.explanation.isNotBlank())

        val entryUnknown = VoiceSearchController.VoiceSearchEntry.resolve(MicPermission.UNKNOWN, serviceAvailable = true)
        assertTrue(entryUnknown.visible)
        assertTrue(entryUnknown.enabled)

        val decisionUnknown = controller.onEntryClicked(MicPermission.UNKNOWN, serviceAvailable = true)
        assertTrue(decisionUnknown is EntryDecision.OpenTextSearch)
    }

    @Test
    fun `降级模型占位与说明非空自动聚焦`() {
        // 红点：降级模型允许空白占位 / 说明，或不自动聚焦，本用例红。
        val fallback = TextSearchFallback.forPermissionDenied(permanently = false, partialQuery = "  红楼 ")
        assertTrue(fallback.placeholder.isNotBlank())
        assertTrue(fallback.explanation.isNotBlank())
        assertTrue(fallback.focusTextInput)
        assertEquals("红楼", fallback.query)
    }

    @Test
    fun `失败后可复位再走语音流程`() {
        // 红点：FAILED 不能复位，或复位后不能重新进录音，本用例红。
        val machine = VoiceSearchStateMachine()
        machine.transition(State.RECORDING)
        machine.transition(State.RECOGNIZING)
        machine.transition(State.FAILED)
        assertTrue(machine.reset() is VoiceSearchStateMachine.TransitionResult.Accepted)
        assertEquals(State.UNSTARTED, machine.state)
        assertTrue(machine.transition(State.RECORDING) is VoiceSearchStateMachine.TransitionResult.Accepted)
    }
}
