package io.legado.app.ui.code.config

import android.content.Context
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
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.ui.components.dialog.EditChangeThemeDialog
import io.legado.app.ui.components.dialog.ChangeThemeState
import io.legado.app.utils.setLayout
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt

/**
 * 编辑器主题切换弹窗（旧 `dialog_edit_change_theme.xml` / `DialogEditChangeThemeBinding`
 * 链已替换为 Compose [EditChangeThemeDialog]）。
 *
 * 对外口径保留：无参构造；[CallBack.upTheme] 回调签名不变；明暗判断、主题档持久化
 * （`editTheme` / `editThemeDark`）、跟随系统开关回写均留在宿主；左列偶数档 / 右列奇数档
 * 的序号映射与旧 ChipGroup 一致。
 */
class ChangeThemeDialog() : DialogFragment() {

    private var callBack: CallBack? = null
    private var editTemeAuto = AppConfig.editTemeAuto
    private val isDark
        get() = editTemeAuto && ThemeConfig.isDarkTheme()

    override fun onAttach(context: Context) {
        super.onAttach(context)
        if (context is CallBack) {
            callBack = context
        }
    }

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    private fun currentThemeIndex(): Int =
        if (isDark) AppConfig.editThemeDark else AppConfig.editTheme

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                var auto by remember { mutableStateOf(editTemeAuto) }
                var themeIndex by remember { mutableStateOf(currentThemeIndex()) }

                EditChangeThemeDialog(
                    state = ChangeThemeState(
                        title = getString(R.string.change_theme),
                        auto = auto,
                        selectedIndex = themeIndex,
                        leftLabels = listOf(
                            getString(R.string.edit_theme_monokai_dimmed),
                            getString(R.string.edit_theme_modern_dark),
                            getString(R.string.edit_theme_solarized_dark),
                            getString(R.string.edit_theme_abyss),
                        ),
                        rightLabels = listOf(
                            getString(R.string.edit_theme_monokai),
                            getString(R.string.edit_theme_modern_light),
                            getString(R.string.edit_theme_solarized_light),
                            getString(R.string.edit_theme_quiet_light),
                        ),
                    ),
                    onAutoChange = { checked ->
                        requireContext().putPrefBoolean(PreferKey.editTemeAuto, checked)
                        editTemeAuto = checked
                        auto = checked
                        themeIndex = currentThemeIndex()
                        callBack?.upTheme(themeIndex)
                    },
                    onThemeSelect = { index ->
                        if (isDark) {
                            requireContext().putPrefInt(PreferKey.editThemeDark, index)
                        } else {
                            requireContext().putPrefInt(PreferKey.editTheme, index)
                        }
                        themeIndex = index
                        callBack?.upTheme(index)
                    },
                )
            }
        }
    }

    interface CallBack {
        fun upTheme(index: Int)
    }

}
