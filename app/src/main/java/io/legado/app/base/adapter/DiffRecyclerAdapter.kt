package io.legado.app.base.adapter

import android.content.Context
import android.os.Parcelable
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.AsyncListDiffer
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewbinding.ViewBinding
import splitties.views.onLongClick

/**
 * Created by Invincible on 2017/12/15.
 *
 * 过渡口径：界面皮全量重写后，列表统一迁往 LazyColumn；本基类与 [ComposeViewHolder]
 * 随最后一个旧列表退役删除，不长期保留双轨。Compose 行通道见 [getItemKind] / [composeContent]。
 */
@Suppress("unused", "MemberVisibilityCanBePrivate")
abstract class DiffRecyclerAdapter<ITEM, VB : ViewBinding>(protected val context: Context) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    val inflater: LayoutInflater = LayoutInflater.from(context)

    private val asyncListDiffer: AsyncListDiffer<ITEM> by lazy {
        AsyncListDiffer(this, diffItemCallback).apply {
            addListListener { _, _ ->
                if (suppressNextListChange) {
                    suppressNextListChange = false
                    return@addListListener
                }
                onCurrentListChanged()
                if (keepScrollPosition) {
                    layoutManager?.onRestoreInstanceState(layoutState)
                    layoutState = null
                }
            }
        }
    }

    private var itemClickListener: ((holder: RecyclerView.ViewHolder, item: ITEM) -> Unit)? = null
    private var itemLongClickListener: ((holder: RecyclerView.ViewHolder, item: ITEM) -> Boolean)? = null

    private var layoutManager: RecyclerView.LayoutManager? = null
    private var layoutState: Parcelable? = null
    private var suppressNextListChange = false

    var itemAnimation: ItemAnimation? = null

    abstract val diffItemCallback: DiffUtil.ItemCallback<ITEM>

    open val keepScrollPosition = false

    fun setOnItemClickListener(listener: (holder: RecyclerView.ViewHolder, item: ITEM) -> Unit) {
        itemClickListener = listener
    }

    fun setOnItemLongClickListener(listener: (holder: RecyclerView.ViewHolder, item: ITEM) -> Boolean) {
        itemLongClickListener = listener
    }

    fun bindToRecyclerView(recyclerView: RecyclerView) {
        recyclerView.adapter = this
    }

    fun setItems(items: List<ITEM>?) {
        kotlin.runCatching {
            if (keepScrollPosition) {
                layoutState = layoutManager?.onSaveInstanceState()
            }
            asyncListDiffer.submitList(items?.toMutableList())
        }
    }

    /**
     * Replaces a completely reordered list without calculating an unusable item diff.
     */
    fun setItemsNoDiff(items: List<ITEM>) {
        kotlin.runCatching {
            if (asyncListDiffer.currentList.isEmpty()) {
                setItems(items)
                return@runCatching
            }
            layoutState = null
            suppressNextListChange = true
            asyncListDiffer.submitList(null)
            asyncListDiffer.submitList(items.toMutableList())
        }
    }

    fun updateItems(fromPosition: Int, toPosition: Int, payloads: Any) {
        kotlin.runCatching {
            val size = itemCount
            if (fromPosition in 0 until size && toPosition in 0 until size) {
                notifyItemRangeChanged(
                    fromPosition,
                    toPosition - fromPosition + 1,
                    payloads
                )
            }
        }
    }

    fun isEmpty() = asyncListDiffer.currentList.isEmpty()

    fun isNotEmpty() = asyncListDiffer.currentList.isNotEmpty()

    fun getItem(position: Int): ITEM? = asyncListDiffer.currentList.getOrNull(position)

    fun getItems(): List<ITEM> = asyncListDiffer.currentList

    /**
     * grid 模式下使用
     */
    protected open fun getSpanSize(viewType: Int, position: Int) = 1

    final override fun getItemCount() = getItems().size

    /**
     * 声明该 item 的行载体。默认 [ItemKind.BINDING]，保持旧适配器行为不变；
     * 纯 Compose 列表子类覆写为 [ItemKind.COMPOSE]。
     */
    protected open fun getItemKind(item: ITEM, position: Int): ItemKind = ItemKind.BINDING

    final override fun getItemViewType(position: Int): Int {
        val item = getItem(position) ?: return VIEW_TYPE_BINDING
        return when (getItemKind(item, position)) {
            ItemKind.BINDING -> VIEW_TYPE_BINDING
            ItemKind.COMPOSE -> VIEW_TYPE_COMPOSE
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_COMPOSE -> ComposeViewHolder(parent)
            else -> ItemViewHolder(getViewBinding(parent))
        }
    }

    protected abstract fun getViewBinding(parent: ViewGroup): VB

    final override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {}

    open fun onCurrentListChanged() {
        //可继承
    }

    @Suppress("UNCHECKED_CAST")
    final override fun onBindViewHolder(
        holder: RecyclerView.ViewHolder,
        position: Int,
        payloads: MutableList<Any>
    ) {
        val item = getItem(holder.layoutPosition) ?: return
        when (holder) {
            is ComposeViewHolder -> composeContent(holder, item)
            is ItemViewHolder -> {
                registerListener(holder, holder.binding as VB)
                registerItemListener(holder)
                convert(holder, holder.binding, item, payloads)
            }
        }
    }

    private fun registerItemListener(holder: RecyclerView.ViewHolder) {
        if (itemClickListener != null) {
            holder.itemView.setOnClickListener {
                getItem(holder.layoutPosition)?.let {
                    itemClickListener?.invoke(holder, it)
                }
            }
        }

        if (itemLongClickListener != null) {
            holder.itemView.onLongClick {
                getItem(holder.layoutPosition)?.let {
                    itemLongClickListener?.invoke(holder, it)
                }
            }
        }
    }

    override fun onViewAttachedToWindow(holder: RecyclerView.ViewHolder) {
        super.onViewAttachedToWindow(holder)
        addAnimation(holder)
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        super.onViewRecycled(holder)
        // Compose 通道回收时释放组合，打断 Composition 对 item 闭包的引用；旧通道不受影响。
        if (holder is ComposeViewHolder) holder.release()
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        val manager = recyclerView.layoutManager
        layoutManager = manager
        if (manager is GridLayoutManager) {
            manager.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    return getSpanSize(getItemViewType(position), position)
                }
            }
        }
    }

    private fun addAnimation(holder: RecyclerView.ViewHolder) {
        itemAnimation?.let {
            if (it.itemAnimEnabled) {
                if (!it.itemAnimFirstOnly || holder.layoutPosition > it.itemAnimStartPosition) {
                    startAnimation(holder, it)
                    it.itemAnimStartPosition = holder.layoutPosition
                }
            }
        }
    }

    protected open fun startAnimation(holder: RecyclerView.ViewHolder, item: ItemAnimation) {
        item.itemAnimation?.let {
            for (anim in it.getAnimators(holder.itemView)) {
                anim.setDuration(item.itemAnimDuration).start()
                anim.interpolator = item.itemAnimInterpolator
            }
        }
    }

    /**
     * 如果使用了事件回调,回调里不要直接使用item,会出现不更新的问题,
     * 使用getItem(holder.layoutPosition)来获取item
     */
    abstract fun convert(
        holder: ItemViewHolder,
        binding: VB,
        item: ITEM,
        payloads: MutableList<Any>
    )

    /**
     * 注册事件
     */
    abstract fun registerListener(holder: ItemViewHolder, binding: VB)

    /**
     * [ItemKind.COMPOSE] 通道的行内容；BINDING 通道不调用。子类覆写：
     * 经 [ComposeViewHolder.setContent] 注入该行组合。默认空实现，未覆写时不崩。
     */
    protected open fun composeContent(holder: ComposeViewHolder, item: ITEM) {
        // 覆写方提供组合内容
    }

    companion object {
        private const val VIEW_TYPE_BINDING = 0
        private const val VIEW_TYPE_COMPOSE = 1
    }
}

/**
 * 行载体形态：VIEW_BINDING 旧通道 / COMPOSE 组合新通道。
 */
enum class ItemKind {
    BINDING, COMPOSE
}
