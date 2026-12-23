package io.legado.app.ui.code.config

import android.annotation.SuppressLint
import android.content.Context
import android.content.DialogInterface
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
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_LINE_SEPARATOR
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_FOR_EMPTY_LINE
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_INNER
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_IN_SELECTION
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_LEADING
import io.github.rosemoe.sora.widget.CodeEditor.FLAG_DRAW_WHITESPACE_TRAILING
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.components.dialog.EditSettingsDialog
import io.legado.app.ui.components.dialog.EditSettingsState
import io.legado.app.ui.components.dialog.EditorFlagKey
import io.legado.app.ui.components.dialog.EditorFlagsUi
import io.legado.app.ui.widget.number.NumberPickerDialog
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt

/**
 * 编辑器设置弹窗（旧 `dialog_edit_settings.xml` / `DialogEditSettingsBinding`
 * 链已替换为 Compose [EditSettingsDialog]）。
 *
 * 对外口径保留：`Context, CallBack` 构造签名不变；字号 / 自动补全即时落配置并回 [CallBack.upEdit]；
 * 不可视字符六位掩码仍在弹窗关闭时一次性拼装落库（与旧 `onDismiss` 时机一致），中间勾选不写 SP。
 */
class SettingsDialog(private val context: Context, private val callBack: CallBack) :
    DialogFragment() {

    private val initialNonPrintable = AppConfig.editNonPrintable

    // 勾选状态提升到 Fragment 字段：onDismiss 时组合已销毁，掩码从该快照拼装，与旧链路一致。
    private var currentFlags: EditorFlagsUi = flagsFromMask(initialNonPrintable)

    private fun flagsFromMask(mask: Int) = EditorFlagsUi(
        leading = mask and FLAG_DRAW_WHITESPACE_LEADING != 0,
        inner = mask and FLAG_DRAW_WHITESPACE_INNER != 0,
        trailing = mask and FLAG_DRAW_WHITESPACE_TRAILING != 0,
        emptyLine = mask and FLAG_DRAW_WHITESPACE_FOR_EMPTY_LINE != 0,
        lineSeparator = mask and FLAG_DRAW_LINE_SEPARATOR != 0,
        inSelection = mask and FLAG_DRAW_WHITESPACE_IN_SELECTION != 0,
    )

    private fun maskFromFlags(flags: EditorFlagsUi): Int {
        var mask = 0
        if (flags.leading) mask = mask or FLAG_DRAW_WHITESPACE_LEADING
        if (flags.inner) mask = mask or FLAG_DRAW_WHITESPACE_INNER
        if (flags.trailing) mask = mask or FLAG_DRAW_WHITESPACE_TRAILING
        if (flags.emptyLine) mask = mask or FLAG_DRAW_WHITESPACE_FOR_EMPTY_LINE
        if (flags.lineSeparator) mask = mask or FLAG_DRAW_LINE_SEPARATOR
        if (flags.inSelection) mask = mask or FLAG_DRAW_WHITESPACE_IN_SELECTION
        return mask
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setContent {
                var fontSizeLabel by remember {
                    mutableStateOf(AppConfig.editFontScale.toFontSizeStr())
                }
                var autoComplete by remember { mutableStateOf(AppConfig.editAutoComplete) }
                var flags by remember { mutableStateOf(currentFlags) }

                EditSettingsDialog(
                    state = EditSettingsState(
                        title = getString(R.string.config_settings),
                        fontSizeLabel = fontSizeLabel,
                        autoCompleteChecked = autoComplete,
                        flags = flags,
                    ),
                    onFontSizeClick = {
                        NumberPickerDialog(requireContext())
                            .setTitle(getString(R.string.font_scale))
                            .setMaxValue(36)
                            .setMinValue(9)
                            .setValue(AppConfig.editFontScale)
                            .setCustomButton(R.string.btn_default_s) {
                                requireContext().putPrefInt(PreferKey.editFontScale, 16)
                                callBack.upEdit(fontSize = 16)
                                fontSizeLabel = 16.toFontSizeStr()
                            }
                            .show {
                                requireContext().putPrefInt(PreferKey.editFontScale, it)
                                callBack.upEdit(fontSize = it)
                                fontSizeLabel = it.toFontSizeStr()
                            }
                    },
                    onAutoCompleteChange = {
                        requireContext().putPrefBoolean(PreferKey.editAutoComplete, it)
                        autoComplete = it
                        callBack.upEdit(autoComplete = it)
                    },
                    onFlagChange = { key, checked ->
                        flags = when (key) {
                            EditorFlagKey.LEADING -> flags.copy(leading = checked)
                            EditorFlagKey.INNER -> flags.copy(inner = checked)
                            EditorFlagKey.TRAILING -> flags.copy(trailing = checked)
                            EditorFlagKey.EMPTY_LINE -> flags.copy(emptyLine = checked)
                            EditorFlagKey.LINE_SEPARATOR -> flags.copy(lineSeparator = checked)
                            EditorFlagKey.IN_SELECTION -> flags.copy(inSelection = checked)
                        }
                        currentFlags = flags
                    },
                )
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        val mask = maskFromFlags(currentFlags)
        if (mask != initialNonPrintable) {
            requireContext().putPrefInt(PreferKey.editNonPrintable, mask)
            callBack.upEdit(editNonPrintable = mask)
        }
    }

    @SuppressLint("SetTextI18n")
    private fun Int.toFontSizeStr(): String {
        return context.getString(R.string.font_size, this)
    }

    interface CallBack {
        fun upEdit(
            fontSize: Int? = null,
            autoComplete: Boolean? = null,
            autoWarp: Boolean? = null,
            editNonPrintable: Int? = null,
        )
    }

}
