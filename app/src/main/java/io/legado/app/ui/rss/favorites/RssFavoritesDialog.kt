package io.legado.app.ui.rss.favorites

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.data.entities.RssArticle
import io.legado.app.data.entities.RssStar
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.ToolTextField

/**
 * 落文 · 订阅收藏编辑弹窗（Compose 自绘壳）。
 *
 * 保留旧构造口径 [RssFavoritesDialog] (rssArticle) / (rssStar) 与宿主回调 [Callback]；
 * 旧 XML 布局 `dialog_rss_favorite_config` / ViewBinding / AppCompat Toolbar / Flexbox 编排拆除，
 * 画面走 Compose 自绘，复用既有 Ink 组件体系。
 * 兜底：标题 / 分组留空时保留原值再回写；删除走宿主回调，本弹窗不落库。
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

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val initialTitle = arguments?.getString("title").orEmpty()
        val initialGroup = arguments?.getString("group").orEmpty()
        return ComposeView(requireContext()).apply {
            setContent {
                var title by remember { mutableStateOf(initialTitle) }
                var group by remember { mutableStateOf(initialGroup) }
                FavoriteContent(
                    initialTitle = title,
                    initialGroup = group,
                    onTitleChange = { title = it },
                    onGroupChange = { group = it },
                    onCancel = { dismissAllowingStateLoss() },
                    onDelete = {
                        callback?.deleteFavorite()
                        dismissAllowingStateLoss()
                    },
                    onSave = {
                        val finalTitle = title.ifBlank { initialTitle }
                        val finalGroup = group.ifBlank { initialGroup }
                        callback?.updateFavorite(finalTitle, finalGroup)
                        dismissAllowingStateLoss()
                    },
                )
            }
        }
    }

    val callback get() = (parentFragment as? Callback) ?: (activity as? Callback)

    interface Callback {

        fun updateFavorite(title: String?, group: String?)

        fun deleteFavorite()

    }
}

@Composable
private fun FavoriteContent(
    initialTitle: String,
    initialGroup: String,
    onTitleChange: (String) -> Unit,
    onGroupChange: (String) -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.text.BasicText(
                text = stringResource(R.string.favorite),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier.weight(1f),
            )
        }

        ToolTextField(
            label = stringResource(R.string.title),
            value = initialTitle,
            onChange = onTitleChange,
        )
        ToolTextField(
            label = stringResource(R.string.group_name),
            value = initialGroup,
            onChange = onGroupChange,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InkButton(
                text = stringResource(R.string.delete),
                variant = InkButtonVariant.GHOST,
                onClick = onDelete,
            )
            Row(horizontalArrangement = Arrangement.End) {
                InkButton(
                    text = stringResource(R.string.cancel),
                    variant = InkButtonVariant.SECONDARY,
                    onClick = onCancel,
                )
                Spacer(Modifier.width(8.dp))
                InkButton(
                    text = stringResource(R.string.ok),
                    variant = InkButtonVariant.PRIMARY,
                    onClick = onSave,
                )
            }
        }
    }
}
