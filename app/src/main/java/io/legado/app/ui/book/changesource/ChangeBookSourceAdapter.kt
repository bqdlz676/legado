package io.legado.app.ui.book.changesource

import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.base.adapter.DiffRecyclerAdapter
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.data.entities.SearchBook
import io.legado.app.databinding.ItemChangeSourceBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.accentColor
import io.legado.app.ui.widget.popupActionMenu
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.getCompatColor
import io.legado.app.utils.gone
import io.legado.app.utils.invisible
import io.legado.app.utils.visible
import splitties.init.appCtx
import splitties.views.onLongClick


class ChangeBookSourceAdapter(
    context: Context,
    val viewModel: ChangeBookSourceViewModel,
    val callBack: CallBack
) : DiffRecyclerAdapter<SearchBook, ItemChangeSourceBinding>(context) {

    private var deleteSourceDialog: AlertDialog? = null

    override val diffItemCallback = object : DiffUtil.ItemCallback<SearchBook>() {
        override fun areItemsTheSame(oldItem: SearchBook, newItem: SearchBook): Boolean {
            return oldItem.bookUrl == newItem.bookUrl
        }

        override fun areContentsTheSame(oldItem: SearchBook, newItem: SearchBook): Boolean {
            return oldItem.originName == newItem.originName
                    && oldItem.getDisplayLastChapterTitle() == newItem.getDisplayLastChapterTitle()
                    && oldItem.chapterWordCountText == newItem.chapterWordCountText
                    && oldItem.respondTime == newItem.respondTime
        }

    }

    override fun getViewBinding(parent: ViewGroup): ItemChangeSourceBinding {
        return ItemChangeSourceBinding.inflate(inflater, parent, false)
    }

    override fun convert(
        holder: ItemViewHolder,
        binding: ItemChangeSourceBinding,
        item: SearchBook,
        payloads: MutableList<Any>
    ) {
        binding.apply {
            if (payloads.isEmpty()) {
                tvOrigin.text = item.originName
                tvAuthor.text = item.author
                tvLast.text = item.getDisplayLastChapterTitle()
                tvCurrentChapterWordCount.text = item.chapterWordCountText
                tvRespondTime.text = context.getString(R.string.respondTime, item.respondTime)
                val isCurrent = callBack.oldBookUrl == item.bookUrl
                viewSelectedBackground.setBackgroundColor(
                    ColorUtils.withAlpha(context.accentColor, 0.1f)
                )
                viewSelectedBackground.visibility = if (isCurrent) View.VISIBLE else View.INVISIBLE
                if (isCurrent) {
                    ivChecked.visible()
                } else {
                    ivChecked.invisible()
                }
            } else {
                for (i in payloads.indices) {
                    val bundle = payloads[i] as Bundle
                    bundle.keySet().forEach {
                        when (it) {
                            "name" -> tvOrigin.text = item.originName
                            "latest" -> tvLast.text = item.getDisplayLastChapterTitle()
                            "upCurSource" -> {
                                val isCurrent = callBack.oldBookUrl == item.bookUrl
                                viewSelectedBackground.visibility =
                                    if (isCurrent) View.VISIBLE else View.INVISIBLE
                                if (isCurrent) ivChecked.visible() else ivChecked.invisible()
                            }
                        }
                    }
                }
            }
            val score = callBack.getBookScore(item)
            // F-9：赞 / 踩双色不再写死 md_red / md_blue Material 色板；正向取皮肤主色，
            // 负向取朱砂警示档（R.color.accent），未激活一侧统一三级弱化灰，与新皮同源口径。
            val activeGood = context.accentColor
            val activeBad = appCtx.getCompatColor(R.color.accent)
            val dimmed = appCtx.getCompatColor(R.color.secondaryText)
            when {
                score > 0 -> {
                    binding.ivBad.gone()
                    binding.ivGood.visible()
                    DrawableCompat.setTint(binding.ivGood.drawable, activeGood)
                    DrawableCompat.setTint(binding.ivBad.drawable, dimmed)
                }
                score < 0 -> {
                    binding.ivGood.gone()
                    binding.ivBad.visible()
                    DrawableCompat.setTint(binding.ivGood.drawable, dimmed)
                    DrawableCompat.setTint(binding.ivBad.drawable, activeBad)
                }
                else -> {
                    binding.ivGood.visible()
                    binding.ivBad.visible()
                    DrawableCompat.setTint(binding.ivGood.drawable, dimmed)
                    DrawableCompat.setTint(binding.ivBad.drawable, dimmed)
                }
            }

            if (AppConfig.changeSourceLoadWordCount && !item.chapterWordCountText.isNullOrBlank()) {
                tvCurrentChapterWordCount.visible()
            } else {
                tvCurrentChapterWordCount.gone()
            }

            if (AppConfig.changeSourceLoadWordCount && item.respondTime >= 0) {
                tvRespondTime.visible()
            } else {
                tvRespondTime.gone()
            }
        }
    }

    override fun registerListener(holder: ItemViewHolder, binding: ItemChangeSourceBinding) {
        binding.ivGood.setOnClickListener {
            if (binding.ivBad.isVisible) {
                // F-9：点赞激活取皮肤主色；对侧踩置三级弱化灰，与 convert 口径一致。
                DrawableCompat.setTint(
                    binding.ivGood.drawable,
                    context.accentColor
                )
                binding.ivBad.gone()
                getItem(holder.layoutPosition)?.let {
                    callBack.setBookScore(it, 1)
                }
            } else {
                DrawableCompat.setTint(
                    binding.ivGood.drawable,
                    appCtx.getCompatColor(R.color.secondaryText)
                )
                binding.ivBad.visible()
                getItem(holder.layoutPosition)?.let {
                    callBack.setBookScore(it, 0)
                }
            }
        }
        binding.ivBad.setOnClickListener {
            if (binding.ivGood.isVisible) {
                // F-9：点踩激活取朱砂警示档；对侧赞置三级弱化灰。
                DrawableCompat.setTint(
                    binding.ivBad.drawable,
                    appCtx.getCompatColor(R.color.accent)
                )
                binding.ivGood.gone()
                getItem(holder.layoutPosition)?.let {
                    callBack.setBookScore(it, -1)
                }
            } else {
                DrawableCompat.setTint(
                    binding.ivBad.drawable,
                    appCtx.getCompatColor(R.color.secondaryText)
                )
                binding.ivGood.visible()
                getItem(holder.layoutPosition)?.let {
                    callBack.setBookScore(it, 0)
                }
            }
        }
        holder.itemView.setOnClickListener {
            getItem(holder.layoutPosition)?.let {
                if (it.bookUrl != callBack.oldBookUrl) {
                    callBack.changeTo(it)
                }
            }
        }
        holder.itemView.onLongClick {
            showMenu(holder.itemView, getItem(holder.layoutPosition))
        }
    }

    private fun showMenu(view: View, searchBook: SearchBook?) {
        searchBook ?: return
        popupActionMenu(context) {
            item(context.getString(R.string.to_top), "topSource")
            item(context.getString(R.string.to_bottom), "bottomSource")
            item(context.getString(R.string.edit_source), "editSource")
            item(context.getString(R.string.disable_source), "disableSource")
            item(context.getString(R.string.delete_source), "deleteSource")
            danger("deleteSource")
        }.show(view) { action ->
            when (action) {
                "topSource" -> callBack.topSource(searchBook)
                "bottomSource" -> callBack.bottomSource(searchBook)
                "editSource" -> callBack.editSource(searchBook)
                "disableSource" -> callBack.disableSource(searchBook)
                "deleteSource" -> {
                    if (deleteSourceDialog == null) {
                        deleteSourceDialog = context.alert(R.string.draw) {
                            setMessage(
                                context.getString(R.string.sure_del) +
                                    "\n" + searchBook.originName
                            )
                            noButton()
                            yesButton {
                                callBack.deleteSource(searchBook)
                                updateItems(0, itemCount, listOf<Int>())
                            }
                            onDismiss { dialog ->
                                if (deleteSourceDialog === dialog) deleteSourceDialog = null
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        deleteSourceDialog?.dismiss()
        deleteSourceDialog = null
        super.onDetachedFromRecyclerView(recyclerView)
    }

    interface CallBack {
        val oldBookUrl: String?
        fun changeTo(searchBook: SearchBook)
        fun topSource(searchBook: SearchBook)
        fun bottomSource(searchBook: SearchBook)
        fun editSource(searchBook: SearchBook)
        fun disableSource(searchBook: SearchBook)
        fun deleteSource(searchBook: SearchBook)
        fun setBookScore(searchBook: SearchBook, score: Int)
        fun getBookScore(searchBook: SearchBook): Int
    }
}
