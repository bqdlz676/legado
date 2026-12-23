package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.ui.book.manage.BookshelfManageScreen
import io.legado.app.ui.components.SelectionAction
import io.legado.app.ui.components.SelectionState
import io.legado.app.ui.components.ToolAction
import org.junit.Rule
import org.junit.Test

/**
 * 整屏快照帧 · C 组（书架批量管理）。
 *
 * 出帧口径与 [BookshelfSnapshotTest] 一致：只灌展示模型与空回调，不起数据库订阅、
 * 不跳转页面、不触平台服务；参数名 / 类型 / 必填逐项对齐主源签名。帧文件名由
 * Paparazzi 按 包名_类名_方法名 生成。
 */
class ScreensSnapshotPartC {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /**
     * 书架批量管理：三册种子书 + 两个分组，空选择态；标题 / 作者 / 分组名取《左传》
     * 古典篇目，仅出帧用，不代表真实书库数据。
     */
    @Test
    fun bookshelfManageContent() {
        val books = listOf(
            Book(
                bookUrl = "r37://luoshenfu",
                name = "洛神赋",
                author = "曹植",
                originName = "建安集",
                origin = "r37-local",
                group = 1L,
            ),
            Book(
                bookUrl = "r37://lanting",
                name = "兰亭集序",
                author = "王羲之",
                originName = "兰亭序",
                origin = "r37-local",
                group = 1L,
            ),
            Book(
                bookUrl = "r37://taohuayuan",
                name = "桃花源记",
                author = "陶渊明",
                originName = "陶集",
                origin = "r37-local",
                group = 2L,
            ),
        )
        val groups = listOf(
            BookGroup(groupId = 1L, groupName = "经史"),
            BookGroup(groupId = 2L, groupName = "别集"),
        )
        val selection = SelectionState<Book>(keyOf = { it.bookUrl })

        paparazzi.snapshot {
            BookshelfManageScreen(
                title = "书架管理",
                books = books,
                groups = groups,
                currentGroupId = 1L,
                selection = selection,
                query = "",
                onQueryChange = {},
                clickTitleOpensInfo = false,
                topActions = listOf(ToolAction(label = "新建分组", onClick = {})),
                onBack = {},
                onToggleSelect = {},
                onOpenBook = {},
                onDeleteBook = {},
                onEditGroup = {},
                onSwitchGroup = {},
                mainSelectionAction = SelectionAction(id = 1, label = "删除", danger = true, onClick = {}),
                selectionActions = listOf(SelectionAction(id = 2, label = "分组", onClick = {})),
                manualSort = false,
                onReorder = {},
            )
        }
    }
}
