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
import io.legado.app.data.entities.HttpTTS
import io.legado.app.ui.widget.dialog.CodeDialog
import io.legado.app.utils.GSON
import io.legado.app.utils.showDialogFragment

/**
 * 落文 · 在线朗读引擎导入弹窗（Compose 自绘壳，C5 重写）。
 * 保留旧构造口径与 [CodeDialog.Callback]；解析 / 比对 / 落库归 [ImportHttpTtsViewModel]。
 */
class ImportHttpTtsDialog() : DialogFragment(), CodeDialog.Callback {

    constructor(source: String, finishOnDismiss: Boolean = false) : this() {
        arguments = Bundle().apply {
            putString("source", source)
            putBoolean("finishOnDismiss", finishOnDismiss)
        }
    }

    private val viewModel by viewModels<ImportHttpTtsViewModel>()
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
                        val item = viewModel.allSources[index]
                        val local = viewModel.checkSources.getOrNull(index)
                        val stateLabel = when {
                            local == null -> getString(R.string.import_status_new)
                            item.lastUpdateTime > local.lastUpdateTime ->
                                getString(R.string.import_status_update)
                            else -> getString(R.string.import_status_exist)
                        }
                        ImportRowUi(
                            key = index,
                            title = item.name,
                            stateLabel = stateLabel,
                            checked = viewModel.selectStatus.getOrElse(index) { false },
                            enabled = true,
                        )
                    }
                }

                AssociationImportSheet(
                    title = getString(R.string.import_tts),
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
            HttpTTS.fromJson(code).getOrNull()?.let { source ->
                viewModel.allSources[index] = source
            }
        }
    }
}
