package io.legado.app.ui.book.bookmark

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.ToolTextField
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 落文 · 书签编辑弹窗（Compose 自绘壳）。
 *
 * 保留旧构造口径 [BookmarkDialog] (bookmark, editPos)，阅读页 / 目录页调用方不变。
 * 旧 XML 布局 / ViewBinding 拆除；摘录与备注落库归 DAO。editPos >= 0 时显示删除入口。
 */
class BookmarkDialog() : DialogFragment() {

    constructor(bookmark: Bookmark, editPos: Int = -1) : this() {
        arguments = Bundle().apply {
            putInt("editPos", editPos)
            putParcelable("bookmark", bookmark)
        }
    }

    private var bookmark: Bookmark? = null
    private var editPos: Int = -1

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        @Suppress("DEPRECATION")
        bookmark = arguments?.getParcelable("bookmark")
        editPos = arguments?.getInt("editPos", -1) ?: -1
        val target = bookmark
        if (target == null) {
            dismissAllowingStateLoss()
            return ComposeView(requireContext())
        }
        return ComposeView(requireContext()).apply {
            setContent {
                var bookText by remember { mutableStateOf(target.bookText) }
                var content by remember { mutableStateOf(target.content) }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    androidx.compose.foundation.text.BasicText(
                        text = target.chapterName,
                        style = TextStyle(
                            color = ComponentTokens.textPrimary,
                            fontSize = 17.sp,
                            fontFamily = FontFamily.Serif,
                        ),
                    )
                    ToolTextField(
                        label = "",
                        value = bookText,
                        onChange = { bookText = it },
                        placeholder = androidx.compose.ui.res.stringResource(R.string.content),
                        multiLine = true,
                    )
                    ToolTextField(
                        label = "",
                        value = content,
                        onChange = { content = it },
                        placeholder = androidx.compose.ui.res.stringResource(R.string.note_content),
                        multiLine = true,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        if (editPos >= 0) {
                            InkButton(
                                text = androidx.compose.ui.res.stringResource(R.string.delete),
                                variant = InkButtonVariant.GHOST,
                                onClick = ::deleteBookmark,
                            )
                        }
                        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        InkButton(
                            text = androidx.compose.ui.res.stringResource(R.string.cancel),
                            variant = InkButtonVariant.SECONDARY,
                            onClick = { dismissAllowingStateLoss() },
                        )
                        InkButton(
                            text = androidx.compose.ui.res.stringResource(R.string.ok),
                            variant = InkButtonVariant.PRIMARY,
                            onClick = { save(bookText, content) },
                        )
                    }
                }
            }
        }
    }

    private fun save(bookText: String, content: String) {
        val target = bookmark ?: return
        target.bookText = bookText
        target.content = content
        lifecycleScope.launch {
            withContext(IO) {
                appDb.bookmarkDao.insert(target)
            }
            dismissAllowingStateLoss()
        }
    }

    private fun deleteBookmark() {
        val target = bookmark ?: return
        lifecycleScope.launch {
            withContext(IO) {
                appDb.bookmarkDao.delete(target)
            }
            dismissAllowingStateLoss()
        }
    }
}
