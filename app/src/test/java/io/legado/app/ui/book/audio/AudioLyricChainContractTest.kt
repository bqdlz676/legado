package io.legado.app.ui.book.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 音频页歌词同步链契约（源码级断言，JVM 直跑，不依赖 Compose / Android 控件）。
 *
 * 验收口径：宿主取回 [LyricViewX] 实例后必须真正接进歌词同步链——
 * 视图就绪补喂、LRC 装载、进度回调滚动高亮三环都在生产源里有落点；
 * 无壳环境探测降级路径保留；无歌词落占位而不是空视图。
 * 断言字面量逐字抄自生产源，生产侧改动本件需同步更新。
 */
class AudioLyricChainContractTest {

    @Test
    fun hostWiresAttachedViewIntoLoadAndProgressChain() {
        val activity = projectFile(
            "src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt"
        ).readText()

        // 就绪回调不再是空壳赋值：实例必须交给 attach 处理器补喂当前歌词。
        assertTrue(
            "宿主必须把就绪回调接到 onLyricViewAttached",
            activity.contains("onLyricViewReady = ::onLyricViewAttached"),
        )
        assertTrue(
            "attach 处理器必须留存视图实例",
            activity.contains("lyricView = view"),
        )
        // LRC 装载环：解析出时间轴行后必须真正 loadLyric 进视图。
        assertTrue(
            "补喂链路必须调用 feedLyricToView",
            activity.contains("feedLyricToView(sourceLrc, lyricEntries)"),
        )
        assertTrue(
            "歌词必须装载进 LyricViewX",
            activity.contains("view.loadLyric(lyricEntries)"),
        )
        // 进度环：播放进度回调必须 updateTime 驱动当前行滚动 / 高亮。
        assertTrue(
            "进度回调必须 updateTime 同步当前行",
            activity.contains("lyricView?.updateTime(position.toLong(), false)"),
        )
        // 来源裁定环：本地同名 .lrc 优先，书源 LRC 兜底。
        assertTrue(
            "必须经过 AudioLyricResolver 裁定来源",
            activity.contains("AudioLyricResolver.resolve(localLrc, sourceLrc)"),
        )
    }

    @Test
    fun screenKeepsShellFallbackAndRendersEmptyPlaceholder() {
        val screen = projectFile(
            "src/main/java/io/legado/app/ui/book/audio/AudioPlayScreen.kt"
        ).readText()

        // 无壳环境（Paparazzi / layoutlib）探测降级路径不许改回直连。
        assertTrue(
            "保留构造探测锁定的降级口径",
            screen.contains("runCatching { LyricViewX(context) }.getOrNull()"),
        )
        // 无歌词档：宿主裁定无可用歌词时落占位，不挂空视图。
        assertTrue(
            "画面必须消费 lyricPresent 裁定结果",
            screen.contains("lyricPresent = state.lyricPresent"),
        )
        assertTrue(
            "无歌词必须走 LyricEmptyPlaceholder 占位",
            screen.contains("!lyricPresent -> LyricEmptyPlaceholder()"),
        )
        assertFalse("画面层不许引入 MaterialTheme / M3", screen.contains("androidx.compose.material3"))
        assertFalse("画面层不许内联 hex 字面量", Regex("#[0-9A-Fa-f]{6,8}").containsMatchIn(screen))
    }

    @Test
    fun resolverNormalizesBlankAndNullLiterals() {
        assertNull(AudioLyricResolver.normalize(null))
        assertNull(AudioLyricResolver.normalize(""))
        assertNull(AudioLyricResolver.normalize(" \n\t"))
        assertNull(AudioLyricResolver.normalize("null"))
        assertNull(AudioLyricResolver.normalize(" null "))
        assertEquals("[00:01.00]First", AudioLyricResolver.normalize(" [00:01.00]First\n"))
    }

    @Test
    fun resolverPrefersLocalLrcAndFallsBackToSource() {
        val localFirst = AudioLyricResolver.resolve("[00:00.50]本地", "[00:01.00]源")
        assertEquals("[00:00.50]本地", localFirst.text)
        assertEquals(ResolvedLyric.Origin.LOCAL_FILE, localFirst.origin)

        val sourceFallback = AudioLyricResolver.resolve(null, "[00:01.00]源")
        assertEquals("[00:01.00]源", sourceFallback.text)
        assertEquals(ResolvedLyric.Origin.SOURCE, sourceFallback.origin)

        val absent = AudioLyricResolver.resolve("null", "  ")
        assertFalse(absent.present)
        assertEquals(ResolvedLyric.Origin.NONE, absent.origin)
    }

    @Test
    fun sameNameLrcNameReplacesExtension() {
        assertEquals("episode_3.lrc", AudioLyricResolver.sameNameLrcName("episode_3.mp3"))
        assertEquals("episode_3.lrc", AudioLyricResolver.sameNameLrcName("episode_3"))
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
