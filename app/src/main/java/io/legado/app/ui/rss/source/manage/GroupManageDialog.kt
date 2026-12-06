package io.legado.app.ui.rss.source.manage

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.components.ToolTextField
import io.legado.app.ui.components.toolListArrangement
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn

/**
 * 落文 · 订阅源分组管理弹窗（Compose 自绘壳）。
 *
 * 旧 XML 布局 `dialog_recycler_view` / ViewBinding / 旧 RecyclerView Adapter / 拖拽
 * ItemTouchHelper 编排拆除；分组数据流归 DAO `flowGroups`，分组增改删落库归
 * [RssSourceViewModel]。类名与 `activityViewModels` 注入口径保留，外部调用方不变。
 * 兜底：分组名为空不落库；空分组列表给空态；未接回条目拖拽排序手势（本弹窗旧版亦无拖拽）。
 */
class GroupManageDialog : DialogFragment() {

    private val viewModel: RssSourceViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                val groups by produceState<List<String>>(emptyList()) {
                    appDb.rssSourceDao.flowGroups()
                        .catch {
                            AppLog.put("订阅源分组管理界面获取分组数据失败\n${it.localizedMessage}", it)
                        }
                        .flowOn(IO)
                        .conflate()
                        .collect { value = it }
                }
                var editorTarget by remember { mutableStateOf<String?>(null) }
                var editorDraft by remember { mutableStateOf("") }

                ManageContent(
                    groups = groups,
                    onAdd = {
                        editorTarget = ""
                        editorDraft = ""
                    },
                    onEdit = { group ->
                        editorTarget = group
                        editorDraft = group
                    },
                    onDelete = { group ->
                        viewModel.delGroup(group)
                    },
                    onClose = { dismissAllowingStateLoss() },
                )

                editorTarget?.let { target ->
                    GroupEditorDialog(
                        target = target,
                        draft = editorDraft,
                        onDraftChange = { editorDraft = it },
                        onCancel = { editorTarget = null },
                        onSave = { name ->
                            when {
                                target.isEmpty() -> viewModel.addGroup(name)
                                else -> viewModel.upGroup(target, name)
                            }
                            editorTarget = null
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ManageContent(
    groups: List<String>,
    onAdd: () -> Unit,
    onEdit: (String) -> Unit,
    onDelete: (String) -> Unit,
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
                text = stringResource(R.string.group_manage),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier.weight(1f),
            )
            InkButton(
                text = stringResource(R.string.add_group),
                variant = InkButtonVariant.SECONDARY,
                onClick = onAdd,
            )
        }

        if (groups.isEmpty()) {
            InkEmptyState(message = stringResource(R.string.group_manage))
        } else {
            LazyColumn(
                verticalArrangement = toolListArrangement,
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(groups, key = { it }) { group ->
                    ToolRow(onClick = { onEdit(group) }) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.foundation.text.BasicText(
                                text = group,
                                style = TextStyle(
                                    color = ComponentTokens.textPrimary,
                                    fontSize = 15.sp,
                                    fontFamily = FontFamily.Serif,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            InkButton(
                                text = stringResource(R.string.group_edit),
                                variant = InkButtonVariant.GHOST,
                                onClick = { onEdit(group) },
                            )
                            Spacer(Modifier.width(8.dp))
                            InkButton(
                                text = stringResource(R.string.delete),
                                variant = InkButtonVariant.GHOST,
                                onClick = { onDelete(group) },
                            )
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            InkButton(
                text = stringResource(R.string.ok),
                variant = InkButtonVariant.PRIMARY,
                onClick = onClose,
            )
        }
    }
}

@Composable
private fun GroupEditorDialog(
    target: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: (String) -> Unit,
) {
    val context = LocalContext.current
    androidx.compose.ui.window.Dialog(onDismissRequest = onCancel) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            androidx.compose.foundation.text.BasicText(
                text = stringResource(if (target.isEmpty()) R.string.add_group else R.string.group_edit),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 16.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            ToolTextField(
                label = stringResource(R.string.group_name),
                value = draft,
                onChange = onDraftChange,
            )
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                InkButton(
                    text = stringResource(R.string.cancel),
                    variant = InkButtonVariant.SECONDARY,
                    onClick = onCancel,
                )
                Spacer(Modifier.width(8.dp))
                InkButton(
                    text = stringResource(R.string.ok),
                    variant = InkButtonVariant.PRIMARY,
                    onClick = {
                        val name = draft.trim()
                        if (name.isBlank()) {
                            context.toastOnUi("分组名称不能为空")
                            return@InkButton
                        }
                        onSave(name)
                    },
                )
            }
        }
    }
}
