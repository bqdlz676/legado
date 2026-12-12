package io.legado.app.ui.rss.favorites

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssStar
import io.legado.app.ui.components.dialog.RssFavoriteDialog
import io.legado.app.ui.components.dialog.RssFavoriteState
import io.legado.app.utils.setLayout

/**
 * RSS 收藏配置弹窗（旧 `dialog_rss_favorite_config.xml` / `DialogRssFavoriteConfigBinding`
 * 链已替换为 Compose [RssFavoriteDialog]）。
 *
 * 对外口径保留：`RssArticle` / `RssStar` 两个构造入口与 arguments 键不变；
 * 标题 / 分组留空时回写原值；保存回调 [Callback.updateFavorite]、删除回调 [Callback.deleteFavorite]
 * 的触发时机与顺序不变；回调宿主仍取 parentFragment 兜底 activity。
 */
class RssFavoritesDialog() : DialogFragment() {

    constructor(rssArticle: RssArticle) : this() {
        arguments = Bundle().apply {
            putString("title", rssArticle.title)
            putString("group", rssArticle.group)
        }
    }

    constructor(rssStar: RssStar) : this() {
        arguments = Bundle().apply {
            putString("title", rssStar.title)
            putString("group", rssStar.group)
        }
    }

    private val callback get() = (parentFragment as? Callback) ?: (activity as? Callback)

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val arguments = arguments ?: run {
            dismiss()
            return ComposeView(requireContext())
        }
        val originalTitle = arguments.getString("title")
        val originalGroup = arguments.getString("group")

        return ComposeView(requireContext()).apply {
            setContent {
                var title by remember { mutableStateOf(originalTitle) }
                var group by remember { mutableStateOf(originalGroup) }

                RssFavoriteDialog(
                    state = RssFavoriteState(title = title.orEmpty(), group = group.orEmpty()),
                    onTitleChange = { title = it },
                    onGroupChange = { group = it },
                    onSave = {
                        // 旧链路：输入留空则保留原值（含 null），不把空串回写上去。
                        val finalTitle = if (title.isNullOrBlank()) originalTitle else title
                        val finalGroup = if (group.isNullOrBlank()) originalGroup else group
                        callback?.updateFavorite(finalTitle, finalGroup)
                        dismiss()
                    },
                    onDelete = {
                        callback?.deleteFavorite()
                        dismiss()
                    },
                    onDismiss = { dismiss() },
                )
            }
        }
    }

    interface Callback {

        fun updateFavorite(title: String?, group: String?)

        fun deleteFavorite()

    }

}
