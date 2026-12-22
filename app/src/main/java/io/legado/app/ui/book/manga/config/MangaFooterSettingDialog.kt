package io.legado.app.ui.book.manga.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.help.config.AppConfig
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.postEvent
import io.legado.app.utils.setLayout

/**
 * 漫画页脚配置弹窗（旧 `dialog_manga_footer_setting.xml` / `DialogMangaFooterSettingBinding` 链已替换为 Compose [MangaFooterSettingPanel]）。
 *
 * 对外口径逐字保留：无回调接口，由宿主直接 `showDialogFragment`；配置初始值由 [AppConfig.mangaFooterConfig]
 * 反序列化，任一勾选 / 单选变更即回写快照并经事件总线刷新页脚，关闭时落库。组合层不持 ViewModel / DAO / 位图。
 */
class MangaFooterSettingDialog : DialogFragment() {

    private var config by mutableStateOf(
        GSON.fromJsonObject<MangaFooterConfig>(AppConfig.mangaFooterConfig).getOrNull()
            ?: MangaFooterConfig(),
    )

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                MangaFooterSettingPanel(
                    config = config,
                    onChange = { newConfig ->
                        config = newConfig
                        postEvent(EventBus.UP_MANGA_CONFIG, newConfig)
                    },
                    onReset = {
                        val resetConfig = MangaFooterConfig()
                        config = resetConfig
                        postEvent(EventBus.UP_MANGA_CONFIG, resetConfig)
                    },
                )
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        AppConfig.mangaFooterConfig = GSON.toJson(config)
    }
}
