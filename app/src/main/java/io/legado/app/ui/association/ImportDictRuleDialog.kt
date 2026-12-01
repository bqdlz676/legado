package io.legado.app.ui.association

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.data.entities.DictRule
import io.legado.app.ui.widget.dialog.CodeDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.showDialogFragment

/**
 * 落文 · 词典规则导入弹窗（Compose 自绘壳，C5 重写）。
 *
 * 保留旧构造口径 [ImportDictRuleDialog] (source, finishOnDismiss) 与 [CodeDialog.Callback]；
 * 解析 / 本地比对 / 勾选落库归 [ImportDictRuleViewModel]，视图层只做编排与回调上抛。
 * 兜底：解析失败 → 离线错误档；空结果 → 空态；未勾选 → 导入按钮禁用；字段缺失名回落「未命名条目」。
 */
class ImportDictRuleDialog() : DialogFragment(), CodeDialog.Callback {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("source", source)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    private val viewModel by viewModels<ImportDictRuleViewModel>()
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
                val error by rememberLiveDataState(viewModel.errorLiveData, "")
                val success by rememberLiveDataState(viewModel.successLiveData, -1)
                var tick by remember { mutableIntStateOf(0) }
                var importing by remember { mutableStateOf(false) }
                LaunchedEffect(success, error) { tick++ }

                val rows = remember(tick) {
                    viewModel.allSources.indices.map { index ->
                        val local = viewModel.checkSources.getOrNull(index)
                        ImportRowUi(
                            key = index,
                            title = viewModel.allSources[index].name,
                            stateLabel = if (local == null) {
                                getString(R.string.import_status_new)
                            } else {
                                getString(R.string.import_status_exist)
                            },
                            checked = viewModel.selectStatus.getOrElse(index) { false },
                            enabled = true,
                        )
                    }
                }

                AssociationImportSheet(
                    title = getString(R.string.import_dict_rule),
                    rows = rows,
                    loading = success < 0 && error.isBlank() || importing,
                    error = error.ifBlank { null },
                    emptyMessage = getString(R.string.wrong_format),
                    selectCount = viewModel.selectCount,
                    total = viewModel.allSources.size,
                    importLabel = "导入（${viewModel.selectCount}）",
                    onToggle = { index, checked ->
                        viewModel.selectStatus[index] = checked
                        tick++
                    },
                    onToggleAll = {
                        val selectAll = viewModel.isSelectAll
                        viewModel.selectStatus.indices.forEach { viewModel.selectStatus[it] = !selectAll }
                        tick++
                    },
                    onOpen = { index ->
                        val item = viewModel.allSources.getOrNull(index) ?: return@AssociationImportSheet
                        showDialogFragment(
                            CodeDialog(
                                GSON.toJson(item),
                                disableEdit = false,
                                requestId = index.toString(),
                            )
                        )
                    },
                    onImport = {
                        importing = true
                        viewModel.importSelect {
                            importing = false
                            dismissAllowingStateLoss()
                            if (finishOnDismiss) activity?.finish()
                        }
                    },
                    onDismiss = {
                        dismissAllowingStateLoss()
                        if (finishOnDismiss) activity?.finish()
                    },
                )
            }
        }
    }

    override fun onCodeSave(code: String, requestId: String?) {
        requestId?.toInt()?.let { index ->
            GSON.fromJsonObject<DictRule>(code).getOrNull()?.let { source ->
                viewModel.allSources[index] = source
            }
        }
    }
}
