package io.legado.app.ui.book.read.config

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 朗读面板源码级契约断言（不挂 Compose 宿主，只读源码锁住写入点真实存在）。
 *
 * 锁住两类落点：
 * - 主控可达：播放 / 暂停、上一句、下一句、停止四个动作在 Fragment 接到既有 `ReadAloud` 模型
 *   接口 / `CallBack` 归宿；
 * - 参数区写回：语速、跟随系统、定时落点实时写回 `AppConfig` 既有键并调既有刷新接口，
 *   不许只改面板本地 state。
 */
class ReadAloudPanelContractTest {

    private val dialogSource: String by lazy {
        projectFile("src/main/java/io/legado/app/ui/book/read/config/ReadAloudDialog.kt").readText()
    }

    private val panelSource: String by lazy {
        projectFile("src/main/java/io/legado/app/ui/book/read/config/ReadAloudPanel.kt").readText()
    }

    @Test
    fun `transport actions reach existing model and callback exits`() {
        // 播放 / 暂停：回宿主 CallBack（旧 iv_play_pause → onClickReadAloud）。
        assertTrue(dialogSource.contains("callBack?.onClickReadAloud()"))
        // 上一句 / 下一句：既有段落跳转接口。
        assertTrue(dialogSource.contains("ReadAloud.prevParagraph(requireContext())"))
        assertTrue(dialogSource.contains("ReadAloud.nextParagraph(requireContext())"))
        // 停止朗读：既有 stop 接口后关闭面板。
        assertTrue(dialogSource.contains("ReadAloud.stop(requireContext())"))
        assertTrue(dialogSource.contains("dismissAllowingStateLoss()"))
    }

    @Test
    fun `speed and follow system write back existing config and refresh engine`() {
        // 语速档位落既有偏好键；松手后调既有 upTtsSpeechRate 即时刷新引擎语速。
        assertTrue(dialogSource.contains("AppConfig.ttsSpeechRate"))
        assertTrue(dialogSource.contains("ReadAloud.upTtsSpeechRate"))
        // 跟随系统语速落既有偏好键。
        assertTrue(dialogSource.contains("AppConfig.ttsFlowSys"))
    }

    @Test
    fun `timer writes back existing config and opens sleep timer dialog`() {
        assertTrue(dialogSource.contains("AppConfig.ttsTimer"))
        assertTrue(dialogSource.contains("ReadAloud.setTimer(requireContext(), clamped)"))
        assertTrue(dialogSource.contains("SleepTimerDialog.newInstance("))
    }

    @Test
    fun `panel exposes transport and parameter action slots`() {
        assertTrue(panelSource.contains("onPlayPause"))
        assertTrue(panelSource.contains("onPrevSentence"))
        assertTrue(panelSource.contains("onNextSentence"))
        assertTrue(panelSource.contains("onStop"))
        assertTrue(panelSource.contains("onSpeechRateChange"))
        assertTrue(panelSource.contains("onTimerChange"))
        assertTrue(panelSource.contains("onFollowSystemChange"))
    }

    @Test
    fun `panel uses shared primitives and minimum touch target`() {
        // 磨砂背板 / 滑杆 / 勾选行全部复用既有组件原语，不另起一套。
        assertTrue(panelSource.contains("DialogPanel"))
        assertTrue(panelSource.contains("DialogSliderRow"))
        assertTrue(panelSource.contains("DialogCheckRow"))
        // 触达区引用统一触控下限，不写死可视小尺寸。
        assertTrue(panelSource.contains("MIN_TOUCH_TARGET_DP"))
    }

    @Test
    fun `panel carries no material3 import and no bare hex color`() {
        assertFalse(panelSource.contains("material3"))
        assertFalse(dialogSource.contains("material3"))
        assertFalse(Regex("#[0-9A-Fa-f]{6}").containsMatchIn(panelSource))
        assertFalse(Regex("#[0-9A-Fa-f]{6}").containsMatchIn(dialogSource))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
