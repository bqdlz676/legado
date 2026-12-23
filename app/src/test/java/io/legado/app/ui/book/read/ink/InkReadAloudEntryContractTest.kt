package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 新壳朗读入口源码级契约断言（不挂 Compose / Robolectric 宿主，只读源码锁住接线点真实存在）。
 *
 * 对应决议表「单 1 · TTS Compose 双源定性与新壳朗读控制面落点」静态验收锚点：
 * - 更多菜单增可选「朗读设置」行，回调进宿主 [InkReadActivity]；
 * - 面板动作链直达既有 `ReadAloud` 模型接口，不构造 X74 独立引擎桥运行时；
 * - 定时选择走既有 [io.legado.app.ui.widget.dialog.SleepTimerDialog] 回调归宿。
 *
 * 可达性（半屏开合动效 / 三态回显 / 真机手感）需 Robolectric / 真机环境，不在本纯 JVM 件覆盖。
 */
class InkReadAloudEntryContractTest {

    private val menuSource: String by lazy {
        projectFile("src/main/java/io/legado/app/ui/book/read/ink/InkMoreMenuSheet.kt").readText()
    }

    private val activitySource: String by lazy {
        projectFile("src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt").readText()
    }

    @Test
    fun `menu sheet declares optional read aloud row callback`() {
        // 可选回调签名与「加书签」行同构：不传回调时该行不进入组合树。
        assertTrue(menuSource.contains("onOpenReadAloud: (() -> Unit)? = null"))
        // W8：文案收口到 strings，静态锚点改钉「行使用 aloud_config 资源 + 回调接线」。
        assertTrue(menuSource.contains("R.string.aloud_config"))
        assertTrue(menuSource.contains("MenuRow(label = readAloudLabel, onClick = onOpenReadAloud)"))
    }

    @Test
    fun `activity passes callback and opens panel through private method`() {
        assertTrue(activitySource.contains("onOpenReadAloud = {"))
        assertTrue(activitySource.contains("openReadAloudPanel()"))
        // 半屏复用壳内既有 InkHalfSheet，面板件取既有 ReadAloudPanel 行组与状态 / 动作模型。
        assertTrue(activitySource.contains("ReadAloudPanel("))
        assertTrue(activitySource.contains("ReadAloudState("))
        assertTrue(activitySource.contains("ReadAloudActions("))
    }

    @Test
    fun `transport and chapter actions reach existing model interfaces`() {
        assertTrue(activitySource.contains("ReadAloud.prevParagraph(this)"))
        assertTrue(activitySource.contains("ReadAloud.nextParagraph(this)"))
        assertTrue(activitySource.contains("ReadAloud.prevChapter(this)"))
        assertTrue(activitySource.contains("ReadAloud.nextChapter(this)"))
    }

    @Test
    fun `timer rate and engine name reach existing model and config`() {
        assertTrue(activitySource.contains("ReadAloud.setTimer(this, clamped)"))
        assertTrue(activitySource.contains("ReadAloud.setTimer(this, minute)"))
        assertTrue(activitySource.contains("ReadAloud.setChapterStop(this, count)"))
        assertTrue(activitySource.contains("ReadAloud.upTtsSpeechRate(this)"))
        assertTrue(activitySource.contains("ReadAloud.getEngineName(this)"))
        assertTrue(activitySource.contains("AppConfig.ttsSpeechRate"))
        assertTrue(activitySource.contains("AppConfig.ttsFlowSys"))
        assertTrue(activitySource.contains("AppConfig.ttsTimer"))
    }

    @Test
    fun `sleep timer dialog callback lands on activity overrides`() {
        assertTrue(activitySource.contains("override fun onSleepTimerMinute(minute: Int)"))
        assertTrue(activitySource.contains("override fun onSleepTimerChapter(count: Int)"))
        assertTrue(activitySource.contains("SleepTimerDialog.newInstance("))
    }

    @Test
    fun `aloud panel subscribes timer bus and syncs minute mirror`() {
        // 两路定时总线订阅（分钟 DS / 章节停 CHAPTER_STOP）回贴面板镜像，口径同 legacy
        // ReadAloudDialog.observeLiveBus；缺任一路则服务侧变更后面板标签滞后到重开回灌。
        assertTrue(activitySource.contains("EventBus.READ_ALOUD_DS"))
        assertTrue(activitySource.contains("EventBus.READ_ALOUD_CHAPTER_STOP"))
        // 滑杆落点同步 aloudTimeMinute 镜像，定时标签即时跟随，不靠总线事后回贴。
        assertTrue(activitySource.contains("aloudTimeMinute = clamped"))
    }

    @Test
    fun `no x74 independent bridge runtime wired into ink host`() {
        // 裁定 A 系（独立引擎桥 + tts/ 宿主）不接新壳；ink/ 宿主零引用桥件符号。
        assertFalse(activitySource.contains("TtsEngineBridge"))
        assertFalse(activitySource.contains("TtsPlaybackController"))
        assertFalse(activitySource.contains("TtsSegmenter"))
        assertFalse(activitySource.contains("TtsReaderHost"))
        assertFalse(activitySource.contains("TtsControlPanel"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
