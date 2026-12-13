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
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkToast
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolActionButton
import io.legado.app.ui.components.ToastMessage
import io.legado.app.ui.components.list.ChipRow
import io.legado.app.ui.components.viewlayer.ActionGridItem
import io.legado.app.ui.components.viewlayer.DynamicSlotState
import io.legado.app.ui.components.viewlayer.InkActionGrid
import io.legado.app.ui.components.viewlayer.InkDynamicSlot
import io.legado.app.ui.components.viewlayer.InkFastScroller
import io.legado.app.ui.components.viewlayer.InkIntroParagraph
import io.legado.app.ui.components.viewlayer.InkKeyboardToolRow
import io.legado.app.ui.components.viewlayer.InkLoadMoreFooter
import io.legado.app.ui.components.viewlayer.InkSeekRow
import io.legado.app.ui.components.viewlayer.InkSelectActionBar
import io.legado.app.ui.components.viewlayer.InkTabRow
import io.legado.app.ui.components.viewlayer.InkTitleBar
import io.legado.app.ui.components.viewlayer.KeyboardAction
import io.legado.app.ui.components.viewlayer.LoadMoreState
import io.legado.app.ui.config.settings.ColorSwatchBlock
import io.legado.app.ui.config.settings.GroupHeader
import io.legado.app.ui.config.settings.InkSearchField
import io.legado.app.ui.config.settings.RowTitleBlock
import io.legado.app.ui.config.settings.SettingRowShell
import io.legado.app.ui.main.shell.ShellBadgeText
import org.junit.Rule
import org.junit.Test

/**
 * 视图层快照 · PartA：控件 / 栏位 / 动态槽 + 替换到既有组件的旧件。
 * 离线夹具文案，不起 ViewModel / 网络 / 路由；替换件帧指向既有 Compose 组件，
 * 旧 XML 宿主尚未切换，帧只锁新侧形态。
 */
class ViewLayerSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    // ── 重写件：滑杆族（view_detail_seek_bar / view_preference_seekbar / popup_seek_bar） ──

    @Test
    fun seekRowDetail() {
        paparazzi.snapshot {
            Frame {
                InkSeekRow(title = "字号", value = 12, min = 0, max = 30, onValueChange = {})
            }
        }
    }

    @Test
    fun seekRowSpeed() {
        paparazzi.snapshot {
            Frame {
                InkSeekRow(
                    title = "语速",
                    value = 8,
                    min = 1,
                    max = 20,
                    step = 1,
                    valueLabel = "0.8x",
                    onValueChange = {},
                )
            }
        }
    }

    // ── 重写件：列表脚 / 页签 / 简介 ──

    @Test
    fun loadMoreFooterLoading() {
        paparazzi.snapshot {
            Frame { InkLoadMoreFooter(state = LoadMoreState.LOADING) }
        }
    }

    @Test
    fun loadMoreFooterText() {
        paparazzi.snapshot {
            Frame { InkLoadMoreFooter(state = LoadMoreState.TEXT, text = "上拉加载更多") }
        }
    }

    @Test
    fun tabRow() {
        paparazzi.snapshot {
            Frame {
                InkTabRow(
                    tabs = listOf("目录", "书签", "高亮"),
                    selectedIndex = 0,
                    onSelect = {},
                )
            }
        }
    }

    @Test
    fun introParagraph() {
        paparazzi.snapshot {
            Frame {
                InkIntroParagraph(text = "洛神赋 · 余从京域，言归东藩。背伊阙，越轘辕，经通谷，陵景山。")
            }
        }
    }

    // ── 重写件：动作弹窗 / 工具条 ──

    @Test
    fun actionGrid() {
        paparazzi.snapshot {
            Frame {
                InkActionGrid(
                    items = listOf(
                        ActionGridItem("加入书架"),
                        ActionGridItem("更换来源"),
                        ActionGridItem("删除", danger = true),
                    ),
                    onItem = {},
                )
            }
        }
    }

    @Test
    fun keyboardToolRow() {
        paparazzi.snapshot {
            Frame {
                InkKeyboardToolRow(
                    actions = listOf(KeyboardAction("复制"), KeyboardAction("粘贴"), KeyboardAction("查找")),
                    onAction = {},
                )
            }
        }
    }

    // ── 重写件：顶栏 / 选择条 / 快速滚动条 ──

    @Test
    fun titleBarLight() {
        paparazzi.snapshot {
            Frame {
                InkTitleBar(title = "发现", onBack = {}, actions = listOf(ToolAction("搜索", {})))
            }
        }
    }

    @Test
    fun titleBarDark() {
        paparazzi.snapshot {
            Frame { InkTitleBar(title = "播放器", onBack = {}, dark = true) }
        }
    }

    @Test
    fun selectActionBar() {
        paparazzi.snapshot {
            Frame {
                InkSelectActionBar(
                    allChecked = false,
                    primaryLabel = "加入书架",
                    onCheckAll = {},
                    onRevert = {},
                    onPrimary = {},
                )
            }
        }
    }

    @Test
    fun fastScroller() {
        paparazzi.snapshot {
            Box(Modifier.fillMaxSize().padding(20.dp)) {
                InkFastScroller(progress = 0.35f, visible = true, sectionLabel = "曹")
            }
        }
    }

    // ── 重写件：动态槽（view_dynamic；错误 / 加载分别对应 view_error / view_loading） ──

    @Test
    fun dynamicSlotError() {
        paparazzi.snapshot {
            Frame {
                InkDynamicSlot(
                    state = DynamicSlotState.ERROR,
                    message = "内容暂时取不到",
                    onRetry = {},
                )
            }
        }
    }

    @Test
    fun dynamicSlotLoading() {
        paparazzi.snapshot {
            Frame {
                InkDynamicSlot(state = DynamicSlotState.LOADING, message = "加载中", onRetry = {})
            }
        }
    }

    // ── 替换件：既有组件承接 ──

    @Test
    fun actionButtonReplacement() {
        paparazzi.snapshot {
            Frame { ToolActionButton(ToolAction("菜单", {})) }
        }
    }

    @Test
    fun searchFieldReplacement() {
        paparazzi.snapshot {
            Frame { InkSearchField(query = "", onQueryChange = {}, hint = "搜索") }
        }
    }

    @Test
    fun preferenceRowReplacement() {
        paparazzi.snapshot {
            Frame {
                SettingRowShell(onClick = {}, enabled = true) {
                    RowTitleBlock(title = "排版设置", summary = "字体 / 行距 / 页边距")
                }
            }
        }
    }

    @Test
    fun preferenceCategoryReplacement() {
        paparazzi.snapshot {
            Frame { GroupHeader(text = "典籍") }
        }
    }

    @Test
    fun preferenceIconReplacement() {
        paparazzi.snapshot {
            Frame { ColorSwatchBlock(color = 0xFF8B6914.toInt()) }
        }
    }

    @Test
    fun toastReplacement() {
        paparazzi.snapshot {
            Frame {
                InkToast(
                    ToastMessage.success(id = 1L, text = "已加入书架"),
                )
            }
        }
    }

    @Test
    fun videoDialogItemReplacement() {
        paparazzi.snapshot {
            Frame { ChipRow(label = "1.0x", onClick = {}) }
        }
    }

    @Test
    fun navigationBadgeReplacement() {
        paparazzi.snapshot {
            Frame {
                androidx.compose.foundation.text.BasicText(
                    text = ShellBadgeText.of(100),
                    style = androidx.compose.ui.text.TextStyle(
                        // 角标反白字对齐生产 BadgeDot 字色 ComponentTokens.bgPage，弃用旧静态纸色 token
                        color = ComponentTokens.bgPage,
                        fontSize = 12.sp,
                    ),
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
