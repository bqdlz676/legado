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
import io.legado.app.ui.components.list.ChapterRow
import io.legado.app.ui.components.list.ChapterVariant
import io.legado.app.ui.components.list.CoverCell
import io.legado.app.ui.components.list.CoverCellVariant
import io.legado.app.ui.components.list.GroupControl
import io.legado.app.ui.components.list.GroupHeaderRow
import io.legado.app.ui.components.list.MangaPageRow
import io.legado.app.ui.components.list.MangaPageState
import io.legado.app.ui.components.list.MangaVariant
import io.legado.app.ui.components.list.SourceEditRow
import org.junit.Rule
import org.junit.Test

/**
 * 列表项族快照 · PartB：章节目录 / 封面格 / 分组头 / 规则编辑 / 漫画页。
 * 离线夹具文案，不起 ViewModel / 网络 / 路由；图片画笔留空走占位底衬。
 */
class ListItemsSnapshotPartB {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    @Test
    fun chapterListRow() {
        paparazzi.snapshot {
            Frame {
                ChapterRow(
                    title = "第十二章 · 赤壁怀古",
                    tag = "今天 14:30",
                    wordCount = "3200 字",
                    locked = true,
                    checked = true,
                )
            }
        }
    }

    @Test
    fun chapterVideoChip() {
        paparazzi.snapshot {
            Frame {
                ChapterRow(
                    title = "第一卷",
                    variant = ChapterVariant.VIDEO_CHIP,
                )
            }
        }
    }

    @Test
    fun chapterVideoVolume() {
        paparazzi.snapshot {
            Frame {
                ChapterRow(
                    title = "卷上",
                    variant = ChapterVariant.VIDEO_VOLUME,
                )
            }
        }
    }

    @Test
    fun coverCellBanner() {
        paparazzi.snapshot {
            Frame {
                CoverCell(
                    title = "中华书局校本",
                    variant = CoverCellVariant.COVER_BANNER,
                )
            }
        }
    }

    @Test
    fun coverCellSquare() {
        paparazzi.snapshot {
            Frame {
                CoverCell(
                    title = "烟雨楼",
                    variant = CoverCellVariant.BG_SQUARE,
                )
            }
        }
    }

    @Test
    fun coverCellRssIcon() {
        paparazzi.snapshot {
            Frame {
                CoverCell(
                    title = "古文札记",
                    variant = CoverCellVariant.RSS_ICON,
                )
            }
        }
    }

    @Test
    fun groupHeaderEditDelete() {
        paparazzi.snapshot {
            Frame {
                GroupHeaderRow(
                    title = "诗文合集",
                    control = GroupControl.EDIT_DELETE,
                )
            }
        }
    }

    @Test
    fun groupHeaderEditSwitch() {
        paparazzi.snapshot {
            Frame {
                GroupHeaderRow(
                    title = "连载篇目",
                    control = GroupControl.EDIT_SWITCH,
                    switchChecked = true,
                )
            }
        }
    }

    @Test
    fun groupHeaderSpinnerChips() {
        paparazzi.snapshot {
            Frame {
                GroupHeaderRow(
                    title = "来源分组",
                    control = GroupControl.SPINNER_ARROW,
                    options = listOf("起点中文"),
                    chips = listOf("小说", "散文", "笔记"),
                )
            }
        }
    }

    @Test
    fun sourceEditRow() {
        paparazzi.snapshot {
            Frame {
                SourceEditRow(
                    text = "// 章节名规则示例",
                    hint = "在此录入规则",
                )
            }
        }
    }

    @Test
    fun mangaPageLoading() {
        paparazzi.snapshot {
            Frame {
                MangaPageRow(
                    state = MangaPageState.LOADING,
                    progress = 42,
                    variant = MangaVariant.PAGE,
                )
            }
        }
    }

    @Test
    fun mangaPageError() {
        paparazzi.snapshot {
            Frame {
                MangaPageRow(
                    state = MangaPageState.ERROR,
                    variant = MangaVariant.PAGE,
                )
            }
        }
    }

    @Test
    fun mangaEdge() {
        paparazzi.snapshot {
            Frame {
                MangaPageRow(
                    edgeLabel = "上一章节：第一话",
                    variant = MangaVariant.EDGE,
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
