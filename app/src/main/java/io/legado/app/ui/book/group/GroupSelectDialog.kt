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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookGroup
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.components.toolListArrangement
import kotlinx.coroutines.flow.conflate

/**
 * 落文 · 书籍分组选择弹窗（Compose 自绘壳）。
 *
 * 保留旧构造口径 [GroupSelectDialog] (groupId, requestCode) 与 [CallBack] 回调契约，
 * 宿主 [BookInfoActivity] / [BookshelfManageActivity] 接入方式不变。
 * 旧 XML 布局 / ViewBinding / 旧 Adapter / 拖拽 ItemTouchHelper 编排拆除。
 * 缺口登记：条目拖拽排序手势本批未接回 Compose，见修复报告 §六 G-GroupDrag。
 */
class GroupSelectDialog() : DialogFragment() {

    constructor(groupId: Long, requestCode: Int = -1) : this() {
        arguments = Bundle().apply {
            putLong("groupId", groupId)
            putInt("requestCode", requestCode)
        }
    }

    private val viewModel: GroupViewModel by viewModels()
    private var requestCode: Int = -1
    private var groupId: Long = 0

    private val callBack get() = (activity as? CallBack)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        arguments?.let {
            groupId = it.getLong("groupId")
            requestCode = it.getInt("requestCode", -1)
        }
        return ComposeView(requireContext()).apply {
            setContent {
                var selectedMask by remember { mutableStateOf(groupId) }
                val groups by produceState<List<BookGroup>>(emptyList()) {
                    appDb.bookGroupDao.flowSelect().conflate().collect { value = it }
                }
                SelectContent(
                    groups = groups,
                    selectedMask = selectedMask,
                    onToggle = { group, checked ->
                        selectedMask = if (checked) {
                            selectedMask + group.groupId
                        } else {
                            selectedMask - group.groupId
                        }
                    },
                    onEdit = { group ->
                        GroupEditDialog(group).show(supportFragmentManager, "groupEdit")
                    },
                    onAdd = { GroupEditDialog().show(supportFragmentManager, "groupEdit") },
                    onCancel = { dismissAllowingStateLoss() },
                    onOk = {
                        groupId = selectedMask
                        callBack?.upGroup(requestCode, groupId)
                        dismissAllowingStateLoss()
                    },
                )
            }
        }
    }

    interface CallBack {
        fun upGroup(requestCode: Int, groupId: Long)
    }
}

@Composable
private fun SelectContent(
    groups: List<BookGroup>,
    selectedMask: Long,
    onToggle: (BookGroup, Boolean) -> Unit,
    onEdit: (BookGroup) -> Unit,
    onAdd: () -> Unit,
    onCancel: () -> Unit,
    onOk: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicText(
                text = androidx.compose.ui.res.stringResource(R.string.group_select),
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
            InkEmptyState(message = androidx.compose.ui.res.stringResource(R.string.group_select))
        } else {
            LazyColumn(
                verticalArrangement = toolListArrangement,
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(groups, key = { it.groupId }) { group ->
                    val checked = (selectedMask and group.groupId) > 0
                    ToolRow(
                        onClick = { onToggle(group, !checked) },
                        selected = checked,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.foundation.text.BasicText(
                                text = group.groupName,
                                style = TextStyle(
                                    color = ComponentTokens.textPrimary,
                                    fontSize = 15.sp,
                                    fontFamily = FontFamily.Serif,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            InkButton(
                                text = androidx.compose.ui.res.stringResource(R.string.edit),
                                variant = InkButtonVariant.GHOST,
                                onClick = { onEdit(group) },
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InkButton(
                text = androidx.compose.ui.res.stringResource(R.string.cancel),
                variant = InkButtonVariant.SECONDARY,
                onClick = onCancel,
            )
            androidx.compose.foundation.layout.Spacer(Modifier.padding(horizontal = 4.dp))
            InkButton(
                text = androidx.compose.ui.res.stringResource(R.string.ok),
                variant = InkButtonVariant.PRIMARY,
                onClick = onOk,
            )
        }
    }
}
