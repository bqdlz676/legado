package io.legado.app.ui.book.manage

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.help.config.AppConfig
import io.legado.app.receiver.NetworkChangedListener
import io.legado.app.ui.components.dialog.SourcePickerDialog
import io.legado.app.ui.components.dialog.SourcePickerRowUi
import io.legado.app.ui.components.dialog.SourcePickerState
import io.legado.app.ui.widget.number.NumberPickerDialog
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.setLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch

/**
 * 书源选择弹窗（旧 `dialog_source_picker.xml` / `DialogSourcePickerBinding` 链已替换为
 * Compose [SourcePickerDialog]）。
 *
 * 对外口径逐字保留：[Callback.sourceOnClick] 归宿不变；可用书源清单由宿主 DAO 流灌入行快照，
 * 搜索关键字回写本地状态；切换延迟步进盘、DAO 流与空 / 离线兜底归宿主，组合层不持 ViewModel / DAO。
 */
class SourcePickerDialog : DialogFragment() {

    private var sourceFlowJob: Job? = null

    private var query by mutableStateOf("")
    private var sources by mutableStateOf<List<BookSourcePart>>(emptyList())
    private var loading by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)

    // 离线判定复用仓内既有 NetworkChangedListener + NetworkUtils.isAvailable 单源，
    // 宿主不自造全局网络状态；回调只刷新 offline 标记供空态档位推导。
    private var offline by mutableStateOf(false)
    private val networkChangedListener by lazy { NetworkChangedListener(requireContext()) }

    override fun onStart() {
        super.onStart()
        setLayout(1f, ViewGroup.LayoutParams.MATCH_PARENT)
        offline = !NetworkUtils.isAvailable()
        networkChangedListener.onNetworkChanged = {
            offline = !NetworkUtils.isAvailable()
        }
        networkChangedListener.register()
    }

    override fun onStop() {
        networkChangedListener.unRegister()
        super.onStop()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        initData(null)
        return ComposeView(requireContext()).apply {
            setContent {
                SourcePickerDialog(
                    state = SourcePickerState(
                        query = query,
                        rows = sources.map { part ->
                            SourcePickerRowUi(
                                key = part.bookSourceUrl,
                                displayName = part.bookSourceName,
                                group = part.bookSourceGroup.orEmpty(),
                            )
                        },
                        loading = loading,
                        error = error,
                        offline = offline,
                    ),
                    onQueryChange = { value ->
                        query = value
                        initData(value)
                    },
                    onPick = { key -> onPick(key) },
                    onOpenDelayPicker = { openDelayPicker() },
                    onDismiss = { dismiss() },
                )
            }
        }
    }

    private fun initData(searchKey: String?) {
        sourceFlowJob?.cancel()
        loading = true
        error = null
        sourceFlowJob = lifecycleScope.launch {
            val flow = when {
                searchKey.isNullOrEmpty() -> appDb.bookSourceDao.flowEnabled()
                else -> appDb.bookSourceDao.flowSearchEnabled(searchKey)
            }
            flow.catch { throwable ->
                AppLog.put("书源选择界面获取书源数据失败\n${throwable.localizedMessage}", throwable)
                error = throwable.localizedMessage
                loading = false
            }.flowOn(Dispatchers.IO).collect { list ->
                sources = list
                loading = false
            }
        }
    }

    private fun onPick(key: String) {
        sources.firstOrNull { it.bookSourceUrl == key }
            ?.getBookSource()
            ?.let { source -> callback?.sourceOnClick(source) }
        dismissAllowingStateLoss()
    }

    private fun openDelayPicker() {
        NumberPickerDialog(requireContext())
            .setTitle(getString(io.legado.app.R.string.change_source_delay))
            .setMaxValue(9999)
            .setMinValue(0)
            .setValue(AppConfig.batchChangeSourceDelay)
            .show {
                AppConfig.batchChangeSourceDelay = it
            }
    }

    private val callback: Callback?
        get() = (parentFragment as? Callback) ?: activity as? Callback

    interface Callback {
        fun sourceOnClick(source: BookSource)
    }

}
