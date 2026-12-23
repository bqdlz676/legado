package io.legado.app.ui.code

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.help.IntentData
import io.legado.app.ui.code.CurlAnalyzeUrlConverter.ConversionException
import io.legado.app.ui.code.CurlAnalyzeUrlConverter.ErrorReason
import io.legado.app.ui.components.dialog.CurlAnalyzeUrlState
import io.legado.app.utils.setLayout
import io.legado.app.utils.sendToClip
import io.legado.app.utils.toastOnUi

/**
 * cURL / AnalyzeUrl 互转弹窗（旧 `dialog_curl_analyze_url.xml` / `DialogCurlAnalyzeUrlBinding`
 * 链已替换为 Compose [CurlAnalyzeUrlDialog]）。
 *
 * 对外口径保留：`input, canInsert` 构造与 arguments 键不变；转换 / 复制 / 插入三动作的
 * 触发条件与回包顺序不变；插入回调仍走 parentFragment 兜底 activity 的 [Callback]。
 * 说明：旧工具栏菜单项的“处理中禁用”态在组件内无槽位，本批未伪造禁用态按钮。
 */
class CurlAnalyzeUrlDialog() : DialogFragment() {

    companion object {
        private const val ARG_INPUT = "input"
        private const val ARG_CAN_INSERT = "canInsert"
    }

    constructor(input: String, canInsert: Boolean) : this() {
        arguments = Bundle().apply {
            putString(ARG_INPUT, IntentData.put(input))
            putBoolean(ARG_CAN_INSERT, canInsert)
        }
    }

    private val canInsert: Boolean
        get() = arguments?.getBoolean(ARG_CAN_INSERT) == true

    private val callback get() = (parentFragment as? Callback) ?: (activity as? Callback)

    // 状态提升为 Compose 状态字段：转换 / 复制 / 插入等宿主方法在组合域外读写，重组自动回灌。
    private val directionState = mutableStateOf(true)
    private val inputState = mutableStateOf("")
    private val outputState = mutableStateOf("")

    override fun onStart() {
        super.onStart()
        setLayout(1f, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val initialInput = IntentData.get<String>(arguments?.getString(ARG_INPUT)).orEmpty()
        inputState.value = initialInput
        directionState.value = !(initialInput.isNotBlank() &&
            !CurlAnalyzeUrlConverter.looksLikeCurl(initialInput))

        return ComposeView(requireContext()).apply {
            setContent {
                val direction by directionState
                val input by inputState
                val output by outputState

                val copyEnabled = output.isNotEmpty()
                val insertEnabled = output.isNotEmpty()

                io.legado.app.ui.components.dialog.CurlAnalyzeUrlDialog(
                    state = CurlAnalyzeUrlState(
                        title = getString(R.string.curl_analyze_url_converter),
                        directionIsCurlToAnalyze = direction,
                        input = input,
                        output = output,
                        canInsert = canInsert,
                        copyEnabled = copyEnabled,
                        insertEnabled = insertEnabled,
                        inputHint = if (direction) {
                            getString(R.string.curl_input_hint)
                        } else {
                            getString(R.string.analyze_url_input_hint)
                        },
                        outputHint = if (direction) {
                            getString(R.string.analyze_url_output_hint)
                        } else {
                            getString(R.string.curl_output_hint)
                        },
                    ),
                    onDirectionChange = { toCurl ->
                        directionState.value = toCurl
                        outputState.value = ""
                    },
                    onInputChange = { inputState.value = it },
                    onConvert = { convert() },
                    onCopy = { copyOutput() },
                    onInsert = { insertOutput() },
                )
            }
        }
    }

    private fun convert() {
        try {
            val result = if (directionState.value) {
                CurlAnalyzeUrlConverter.curlToAnalyzeUrl(inputState.value)
            } else {
                CurlAnalyzeUrlConverter.analyzeUrlToCurl(inputState.value)
            }
            outputState.value = result
        } catch (error: ConversionException) {
            outputState.value = ""
            toastOnUi(errorMessage(error))
        } catch (_: Exception) {
            outputState.value = ""
            toastOnUi(R.string.curl_converter_failed)
        }
    }

    private fun copyOutput() {
        if (outputState.value.isEmpty()) {
            toastOnUi(R.string.curl_converter_no_output)
        } else {
            requireContext().sendToClip(outputState.value)
        }
    }

    private fun insertOutput() {
        if (outputState.value.isEmpty()) {
            toastOnUi(R.string.curl_converter_no_output)
            return
        }
        val callback = callback
        if (callback == null) {
            toastOnUi(R.string.curl_converter_insert_failed)
            return
        }
        callback.onCurlAnalyzeUrlInsert(outputState.value) { success ->
            if (!isAdded) return@onCurlAnalyzeUrlInsert
            if (success) {
                dismiss()
            } else {
                toastOnUi(R.string.curl_converter_insert_failed)
            }
        }
    }

    private fun errorMessage(error: ConversionException): String {
        return when (error.reason) {
            ErrorReason.EMPTY_INPUT -> getString(R.string.curl_converter_empty_input)
            ErrorReason.INVALID_CURL -> getString(R.string.curl_converter_invalid_curl)
            ErrorReason.MISSING_URL -> getString(R.string.curl_converter_missing_url)
            ErrorReason.INVALID_ANALYZE_URL ->
                getString(R.string.curl_converter_invalid_analyze_url)
            ErrorReason.UNSUPPORTED_METHOD ->
                getString(R.string.curl_converter_unsupported_method, error.detail)
            ErrorReason.UNSUPPORTED_OPTION ->
                getString(R.string.curl_converter_unsupported_option, error.detail)
        }
    }

    interface Callback {
        fun onCurlAnalyzeUrlInsert(text: String, onResult: (Boolean) -> Unit)
    }

}
