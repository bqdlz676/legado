package io.legado.app.ui.book.source.manage

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 落文 · 书源管理「多选批量 + 检查配置」接线契约（源码级纯 JVM 单测）。
 *
 * 口径：不构造 Application / Room / Compose 帧，只回读屏与半屏源码文本，逐条断言
 * 委派回调已接到真实点击入口、按钮文案 R.string 与生产源逐字一致；防止批量动作 /
 * 校验配置在后续重构里回退成「只留接口声明、画面没有入口」。
 *
 * 接线落点（BASE 00569fea 实测）：
 * - 多选底栏：全选 [callbacks::onSelectAll]、删除 [callbacks::onDeleteSelection]；
 * - 批量半屏：启用 / 禁用 / 反选 / 发现启用 / 发现禁用 / 加入分组 / 移出分组 / 勾选区间；
 * - 检查链路：状态筛选 chips、开始校验、校验配置、停止校验横幅。
 *
 * 为什么回读源码而不是出帧：本契约只锁「回调名 + 按钮文案」是否存在，不需要皮肤 /
 * Application 环境；与 [BookSourceViewModelGroupContractTest] 同一套源码级口径。
 */
class SourceManageSelectionCheckContractTest {

    private val screen = readProjectFile("src/main/java/io/legado/app/ui/book/source/manage/SourceManageScreen.kt")
    private val sheets = readProjectFile("src/main/java/io/legado/app/ui/book/source/manage/SourceManageSheets.kt")

    @Test
    fun `selection bar exposes select all and delete and hides on empty selection`() {
        // 底栏全选：回调与全选文案逐条挂到 InkButton。
        assertTrue("selection bar must wire onSelectAll", screen.contains("callbacks::onSelectAll"))
        assertTrue("selection bar uses select_all label", screen.contains("R.string.select_all"))
        // 底栏删除：回调与删除文案逐条挂到 InkButton。
        assertTrue("selection bar must wire onDeleteSelection", screen.contains("callbacks::onDeleteSelection"))
        assertTrue("selection bar uses delete label", screen.contains("R.string.delete"))
        // 零选中兜底：浮条只在 inSelectionMode（selected 非空）时组合，不留空白条。
        assertTrue(
            "selection bar must be guarded by inSelectionMode",
            screen.contains("if (state.inSelectionMode)")
        )
    }

    @Test
    fun `selection actions sheet wires batch enable disable revert and explore`() {
        assertTrue(sheets.contains("callbacks.onEnableSelection()"))
        assertTrue(sheets.contains("R.string.enable_selection"))
        assertTrue(sheets.contains("callbacks.onDisableSelection()"))
        assertTrue(sheets.contains("R.string.disable_selection"))
        assertTrue(sheets.contains("callbacks.onRevertSelection()"))
        assertTrue(sheets.contains("R.string.revert_selection"))
        assertTrue(sheets.contains("callbacks.onEnableSelectExplore()"))
        assertTrue(sheets.contains("R.string.enable_explore"))
        assertTrue(sheets.contains("callbacks.onDisableSelectExplore()"))
        assertTrue(sheets.contains("R.string.disable_explore"))
    }

    @Test
    fun `group add and remove sheets wire selection group callbacks`() {
        // 加入分组：分组输入 Sheet confirm 回传当前选中与分组名。
        assertTrue(sheets.contains("callbacks.onAddToGroups(sheet.selection, name)"))
        assertTrue(sheets.contains("R.string.source_add_group_title"))
        assertTrue(sheets.contains("R.string.add_group"))
        // 移出分组：同上，落到移出分组输入 Sheet。
        assertTrue(sheets.contains("callbacks.onRemoveFromGroups(sheet.selection, name)"))
        assertTrue(sheets.contains("R.string.source_remove_group_title"))
        assertTrue(sheets.contains("R.string.remove_group"))
    }

    @Test
    fun `checked interval selection entry is wired`() {
        assertTrue(sheets.contains("callbacks.onSelectCheckedInterval()"))
        assertTrue(sheets.contains("R.string.check_selected_interval"))
    }

    @Test
    fun `check status filter check start config and stop entries are wired`() {
        // 校验状态筛选：chips 回写筛选项下标。
        assertTrue(screen.contains("callbacks::onSetCheckStatusFilter"))
        // 开始校验：校验 Sheet 按钮把关键字交给宿主动作。
        assertTrue(sheets.contains("actions.onCheckSource(keyword.ifBlank { CheckSource.keyword })"))
        assertTrue(sheets.contains("R.string.check_select_source"))
        // 校验配置入口：校验 Sheet 次级按钮打开配置弹窗。
        assertTrue(sheets.contains("actions::onShowCheckConfig"))
        assertTrue(sheets.contains("R.string.check_source_config"))
        // 停止校验：进行中横幅的取消按钮挂停止动作。
        assertTrue(screen.contains("actions::onStopCheck"))
        assertTrue(screen.contains("R.string.cancel"))
    }

    private fun readProjectFile(pathInApp: String): String =
        sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?.readText()
            .orEmpty()
}
