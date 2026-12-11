package io.legado.app.ui.book.search

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import io.legado.app.data.entities.Book
import io.legado.app.constant.AppLog
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.changesource.ChangeBookSourceViewModel
import io.legado.app.ui.book.changesource.SourceChangeCompletion
import io.legado.app.ui.book.changesource.SourceChangeResult
import io.legado.app.ui.main.search.SourceCompareBuilder
import io.legado.app.ui.main.search.SourceCompareEntry
import io.legado.app.ui.main.search.SourceSpeedboard

/**
 * 落文 · 域外宿主换源半屏（详情 / 有声 / 漫画共用）。
 *
 * 与书架长按同一块 [SourceCompareSheet]：候选源由既有换源检索栈 [ChangeBookSourceViewModel]
 * 归集；点选后目录校验 / 源替换落库仍走既有 `WebBook.changeSource` 链路，宿主 apply 回调
 * 沿用 [ChangeBookSourceDialog.CallBack.changeTo]，本件不另立落库回路、不直连 DAO / 网络。
 *
 * 边界口径：检索栈未回源的源耗时记 null（半屏显「未回源」）；归集不出条目时半屏空态兜底，
 * 不留白、不造空壳。
 */
class SourceCompareSheetDialog : DialogFragment() {

    companion object {
        private const val ARG_BOOK = "book"

        fun newInstance(book: Book): SourceCompareSheetDialog =
            SourceCompareSheetDialog().apply {
                arguments = Bundle().apply {
                    putParcelable(ARG_BOOK, book)
                    // 检索栈按书名 + 作者归集同书多源，与旧弹窗 arguments 口径一致。
                    putString("name", book.name)
                    putString("author", book.author)
                }
            }
    }

    private val viewModel: ChangeBookSourceViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val book = arguments?.getParcelable<Book>(ARG_BOOK)
        viewModel.initData(arguments, book, false)
        return ComposeView(requireContext()).apply {
            setContent {
                val books by viewModel.searchDataFlow.collectAsState(initial = emptyList())
                val key = SourceCompareBuilder.bookKey(book?.name.orEmpty(), book?.author.orEmpty())
                val state = SourceCompareBuilder.build(books, SourceSpeedboard(), key, book)
                state?.let { sheet ->
                    SourceCompareSheet(
                        state = sheet,
                        onPick = ::pickSource,
                        onDismiss = ::dismissAllowingStateLoss,
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.changeSourceResult.observe(viewLifecycleOwner) { event ->
            when (val result = event.take()) {
                is SourceChangeResult.Success -> {
                    val callback = activity as? ChangeBookSourceDialog.CallBack ?: return@observe
                    // 删除兜底沿用旧弹窗口径：换源后被替换掉的源由 completion 回调删除。
                    val completion = SourceChangeCompletion(result.deleteAfterChange, viewModel::del)
                    callback.changeTo(result.source, result.book, result.toc, completion::success)
                    if (result.dismissDialog) dismissAllowingStateLoss()
                }

                is SourceChangeResult.Error -> {
                    // 目录校验失败：异常留痕归既有日志回路，半屏保持打开供重试 / 改选，不白屏。
                    AppLog.put(
                        "换源获取目录出错\n${result.throwable.localizedMessage}",
                        result.throwable,
                        true,
                    )
                }

                null -> Unit
            }
        }
    }

    /** 点选条目：按副本定位检索栈内候选书卷，交既有 changeSource 链路做目录校验与落库。 */
    private fun pickSource(entry: SourceCompareEntry) {
        val candidates = viewModel.searchDataFlow.replayCache.firstOrNull().orEmpty()
        val searchBook = candidates.firstOrNull {
            it.origin == entry.sourceKey && it.bookUrl == entry.bookUrl
        } ?: candidates.firstOrNull { it.origin == entry.sourceKey }
        val book = searchBook?.toBook() ?: return
        viewModel.changeSource(book)
    }
}
