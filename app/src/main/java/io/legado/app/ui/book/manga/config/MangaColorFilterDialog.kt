package io.legado.app.ui.book.manga.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.setLayout

/**
 * 漫画颜色滤镜弹窗（旧 `dialog_manga_color_filter.xml` / `DialogMangaColorFilterBinding` 链已替换为 Compose [MangaColorFilterPanel]）。
 *
 * 对外口径逐字保留：[Callback.updateColorFilter]；配置初始值由 [AppConfig.mangaColorFilter] 反序列化，
 * 任一滑杆拖动即回写快照并经宿主回调刷新漫画渲染，关闭时落库。组合层不持 ViewModel / DAO / 位图。
 */
class MangaColorFilterDialog : DialogFragment() {

    interface Callback {
        fun updateColorFilter(config: MangaColorFilterConfig)
    }

    private var config by mutableStateOf(
        GSON.fromJsonObject<MangaColorFilterConfig>(AppConfig.mangaColorFilter).getOrNull()
            ?: MangaColorFilterConfig(),
    )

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
                MangaColorFilterPanel(
                    config = config,
                    onChange = { newConfig ->
                        config = newConfig
                        (activity as? Callback)?.updateColorFilter(newConfig)
                    },
                    onReset = {
                        val resetConfig = MangaColorFilterConfig()
                        config = resetConfig
                        (activity as? Callback)?.updateColorFilter(resetConfig)
                    },
                )
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        AppConfig.mangaColorFilter = config.toJson()
    }
}
