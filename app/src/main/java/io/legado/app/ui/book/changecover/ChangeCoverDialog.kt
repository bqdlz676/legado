package io.legado.app.ui.book.changecover

import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.appcompat.widget.Toolbar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle.State.STARTED
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.databinding.DialogChangeCoverBinding
import io.legado.app.lib.theme.primaryColor
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.utils.applyTint
import io.legado.app.utils.setLayout
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 换封面（旧 `dialog_change_cover.xml` / `DialogChangeCoverBinding` 链外壳已替换为 Compose
 * [InkBottomSheet] 磨砂毛玻璃 + 暖金描边 + spring 进出；顶栏 / 进度条 / 封面网格适配器属保留件，
 * 经 AndroidView 槽位嵌入壳内，CoverAdapter 行族本单不动）。
 *
 * 对外口径逐字保留：开始 / 停止 / 续搜菜单项三态；点选封面回调宿主更换并关闭；搜索态进度条同步。
 * 组合层不持 ViewModel / DAO / 位图。
 */
class ChangeCoverDialog() : BaseDialogFragment(R.layout.dialog_change_cover),
    Toolbar.OnMenuItemClickListener,
    CoverAdapter.CallBack {

    constructor(name: String, author: String) : this() {
        arguments = Bundle().apply {
            putString("name", name)
            putString("author", author)
        }
    }

    private lateinit var binding: DialogChangeCoverBinding
    private val callBack: CallBack? get() = activity as? CallBack
    private val viewModel: ChangeCoverViewModel by viewModels()
    private val adapter by lazy { CoverAdapter(requireContext(), this) }

    /** 壳内三态：检索中 LOADING；候选为空 EMPTY；有候选 DEFAULT。旧链无离线视图分支。 */
    private var sheetState by mutableStateOf(ComponentVisualState.DEFAULT)
    private var resultEmpty by mutableStateOf(false)

    private val startStopMenuItem: MenuItem?
        get() = binding.toolBar.menu.findItem(R.id.menu_start_stop)

    override fun onStart() {
        super.onStart()
        setLayout(1f, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val oldRoot = inflater.inflate(R.layout.dialog_change_cover, null)
        binding = DialogChangeCoverBinding.bind(oldRoot)
        return ComposeView(requireContext()).apply {
            setContent {
                InkBottomSheet(
                    visible = true,
                    onDismiss = { dismissAllowingStateLoss() },
                    state = sheetState,
                    title = "",
                    onRetry = { viewModel.startOrStopSearch() },
                ) {
                    AndroidView(factory = { oldRoot }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        binding.toolBar.setBackgroundColor(primaryColor)
        binding.toolBar.setTitle(R.string.change_cover_source)
        viewModel.initData(arguments)
        initMenu()
        initView()
        initData()
    }

    private fun initMenu() {
        binding.toolBar.inflateMenu(R.menu.change_cover)
        binding.toolBar.menu.applyTint(requireContext())
        binding.toolBar.setOnMenuItemClickListener(this)
    }

    private fun initView() {
        binding.recyclerView.layoutManager = GridLayoutManager(requireContext(), 3)
        binding.recyclerView.adapter = adapter
    }

    private fun initData() {
        lifecycleScope.launch {
            lifecycle.currentStateFlow.first { it.isAtLeast(STARTED) }
            viewModel.dataFlow.conflate().collect {
                adapter.setItems(it)
                resultEmpty = it.isEmpty()
                delay(1000)
            }
        }
    }

    override fun observeLiveBus() {
        super.observeLiveBus()
        viewModel.searchStateData.observe(viewLifecycleOwner) {
            binding.refreshProgressBar.isAutoLoading = it == 1
            sheetState = when {
                it == 1 -> ComponentVisualState.LOADING
                resultEmpty -> ComponentVisualState.EMPTY
                else -> ComponentVisualState.DEFAULT
            }
            when (it) {
                1 -> {
                    startStopMenuItem?.let { item ->
                        item.setIcon(R.drawable.ic_stop_black_24dp)
                        item.setTitle(R.string.stop)
                    }
                }
                0 -> {
                    startStopMenuItem?.let { item ->
                        item.setIcon(R.drawable.ic_refresh_black_24dp)
                        item.setTitle(R.string.refresh)
                    }
                }
                2 -> {
                    startStopMenuItem?.let { item ->
                        item.setIcon(R.drawable.ic_play_outline_24dp)
                        item.setTitle(R.string.resume)
                    }
                }
            }
            binding.toolBar.menu.applyTint(requireContext())
        }

    }

    override fun onMenuItemClick(item: MenuItem?): Boolean {
        when (item?.itemId) {
            R.id.menu_start_stop -> viewModel.startOrStopSearch()
        }
        return false
    }

    override fun changeTo(coverUrl: String) {
        callBack?.coverChangeTo(coverUrl)
        dismissAllowingStateLoss()
    }

    interface CallBack {
        fun coverChangeTo(coverUrl: String)
    }
}
