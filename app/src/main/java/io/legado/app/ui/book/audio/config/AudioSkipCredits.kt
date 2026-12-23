package io.legado.app.ui.book.audio.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.data.entities.Book
import io.legado.app.help.book.savePreservingCustomCoverUrl
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.components.dialog.AudioSkipCreditsDialog
import io.legado.app.ui.components.dialog.AudioSkipCreditsState
import io.legado.app.utils.setLayout
import java.lang.ref.WeakReference

/**
 * 听书跳过片头片尾弹窗（旧 `dialog_audio_skip_credits.xml` / `DialogAudioSkipCreditsBinding`
 * 链已替换为 Compose [AudioSkipCreditsDialog]）。
 *
 * 对外口径保留：[newInstance] 静态入口签名不变；作用域单选 / 片头 / 片尾三档回调顺序与旧链路一致；
 * 关闭时仍 `book.savePreservingCustomCoverUrl()`。作用域切换后秒数按 Book / AppConfig 重新回读。
 */
class AudioSkipCredits : DialogFragment() {

    companion object {
        private var bookRef: WeakReference<Book>? = null

        fun newInstance(book: Book): AudioSkipCredits {
            return AudioSkipCredits().apply {
                bookRef = WeakReference(book)
            }
        }
    }

    private val book: Book by lazy {
        bookRef?.get() ?: throw IllegalStateException("Book reference lost")
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                var useGlobal by remember { mutableStateOf(book.isAudioSkipUsingGlobal()) }
                var openSeconds by remember { mutableStateOf(book.getOpenCredits()) }
                var closeSeconds by remember { mutableStateOf(book.getCloseCredits()) }

                AudioSkipCreditsDialog(
                    state = AudioSkipCreditsState(
                        useGlobal = useGlobal,
                        openSeconds = openSeconds,
                        closeSeconds = closeSeconds,
                        title = getString(R.string.skip_book_credits),
                        scopeBookLabel = getString(R.string.audio_skip_scope_book),
                        scopeGlobalLabel = getString(R.string.audio_skip_scope_global),
                        openTitle = getString(R.string.audio_skip_opening_seconds),
                        closeTitle = getString(R.string.audio_skip_closing_seconds),
                    ),
                    onScopeChange = { checkedGlobal ->
                        book.setAudioSkipUsingGlobal(checkedGlobal)
                        useGlobal = checkedGlobal
                        openSeconds = book.getOpenCredits()
                        closeSeconds = book.getCloseCredits()
                    },
                    onOpenSecondsChange = { value ->
                        openSeconds = value
                        if (book.isAudioSkipUsingGlobal()) {
                            AppConfig.audioSkipOpenCredits = value
                        } else {
                            book.setOpenCredits(value)
                        }
                    },
                    onCloseSecondsChange = { value ->
                        closeSeconds = value
                        if (book.isAudioSkipUsingGlobal()) {
                            AppConfig.audioSkipCloseCredits = value
                        } else {
                            book.setCloseCredits(value)
                        }
                    },
                    onDismiss = { dismissAllowingStateLoss() },
                )
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        book.savePreservingCustomCoverUrl()
    }
}
