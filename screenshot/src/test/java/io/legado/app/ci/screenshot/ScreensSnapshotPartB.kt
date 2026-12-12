package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.ui.codex.InkCodexScreen
import io.legado.app.ui.main.explore.ExploreLoadState
import io.legado.app.ui.main.explore.InkExploreScreen
import io.legado.app.ui.map.replay.ReplayScreenHost
import io.legado.app.ui.map.sandbox.TerrainElevation
import io.legado.app.ui.replace.ReplaceRuleListState
import io.legado.app.ui.replace.ReplaceRuleScreen
import io.legado.app.ui.replace.edit.ReplaceEditScreen
import io.legado.app.ui.replace.edit.ReplaceEditState
import io.legado.app.ui.rss.favorites.RssFavoritesScreen
import io.legado.app.ui.rss.source.debug.RssSourceDebugScreen
import org.junit.Rule
import org.junit.Test

/**
 * 整屏快照帧 · B 组（发现 / 回放壳 / 替换 / 收藏 / RSS 调试 / 器谱）。
 *
 * 出帧口径与 [BookshelfSnapshotTest] 一致：只灌展示模型与空回调，不起数据库订阅、
 * 不跳转页面、不触平台服务；参数名 / 类型 / 必填逐项对齐主源签名。
 */
class ScreensSnapshotPartB {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 发现页 · 首帧骨架加载态（骨架灰块 + 暖金光带相位，未到内容数据）。 */
    @Test
    fun exploreLoading() {
        paparazzi.snapshot {
            InkExploreScreen(state = ExploreLoadState.Loading)
        }
    }

    /** 3D 战役回放壳 · 平面高程兜底（注入 Flat，不在截图期解码 DEM 资产）。 */
    @Test
    fun replayHostFlatTerrain() {
        paparazzi.snapshot {
            ReplayScreenHost(elevation = TerrainElevation.Flat)
        }
    }

    /** 替换规则页 · 空规则集兜底态。 */
    @Test
    fun replaceRuleEmpty() {
        paparazzi.snapshot {
            ReplaceRuleScreen(
                state = ReplaceRuleListState(loading = false, rules = emptyList()),
                onBack = {},
                onQueryChange = {},
                onFilter = {},
                onToggleSelect = {},
                onSelectAll = {},
                onRevert = {},
                onToggleEnabled = { _, _ -> },
                onEdit = {},
                onRequestDelete = {},
                onDismissConfirm = {},
                onExecuteDelete = {},
                onDeleteSelection = {},
                onEnableSelection = {},
                onDisableSelection = {},
                onAddGroupSelection = {},
                onRemoveGroupSelection = {},
                onTopSelection = {},
                onBottomSelection = {},
                onShareSelection = {},
                onExportSelection = {},
                onTop = {},
                onBottom = {},
                onMove = { _, _ -> },
                onAdd = {},
                onImportLocal = {},
                onOpenImportOnline = {},
                onCloseImportUrl = {},
                onImportOnline = {},
                onImportQr = {},
                onOpenGroupManage = {},
                onCloseGroupManage = {},
                onGroupAdd = {},
                onGroupRename = { _, _ -> },
                onGroupDelete = {},
                onToggleManual = {},
                onHelp = {},
                onRetry = {},
                onDismissHelp = {},
            )
        }
    }

    /** 替换规则编辑页 · 已填草稿态（匹配 / 替换文本就位，未保存退出确认未弹）。 */
    @Test
    fun replaceEditDraft() {
        paparazzi.snapshot {
            ReplaceEditScreen(
                state = ReplaceEditState(
                    rule = ReplaceRule(name = "标题", pattern = "旧文", replacement = "新文"),
                ),
                onBack = {},
                onPatch = {},
                onPreviewInput = {},
                onSave = {},
                onCopy = {},
                onPaste = {},
                onFullEdit = {},
                onHelp = {},
                onRequestExit = {},
                onDismissConfirmExit = {},
                onConfirmExit = {},
                onDismissHelp = {},
            )
        }
    }

    /** 收藏夹页 · 空条目兜底态（分组与条目均空，空态文案不崩屏）。 */
    @Test
    fun rssFavoritesEmpty() {
        paparazzi.snapshot {
            RssFavoritesScreen(
                title = "收藏夹",
                groups = emptyList(),
                currentGroup = "",
                stars = emptyList(),
                deleteGroupLabel = "删除分组",
                deleteAllLabel = "清空收藏",
                onBack = {},
                onGroupSelect = {},
                onRead = {},
                onDelete = {},
                onDeleteGroup = {},
                onDeleteAll = {},
            )
        }
    }

    /** RSS 源调试页 · 无日志空态（非加载中、无调试日志，落空态文案）。 */
    @Test
    fun rssSourceDebugEmpty() {
        paparazzi.snapshot {
            RssSourceDebugScreen(
                title = "RSS 源调试",
                query = "",
                onQueryChange = {},
                helpOpen = false,
                logs = emptyList(),
                loading = false,
                sortLabel = "默认排序",
                onSubmit = {},
                onMy = {},
                onSystem = {},
                onSortClick = {},
                onSortLongClick = {},
                onContent = {},
                onShowListSrc = {},
                onShowContentSrc = {},
                onBack = {},
            )
        }
    }

    /** 器谱页 · 首帧扫描态（目录条目尚未回填，进度骨架就位）。 */
    @Test
    fun codexScanning() {
        paparazzi.snapshot {
            InkCodexScreen(onBack = {})
        }
    }
}
