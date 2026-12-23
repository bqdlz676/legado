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
import io.legado.app.ui.components.list.ChoiceKind
import io.legado.app.ui.components.list.ChoiceRow
import io.legado.app.ui.components.list.ChipRow
import io.legado.app.ui.components.list.InfoAction
import io.legado.app.ui.components.list.InfoLeading
import io.legado.app.ui.components.list.InfoRow
import io.legado.app.ui.components.list.PlainTextRow
import io.legado.app.ui.components.list.PlainTrailing
import io.legado.app.ui.components.list.RssArticleRow
import io.legado.app.ui.components.list.RssArticleVariant
import io.legado.app.ui.components.list.TextCard
import org.junit.Rule
import org.junit.Test

/**
 * 列表项族快照 · PartA：单行文本 / 可选态 / 芯片 / 图文行 / 文本卡 / RSS 文章。
 * 全部喂离线夹具文案，不起 ViewModel / 网络 / 路由；封面与图标画笔留空，画占位底衬兜底。
 */
class ListItemsSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    @Test
    fun plainTextRow() {
        paparazzi.snapshot {
            Frame {
                PlainTextRow(label = "洛神赋 · 卷一")
            }
        }
    }

    @Test
    fun plainTextRowTrailing() {
        paparazzi.snapshot {
            Frame {
                PlainTextRow(
                    label = "兰亭集序 · 副本",
                    trailing = PlainTrailing.DELETE,
                )
            }
        }
    }

    @Test
    fun choiceRowCheckbox() {
        paparazzi.snapshot {
            Frame {
                ChoiceRow(
                    label = "收录到书架",
                    kind = ChoiceKind.CHECKBOX,
                    checked = false,
                )
            }
        }
    }

    /** 可选态族补选中态帧：复选点亮。 */
    @Test
    fun choiceRowChecked() {
        paparazzi.snapshot {
            Frame {
                ChoiceRow(
                    label = "收录到书架",
                    kind = ChoiceKind.CHECKBOX,
                    checked = true,
                )
            }
        }
    }

    @Test
    fun choiceRowSwitch() {
        paparazzi.snapshot {
            Frame {
                ChoiceRow(
                    label = "启用目录规则",
                    kind = ChoiceKind.SWITCH,
                    checked = true,
                )
            }
        }
    }

    @Test
    fun choiceRowSpinner() {
        paparazzi.snapshot {
            Frame {
                ChoiceRow(
                    label = "书籍类型",
                    kind = ChoiceKind.SPINNER,
                    options = listOf("小说", "散文"),
                    selectedIndex = 0,
                )
            }
        }
    }

    @Test
    fun chipRow() {
        paparazzi.snapshot {
            Frame {
                ChipRow(label = "历史目录")
            }
        }
    }

    @Test
    fun infoRowBookResult() {
        paparazzi.snapshot {
            Frame {
                InfoRow(
                    title = "滕王阁序",
                    subtitle = "王勃",
                    badges = listOf("骈文", "古典"),
                    lines = listOf("末章：归去来兮辞", "Introduce 一段内容简介兜底"),
                    leading = InfoLeading.COVER,
                    actions = setOf(InfoAction.EDIT, InfoAction.MORE),
                )
            }
        }
    }

    @Test
    fun infoRowRule() {
        paparazzi.snapshot {
            Frame {
                InfoRow(
                    title = "章节名匹配规则",
                    lines = listOf("示例：第\\d+章"),
                    leading = InfoLeading.CHECKBOX,
                    checked = true,
                    actions = setOf(InfoAction.EDIT, InfoAction.DELETE),
                )
            }
        }
    }

    @Test
    fun textCardBookmark() {
        paparazzi.snapshot {
            Frame {
                TextCard(
                    title = "第三章 · 兰亭宴集",
                    lines = listOf("王羲之集", "此地有崇山峻岭"),
                )
            }
        }
    }

    @Test
    fun textCardHighlight() {
        paparazzi.snapshot {
            Frame {
                TextCard(
                    title = "第二章 · 曲水流觞",
                    lines = listOf("王羲之集", "引以为流觞曲水"),
                    accentBar = io.legado.app.ui.components.ComponentTokens.brandGold,
                )
            }
        }
    }

    @Test
    fun rssArticleSideImage() {
        paparazzi.snapshot {
            Frame {
                RssArticleRow(
                    title = "西京赋 · 节选导读",
                    pubDate = "2026-12-13",
                    variant = RssArticleVariant.SIDE_IMAGE,
                )
            }
        }
    }

    @Test
    fun rssArticleTopImage() {
        paparazzi.snapshot {
            Frame {
                RssArticleRow(
                    title = "两都赋 · 长安洛阳对照",
                    pubDate = "2026-12-12",
                    variant = RssArticleVariant.TOP_IMAGE_COMPACT,
                )
            }
        }
    }

    @Test
    fun rssArticleCardTopImage() {
        paparazzi.snapshot {
            Frame {
                RssArticleRow(
                    title = "景福殿赋 · 宫室营建",
                    pubDate = "2026-12-11",
                    variant = RssArticleVariant.CARD_TOP_IMAGE,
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
