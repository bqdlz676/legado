package io.legado.app.ui.book.group

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.Toolbar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.base.adapter.RecyclerAdapter
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookGroup
import io.legado.app.databinding.DialogBookGroupPickerBinding
import io.legado.app.databinding.ItemGroupSelectBinding
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.lib.theme.primaryColor
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.components.dialog.DialogFooter
import io.legado.app.ui.widget.recycler.ItemTouchCallback
import io.legado.app.ui.widget.recycler.VerticalDivider
import io.legado.app.utils.applyTint
import io.legado.app.utils.gone
import io.legado.app.utils.setLayout
import io.legado.app.utils.showDialogFragment
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch

/**
 * 分组选择弹窗（旧 `dialog_book_group_picker.xml` / `DialogBookGroupPickerBinding` 链已替换为 Compose
 * 壳：[InkBottomSheet] 磨砂毛玻璃 + 暖金描边 + spring 进出；分组列表保留件（旧适配器 / 拖拽排序）
 * 经 AndroidView 槽位嵌入壳内，行族 XML 属 IT 批次本单不动）。
 *
 * 对外口径逐字保留：构造参数 `groupId` / `requestCode` 不变；勾选按位与 / 或合并、行内编辑、
 * 拖拽批量回写顺序、确定回调 `upGroup(requestCode, groupId)` 原样接通；组合层不持 DAO / SP。
 */
class GroupSelectDialog() : BaseDialogFragment(R.layout.dialog_book_group_picker),
    Toolbar.OnMenuItemClickListener {

    constructor(groupId: Long, requestCode: Int = -1) : this() {
        arguments = Bundle().apply {
            putLong("groupId", groupId)
            putInt("requestCode", requestCode)
        }
    }

    private lateinit var binding: DialogBookGroupPickerBinding
    private var requestCode: Int = -1
    private val viewModel: GroupViewModel by viewModels()
    private val adapter by lazy { GroupAdapter(requireContext()) }
    private val callBack get() = (activity as? CallBack)
    private var groupId: Long = 0

    /** 壳内三态：空数据 / 默认；加载态由 DB 流首帧兜底，出错可重试重采。 */
    private var sheetState by mutableStateOf(ComponentVisualState.DEFAULT)
    private var pickerEmpty by mutableStateOf(false)

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, 0.9f)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val oldRoot = inflater.inflate(R.layout.dialog_book_group_picker, null)
        binding = DialogBookGroupPickerBinding.bind(oldRoot)
        return ComposeView(requireContext()).apply {
            setContent {
                InkBottomSheet(
                    visible = true,
                    onDismiss = { dismissAllowingStateLoss() },
                    state = sheetState,
                    title = "",
                    onRetry = { initData() },
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        AndroidView(
                            factory = { oldRoot },
                            modifier = Modifier.weight(1f),
                        )
                        DialogFooter(
                            primaryLabel = getString(R.string.ok),
                            onPrimary = {
                                callBack?.upGroup(requestCode, groupId)
                                dismissAllowingStateLoss()
                            },
                            secondaryLabel = getString(R.string.cancel),
                            onSecondary = { dismissAllowingStateLoss() },
                        )
                    }
                }
            }
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        binding.toolBar.setBackgroundColor(primaryColor)
        arguments?.let {
            groupId = it.getLong("groupId")
            requestCode = it.getInt("requestCode", -1)
        }
        // 旧底栏按钮让位 Compose 底栏；旧工具栏（添加分组菜单）随保留件列表一起上屏。
        binding.tvCancel.gone()
        binding.tvOk.gone()
        initView()
        initData()
    }

    private fun initView() {
        binding.toolBar.title = getString(R.string.group_select)
        binding.toolBar.inflateMenu(R.menu.book_group_manage)
        binding.toolBar.menu.applyTint(requireContext())
        binding.toolBar.setOnMenuItemClickListener(this)
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.addItemDecoration(VerticalDivider(requireContext()))
        binding.recyclerView.adapter = adapter
        val itemTouchCallback = ItemTouchCallback(adapter)
        itemTouchCallback.isCanDrag = true
        ItemTouchHelper(itemTouchCallback).attachToRecyclerView(binding.recyclerView)
    }

    private fun initData() {
        lifecycleScope.launch {
            appDb.bookGroupDao.flowSelect().conflate().collect {
                adapter.setItems(it)
                pickerEmpty = it.isEmpty()
                sheetState = if (pickerEmpty) ComponentVisualState.EMPTY else ComponentVisualState.DEFAULT
            }
        }
    }

    override fun onMenuItemClick(item: MenuItem?): Boolean {
        when (item?.itemId) {
            R.id.menu_add -> showDialogFragment(
                GroupEditDialog()
            )
        }
        return true
    }

    private inner class GroupAdapter(context: Context) :
        RecyclerAdapter<BookGroup, ItemGroupSelectBinding>(context),
        ItemTouchCallback.Callback {

        private var isMoved: Boolean = false

        override fun getViewBinding(parent: ViewGroup): ItemGroupSelectBinding {
            return ItemGroupSelectBinding.inflate(inflater, parent, false)
        }

        override fun convert(
            holder: ItemViewHolder,
            binding: ItemGroupSelectBinding,
            item: BookGroup,
            payloads: MutableList<Any>
        ) {
            binding.run {
                root.setBackgroundColor(context.backgroundColor)
                cbGroup.text = item.groupName
                cbGroup.isChecked = (groupId and item.groupId) > 0
            }
        }

        override fun registerListener(holder: ItemViewHolder, binding: ItemGroupSelectBinding) {
            binding.run {
                cbGroup.setOnUserCheckedChangeListener { isChecked ->
                    getItem(holder.layoutPosition)?.let {
                        groupId = if (isChecked) {
                            groupId + it.groupId
                        } else {
                            groupId - it.groupId
                        }
                    }
                }
                tvEdit.setOnClickListener {
                    showDialogFragment(
                        GroupEditDialog(getItem(holder.layoutPosition))
                    )
                }
            }
        }

        override fun swap(srcPosition: Int, targetPosition: Int): Boolean {
            swapItem(srcPosition, targetPosition)
            isMoved = true
            return true
        }

        override fun onClearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
            if (isMoved) {
                for ((index, item) in getItems().withIndex()) {
                    item.order = index + 1
                }
                viewModel.upGroup(*getItems().toTypedArray())
            }
            isMoved = false
        }
    }

    interface CallBack {
        fun upGroup(requestCode: Int, groupId: Long)
    }
}
