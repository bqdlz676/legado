package io.legado.app.ui.book.group

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookGroup
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.components.toolListArrangement
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn

/**
 * 落文 · 书籍分组管理弹窗（Compose 自绘壳）。
 *
 * 旧 XML 布局 / ViewBinding / 旧 RecyclerView Adapter / 拖拽 ItemTouchHelper 编排拆除；
 * 分组数据流归 DAO flowAll，启停与落库归 [GroupViewModel]。
 * 缺口登记：条目拖拽排序手势本批未接回 Compose（旧 ItemTouchHelper swap + order 回写），
 * 见修复报告 §六 G-GroupDrag。
 */
class GroupManageDialog : DialogFragment() {

    private val viewModel: GroupViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                val groups by produceState<List<BookGroup>>(emptyList()) {
                    appDb.bookGroupDao.flowAll()
                        .catch { AppLog.put("书籍分组管理界面获取分组数据失败\n${it.localizedMessage}", it) }
                        .flowOn(IO)
                        .conflate()
                        .collect { value = it }
                }
                ManageContent(
                    groups = groups,
                    onAdd = ::openAdd,
                    onEdit = { group ->
                        GroupEditDialog(group).show(supportFragmentManager, "groupEdit")
                    },
                    onToggleShow = { group, show ->
                        viewModel.upGroup(group.copy(show = show))
                    },
                    onClose = { dismissAllowingStateLoss() },
                )
            }
        }
    }

    private fun openAdd() {
        if (appDb.bookGroupDao.canAddGroup) {
            GroupEditDialog().show(supportFragmentManager, "groupEdit")
        } else {
            toastOnUi("分组已达上限(63个)")
        }
    }
}

@Composable
private fun ManageContent(
    groups: List<BookGroup>,
    onAdd: () -> Unit,
    onEdit: (BookGroup) -> Unit,
    onToggleShow: (BookGroup, Boolean) -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicText(
                text = androidx.compose.ui.res.stringResource(R.string.group_manage),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier.weight(1f),
            )
            InkButton(
                text = androidx.compose.ui.res.stringResource(R.string.add_group),
                variant = InkButtonVariant.SECONDARY,
                onClick = onAdd,
            )
        }

        if (groups.isEmpty()) {
            InkEmptyState(message = androidx.compose.ui.res.stringResource(R.string.group_manage))
        } else {
            LazyColumn(
                verticalArrangement = toolListArrangement,
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(groups, key = { it.groupId }) { group ->
                    ToolRow(onClick = { onEdit(group) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.foundation.text.BasicText(
                                text = group.getManageName(androidx.compose.ui.platform.LocalContext.current),
                                style = TextStyle(
                                    color = ComponentTokens.textPrimary,
                                    fontSize = 15.sp,
                                    fontFamily = FontFamily.Serif,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            io.legado.app.ui.components.InkSwitch(
                                checked = group.show,
                                onToggle = { onToggleShow(group, it) },
                            )
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            InkButton(
                text = androidx.compose.ui.res.stringResource(R.string.ok),
                variant = InkButtonVariant.PRIMARY,
                onClick = onClose,
            )
        }
    }
}
