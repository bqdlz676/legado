package io.legado.app.ui.book.audio

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 音频播放页宿主契约：旧 View 绑定退役后，Activity 只做 Compose 装配 + 业务透传。
 *
 * 断言宿主仍保留原有业务链路（Service / 回调 / 定时 / 缓存 / 换源 / 编辑源），
 * 且不再 inflate 旧布局。
 */
class AudioPlayLayoutContractTest {

    @Test
    fun activityWiresComposeScreenAndKeepsBusinessCallbacks() {
        val activity = projectFile(
            "src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt"
        ).readText()

        assertTrue("宿主必须开启 Compose 内容壳", activity.contains("isComposeContentView = true"))
        assertTrue("宿主必须 setContent 装配 AudioPlayScreen", activity.contains("setContent"))
        assertTrue("宿主必须把画面交给 AudioPlayScreen", activity.contains("AudioPlayScreen("))
        assertTrue("保留定时弹窗链路", activity.contains("SleepTimerDialog.newInstance("))
        assertTrue("保留自定义按钮回调链路", activity.contains("SourceCallBack.callBackBtn"))
        assertTrue("保留进度调节链路", activity.contains("AudioPlay.adjustProgress"))
        assertTrue("保留停止链路", activity.contains("AudioPlay.stop()"))
        assertTrue("保留换源半屏链路", activity.contains("SourceCompareSheetDialog.newInstance"))
        assertTrue("保留编辑源链路", activity.contains("sourceEditResult.launch"))
    }

    @Test
    fun legacyLayoutsAreRetired() {
        // 旧 View 布局不再被装配，文件随 Compose 壳退役。
        assertFalseFile("src/main/res/layout/activity_audio_play.xml")
        assertFalseFile("src/main/res/layout-land/activity_audio_play.xml")
    }

    private fun assertFalseFile(path: String) {
        val file = listOf(File(path), File("app/$path")).firstOrNull { it.isFile }
        assertTrue("旧布局应已退役: $path", file == null)
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
