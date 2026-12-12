package io.legado.app.ui.book.bookmark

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
import androidx.lifecycle.lifecycleScope
import io.legado.app.data.appDb
import io.legado.app.data.entities.Bookmark
import io.legado.app.utils.setLayout
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 书签编辑弹窗（旧 `dialog_bookmark.xml` / `DialogBookmarkBinding` 链已替换为 Compose
 * [io.legado.app.ui.components.dialog.BookmarkDialog]）。
 *
 * 对外口径保留：无参构造 + `Bookmark, editPos` 构造、arguments 键 `bookmark` / `editPos` 不变；
 * 取消关闭；确定回写摘录与备注并落库；删除入口仅 `editPos >= 0` 可见；DAO 落库仍走 IO 协程。
 * 状态桥：摘录 / 备注本地可变状态初始自入参书签；保存时回写书签实体再插库。
 */
class BookmarkDialog() : DialogFragment() {

    constructor(bookmark: Bookmark, editPos: Int = -1) : this() {
        arguments = Bundle().apply {
            putInt("editPos", editPos)
            putParcelable("bookmark", bookmark)
        }
    }

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val arguments = arguments
        if (arguments == null) {
            dismiss()
            return ComposeView(requireContext())
        }
        @Suppress("DEPRECATION")
        val bookmark = arguments.getParcelable<Bookmark>("bookmark")
        if (bookmark == null) {
            dismiss()
            return ComposeView(requireContext())
        }
        val editPos = arguments.getInt("editPos", -1)

        return ComposeView(requireContext()).apply {
            setContent {
                var bookText by remember { mutableStateOf(bookmark.bookText) }
                var noteContent by remember { mutableStateOf(bookmark.content) }

                io.legado.app.ui.components.dialog.BookmarkDialog(
                    state = io.legado.app.ui.components.dialog.BookmarkState(
                        chapterName = bookmark.chapterName,
                        bookText = bookText,
                        noteContent = noteContent,
                        isEditing = editPos >= 0,
                    ),
                    onBookTextChange = { bookText = it },
                    onContentChange = { noteContent = it },
                    onDelete = {
                        lifecycleScope.launch {
                            withContext(IO) {
                                appDb.bookmarkDao.delete(bookmark)
                            }
                            dismiss()
                        }
                    },
                    onCancel = { dismiss() },
                    onSave = {
                        bookmark.bookText = bookText
                        bookmark.content = noteContent
                        lifecycleScope.launch {
                            withContext(IO) {
                                appDb.bookmarkDao.insert(bookmark)
                            }
                            dismiss()
                        }
                    },
                )
            }
        }
    }

}
