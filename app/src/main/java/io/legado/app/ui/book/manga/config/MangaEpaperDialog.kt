package io.legado.app.ui.book.manga.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.setLayout

/**
 * 漫画墨水屏阈值弹窗（旧 `dialog_manga_epaper.xml` / `DialogMangaEpaperBinding` 链已替换为 Compose [MangaEpaperPanel]）。
 *
 * 对外口径逐字保留：[Callback.updateEepaper]；阈值初始值取 [AppConfig.mangaEInkThreshold]，
 * 拖动即经宿主回调刷新，关闭时落库。组合层不持 ViewModel / DAO / 位图，SP 读写归宿主。
 */
class MangaEpaperDialog : DialogFragment() {

    interface Callback {
        fun updateEepaper(value: Int)
    }

    private var threshold by mutableIntStateOf(AppConfig.mangaEInkThreshold)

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
                MangaEpaperPanel(
                    threshold = threshold,
                    onChange = {
                        threshold = it
                        (activity as? Callback)?.updateEepaper(it)
                    },
                    onReset = {
                        // 出厂阈值与 AppConfig.mangaEInkThreshold 缺省值一致（150）。
                        threshold = 150
                        (activity as? Callback)?.updateEepaper(150)
                    },
                )
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        AppConfig.mangaEInkThreshold = threshold
    }
}
