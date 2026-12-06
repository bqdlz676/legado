package io.legado.app.ui.autoTask

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import io.legado.app.data.entities.AutoTaskRule
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject

/**
 * 落文 · 自动任务导入弹窗（Compose 自绘壳）。
 *
 * 保留旧构造口径 [ImportAutoTaskDialog] (source, finishOnDismiss)，外部调用方不变。
 * 解析 / 比对 / 勾选落库归 [ImportAutoTaskViewModel]。
 * 兜底：解析失败 → 错误文案；空结果 → 空态；未勾选 → 导入按钮禁用。
 *
 * C2R4：单条 JSON 不再是只读预览；对齐旧 `CodeDialog(disableEdit = false)` 可编辑合并路径——
 * 行内编辑原始 JSON，保存时反序列化回实体并经 [ImportAutoTaskViewModel.updateTaskAt]
 * 校验后替换列表对应条目；解析 / 校验失败留在弹窗内给错误文案，不落库。
 */
class ImportAutoTaskDialog() : DialogFragment() {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("source", source)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    private val viewModel by viewModels<ImportAutoTaskViewModel>()
    private var finishOnDismiss: Boolean = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        finishOnDismiss = arguments?.getBoolean("finishOnDismiss") ?: false
        val source = arguments?.getString("source").orEmpty()
        if (source.isBlank()) {
            dismissAllowingStateLoss()
        } else {
            viewModel.importSource(source)
        }
        return ComposeView(requireContext()).apply {
            setContent {
                val state = viewModel.uiState.collectAsState().value
                // 可编辑 JSON 的目标条目下标；null 表示弹窗关闭。
                var jsonTarget by remember { mutableStateOf<Int?>(null) }
                ImportContent(
                    state = state,
                    onToggle = viewModel::toggle,
                    onToggleAll = viewModel::toggleAll,
                    onViewJson = { jsonTarget = it },
                    onImport = {
                        viewModel.importSelect {
                            dismissAllowingStateLoss()
                            if (finishOnDismiss) activity?.finish()
                        }
                    },
                    onDismiss = {
                        dismissAllowingStateLoss()
                        if (finishOnDismiss) activity?.finish()
                    },
                )
                jsonTarget?.let { index ->
                    state.tasks.getOrNull(index)?.let { task ->
                        JsonEditDialog(
                            initial = GSON.toJson(task),
                            error = state.error,
                            onSave = { code ->
                                val parsed = GSON.fromJsonObject<AutoTaskRule>(code).getOrNull()
                                if (parsed == null) {
                                    false
                                } else {
                                    viewModel.updateTaskAt(index, parsed) != null
                                }
                            },
                            onDismiss = { jsonTarget = null },
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun ImportContent(
        state: ImportAutoTaskState,
        onToggle: (Int) -> Unit,
        onToggleAll: () -> Unit,
        onViewJson: (Int) -> Unit,
        onImport: () -> Unit,
        onDismiss: () -> Unit,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.text.BasicText(
                    "导入自动任务",
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 17.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                    modifier = Modifier.weight(1f),
                )
                InkButton("关闭", onDismiss, variant = InkButtonVariant.GHOST)
            }

            when {
                state.loading -> Box(Modifier.height(120.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.foundation.text.BasicText(
                        "解析中…",
                        style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp),
                    )
                }

                state.error != null -> InkEmptyState(
                    message = state.error ?: "解析失败",
                    offline = true,
                    state = ComponentVisualState.OFFLINE,
                    actionLabel = "关闭",
                    onAction = onDismiss,
                    modifier = Modifier.fillMaxWidth(),
                )

                state.tasks.isEmpty() -> InkEmptyState(
                    message = "没有可导入的任务",
                    state = ComponentVisualState.EMPTY,
                    modifier = Modifier.fillMaxWidth(),
                )

                else -> LazyColumn(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(state.tasks) { index, task ->
                        val local = state.local.getOrNull(index)
                        val checked = state.selected.getOrNull(index) ?: false
                        val status = when {
                            local == null -> "新增"
                            !sameAutoTaskForImport(task, local) -> "更新"
                            else -> "已存在"
                        }
                        ToolRow(onClick = { onToggle(index) }, selected = checked) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    androidx.compose.foundation.text.BasicText(
                                        task.name.ifBlank { task.id },
                                        style = TextStyle(
                                            color = ComponentTokens.textPrimary,
                                            fontSize = 15.sp,
                                            fontFamily = FontFamily.Serif,
                                        ),
                                    )
                                    androidx.compose.foundation.text.BasicText(
                                        status,
                                        style = TextStyle(
                                            color = ComponentTokens.stoneBlue,
                                            fontSize = 12.sp,
                                        ),
                                    )
                                }
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { onViewJson(index) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
                                    androidx.compose.foundation.text.BasicText(
                                        "编辑",
                                        style = TextStyle(
                                            color = ComponentTokens.textSecondary,
                                            fontSize = 13.sp,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                InkButton(
                    if (state.isSelectAll) "取消全选" else "全选",
                    onToggleAll,
                    variant = InkButtonVariant.GHOST,
                )
                Spacer(Modifier.width(8.dp))
                InkButton("取消", onDismiss, variant = InkButtonVariant.GHOST)
                Spacer(Modifier.width(8.dp))
                InkButton(
                    "导入（${state.selectCount}）",
                    onImport,
                    variant = InkButtonVariant.PRIMARY,
                    enabled = state.selectCount > 0,
                    state = if (state.selectCount > 0) ComponentVisualState.DEFAULT else ComponentVisualState.DISABLED,
                )
            }
        }
    }

    /**
     * 单条 JSON 编辑器：对齐旧 `CodeDialog(disableEdit = false)` 的可编辑合并口径——
     * 草稿在弹窗内就地修改，保存成功才回写列表；失败保留草稿并展示错误文案。
     */
    @Composable
    private fun JsonEditDialog(
        initial: String,
        error: String?,
        onSave: (code: String) -> Boolean,
        onDismiss: () -> Unit,
    ) {
        var draft by remember { mutableStateOf(initial) }
        var draftError by remember { mutableStateOf<String?>(null) }
        androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
            Column(
                Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.text.BasicText(
                        "编辑 JSON",
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 16.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    InkButton("关闭", onDismiss, variant = InkButtonVariant.GHOST)
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it; draftError = null },
                    textStyle = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                        lineHeight = 18.sp,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(ComponentTokens.textAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 200.dp)
                        .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                        .padding(12.dp),
                )
                val message = draftError ?: error
                if (!message.isNullOrBlank()) {
                    androidx.compose.foundation.text.BasicText(
                        message,
                        style = TextStyle(color = ComponentTokens.textAccent, fontSize = 12.sp),
                    )
                }
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    InkButton("取消", onDismiss, variant = InkButtonVariant.GHOST)
                    Spacer(Modifier.width(8.dp))
                    InkButton(
                        "保存",
                        {
                            if (onSave(draft)) onDismiss()
                            else draftError = requireContext().getString(io.legado.app.R.string.wrong_format)
                        },
                        variant = InkButtonVariant.PRIMARY,
                    )
                }
            }
        }
    }
}
