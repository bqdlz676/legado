package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.viewlayer.BookmarkUi
import io.legado.app.ui.components.viewlayer.ChapterUi
import io.legado.app.ui.components.viewlayer.ChapterListScreen
import io.legado.app.ui.components.viewlayer.BookmarkListScreen
import io.legado.app.ui.components.viewlayer.ChoiceOption
import io.legado.app.ui.components.viewlayer.InkChoiceListSheet
import io.legado.app.ui.components.viewlayer.VideoFloatingController
import io.legado.app.ui.components.viewlayer.InkVideoControllerBar
import io.legado.app.ui.login.LoginMenuAction
import io.legado.app.ui.login.LoginRowKind
import io.legado.app.ui.login.LoginRowUi
import io.legado.app.ui.login.SourceLoginPanel
import io.legado.app.ui.login.SourceLoginState
import io.legado.app.ui.main.explore.ExploreLoadState
import io.legado.app.ui.main.explore.InkExploreScreen
import org.junit.Rule
import org.junit.Test

/**
 * 视图层快照 · PartB：目录 / 书签屏、选集倍速弹窗、视频控制器、发现 / 登录替换屏。
 * 离线夹具；播放器表面仍归 gsyVideo AndroidView，本批只锁控制器外层编排。
 */
class ViewLayerSnapshotPartB {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ── 重写件：目录 / 书签屏（fragment_chapter_list / fragment_bookmark） ──

    @Test
    fun bookmarkListScreen() {
        paparazzi.snapshot {
            Frame {
                BookmarkListScreen(
                    items = listOf(
                        BookmarkUi(title = "第十二章 · 赤壁怀古", lines = listOf("正文摘录：大江东去…")),
                        BookmarkUi(title = "第三章 · 兰亭集序", lines = listOf("备注：待重读")),
                    ),
                    onOpen = {},
                )
            }
        }
    }

    @Test
    fun chapterListScreen() {
        paparazzi.snapshot {
            Frame {
                ChapterListScreen(
                    chapters = listOf(
                        ChapterUi(title = "第一章 · 洛神赋", tag = "今天 14:30", wordCount = "3200 字"),
                        ChapterUi(title = "第二章 · 景福殿", locked = true),
                        ChapterUi(title = "第三章 · 文选"),
                    ),
                    currentIndex = 0,
                    currentInfo = "第一章 · 洛神赋",
                    onSelect = {},
                    onTop = {},
                    onBottom = {},
                )
            }
        }
    }

    // ── 重写件：选集 / 倍速弹窗（switch_episode / switch_speed_video_dialog） ──

    @Test
    fun choiceEpisodeSheet() {
        paparazzi.snapshot {
            Frame {
                InkChoiceListSheet(
                    title = "选集",
                    options = listOf(
                        ChoiceOption("第 1 集", selected = true),
                        ChoiceOption("第 2 集"),
                        ChoiceOption("第 3 集"),
                    ),
                    onPick = {},
                )
            }
        }
    }

    @Test
    fun choiceSpeedSheet() {
        paparazzi.snapshot {
            Frame {
                InkChoiceListSheet(
                    title = "倍速",
                    options = listOf(
                        ChoiceOption("0.5x"),
                        ChoiceOption("1.0x", selected = true),
                        ChoiceOption("1.5x"),
                        ChoiceOption("2.0x"),
                    ),
                    onPick = {},
                )
            }
        }
    }

    // ── 重写件：视频控制器（video_layout_controller / _full / _floating） ──

    @Test
    fun videoControllerNormal() {
        paparazzi.snapshot {
            Frame {
                InkVideoControllerBar(
                    current = "00:12",
                    total = "12:30",
                    progress = 0.16f,
                    playing = true,
                    fullscreen = false,
                )
            }
        }
    }

    @Test
    fun videoControllerFull() {
        paparazzi.snapshot {
            Frame {
                InkVideoControllerBar(
                    current = "03:24",
                    total = "12:30",
                    progress = 0.28f,
                    playing = false,
                    fullscreen = true,
                    onEpisode = {},
                    onSpeed = {},
                    onToggleDanmaku = {},
                )
            }
        }
    }

    @Test
    fun floatingController() {
        paparazzi.snapshot {
            Frame {
                VideoFloatingController(
                    onClose = {},
                    onFullscreen = {},
                    onPlayPause = {},
                    progress = 0.42f,
                    playing = true,
                )
            }
        }
    }

    // ── 替换件：发现页 / 登录面板（fragment_explore / _ink、fragment_web_view_login） ──

    @Test
    fun exploreScreenReplacement() {
        paparazzi.snapshot {
            InkExploreScreen(state = ExploreLoadState.Loading)
        }
    }

    @Test
    fun loginPanelReplacement() {
        paparazzi.snapshot {
            Frame {
                SourceLoginPanel(
                    state = SourceLoginState(
                        title = "Login · 源",
                        loading = false,
                        rows = listOf(
                            LoginRowUi(key = "account", kind = LoginRowKind.TEXT, label = "Account", value = "reader"),
                            LoginRowUi(key = "password", kind = LoginRowKind.PASSWORD, label = "Password", value = "••••"),
                        ),
                    ),
                    onTextChange = { _, _ -> },
                    onSelect = { _, _ -> },
                    onAction = {},
                    onToggle = {},
                    onMenu = { _: LoginMenuAction -> },
                    onDismiss = {},
                )
            }
        }
    }

    @Composable
    private fun Frame(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
            ) {
                content()
            }
        }
    }
}
