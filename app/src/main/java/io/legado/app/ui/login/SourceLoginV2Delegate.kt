package io.legado.app.ui.login

import android.os.CountDownTimer
import android.view.LayoutInflater
import android.widget.TextView
import androidx.core.view.setPadding
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.BasicText
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.script.rhino.runScriptWithContext
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.rule.RowUi
import io.legado.app.databinding.DialogLoginBinding
import io.legado.app.databinding.ItemFilletTextBinding
import io.legado.app.databinding.ItemLoginLabelBinding
import io.legado.app.databinding.ItemLoginToggleBinding
import io.legado.app.lib.dialogs.selector
import io.legado.app.lib.theme.view.ThemeSwitch
import io.legado.app.model.login.LoginUiV2
import io.legado.app.ui.components.dialog.DialogTextField
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.utils.GSON
import io.legado.app.utils.dpToPx
import io.legado.app.utils.gone
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.visible
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * V2 登录表单代理。
 *
 * 口径：text / password / select 行旧 `item_source_edit.xml` 已退役，改由共享 Compose 行件
 * [DialogTextField] 渲染；label / toggle / button 行保持旧绑定。请求、校验、存储、倒计时、
 * JS dispatch 链路只搬调用不改实现。
 */
class SourceLoginV2Delegate(
    private val fragment: SourceLoginDialog,
    private val binding: DialogLoginBinding,
    private val source: BaseSource,
    private val book: Book?,
    private val chapter: BookChapter?,
) {

    private var stateJson = "{}"
    private var renderJob: Job? = null
    private var actionJob: Job? = null
    private var firstRender = true
    private val sessionValues = linkedMapOf<String, String>()
    private val fieldStates = linkedMapOf<String, FieldState>()
    private val toggleViews = linkedMapOf<String, ThemeSwitch>()
    private val buttonViews = hashMapOf<String, TextView>()
    private val toggleActionViews = hashMapOf<String, ThemeSwitch>()
    private val buttonLabels = hashMapOf<String, String>()
    private val countdownLeft = hashMapOf<String, Int>()
    private val countdownTimers = hashMapOf<String, CountDownTimer>()

    private val scope get() = fragment.viewLifecycleOwner.lifecycleScope
    private val inflater: LayoutInflater get() = fragment.layoutInflater

    fun start() {
        render()
    }

    fun destroy() {
        renderJob?.cancel()
        actionJob?.cancel()
        countdownTimers.values.forEach(CountDownTimer::cancel)
        countdownTimers.clear()
        fieldStates.clear()
        toggleViews.clear()
        buttonViews.clear()
        toggleActionViews.clear()
        binding.rotateLoading.gone()
    }

    private fun render(
        candidateState: String = stateJson,
        errors: Map<String, String>? = null,
        restoreActionOnFailure: String? = null,
    ) {
        renderJob?.cancel()
        collectForm()
        renderJob = scope.launch {
            val showLoading = firstRender
            if (showLoading) binding.rotateLoading.visible()
            val result = withContext(IO) {
                runCatching {
                    runScriptWithContext {
                        val rows = LoginUiV2.parseRender(
                            source.evalLoginUiV2(candidateState, book, chapter)
                        )
                        rows to source.getLoginInfoMap()
                    }
                }.onFailure { ensureActive() }
            }
            ensureActive()
            if (showLoading) {
                firstRender = false
                binding.rotateLoading.gone()
            }
            val rows = result.getOrNull()?.first
            if (rows == null) {
                restoreActionOnFailure?.let { setActionEnabled(it, true) }
                val error = result.exceptionOrNull()
                if (error == null) {
                    AppLog.put("登录UI v2 渲染结果格式错误")
                } else {
                    AppLog.put("登录UI v2 渲染出错", error)
                }
                if (binding.flexbox.childCount == 0) {
                    showRenderError()
                } else {
                    fragment.context?.toastOnUi(R.string.login_ui_v2_render_error)
                    errors?.let(::applyErrors)
                }
                return@launch
            }
            collectForm()
            stateJson = candidateState
            buildViews(rows, result.getOrThrow().second)
            errors?.let(::applyErrors)
        }
    }

    private fun showRenderError() {
        binding.flexbox.removeAllViews()
        fieldStates.clear()
        toggleViews.clear()
        buttonViews.clear()
        toggleActionViews.clear()
        ItemLoginLabelBinding.inflate(inflater, binding.root, false).let {
            binding.flexbox.addView(it.root)
            it.root.setText(R.string.login_ui_v2_render_error)
        }
    }

    private fun buildViews(rows: List<RowUi>, stored: Map<String, String>) {
        binding.flexbox.removeAllViews()
        fieldStates.clear()
        toggleViews.clear()
        buttonViews.clear()
        toggleActionViews.clear()
        buttonLabels.clear()
        rows.forEach { row ->
            when (row.type) {
                RowUi.Type.text -> addField(row, stored, password = false, select = false)
                RowUi.Type.password -> addField(row, stored, password = true, select = false)
                RowUi.Type.label -> addLabel(row)
                RowUi.Type.select -> addSelect(row, stored)
                RowUi.Type.toggle -> addToggle(row, stored)
                RowUi.Type.button -> addButton(row)
            }
        }
        countdownLeft.forEach { (action, left) ->
            if (left > 0) applyCountdown(action, left)
        }
    }

    private fun addField(row: RowUi, stored: Map<String, String>, password: Boolean, select: Boolean) {
        val key = requireNotNull(row.key)
        val options = if (select) requireNotNull(row.options) else null
        val initial = LoginUiV2.resolveFieldValue(row.value, sessionValues[key], stored[key])
            .orEmpty()
        val state = FieldState(
            key = key,
            select = select,
            password = password,
            options = options,
            initial = initial,
        )
        val view = ComposeView(fragment.requireContext())
        binding.flexbox.addView(view)
        row.style().apply(view)
        view.setContent {
            val selectValue: (() -> Unit)? = if (select) {
                {
                    fragment.context?.selector(row.name, options.orEmpty()) { _, item, _ ->
                        state.value.value = item
                    }
                }
            } else {
                null
            }
            DialogTextField(
                label = row.name,
                hint = row.hint ?: row.name,
                value = state.value.value,
                onValueChange = { state.value.value = it },
                singleLine = true,
                readOnly = select,
                onClick = selectValue,
                visualTransformation = if (password && !state.passwordVisible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                error = state.error.value,
                trailing = when {
                    password -> { { PasswordToggle(state) } }
                    select -> { { SelectArrow() } }
                    else -> null
                },
            )
        }
        fieldStates[key] = state
    }

    private fun addLabel(row: RowUi) {
        ItemLoginLabelBinding.inflate(inflater, binding.root, false).let {
            binding.flexbox.addView(it.root)
            row.style().apply(it.root)
            it.root.text = row.name
        }
    }

    private fun addSelect(row: RowUi, stored: Map<String, String>) {
        addField(row, stored, password = false, select = true)
    }

    private fun addButton(row: RowUi) {
        ItemFilletTextBinding.inflate(inflater, binding.root, false).let {
            binding.flexbox.addView(it.root)
            row.style().apply(it.root)
            it.textView.text = row.name
            it.textView.setPadding(16.dpToPx())
            val action = requireNotNull(row.action)
            buttonViews[action] = it.textView
            buttonLabels[action] = row.name
            it.root.setOnClickListener { dispatch(action, row.countdown) }
        }
    }

    private fun addToggle(row: RowUi, stored: Map<String, String>) {
        val key = requireNotNull(row.key)
        ItemLoginToggleBinding.inflate(inflater, binding.root, false).let {
            binding.flexbox.addView(it.root)
            row.style().apply(it.root)
            it.toggle.text = row.name
            it.toggle.isChecked = LoginUiV2.resolveFieldValue(
                row.value,
                sessionValues[key],
                stored[key],
            ) == "true"
            toggleViews[key] = it.toggle
            row.action?.let { action ->
                toggleActionViews[action] = it.toggle
                it.toggle.setOnCheckedChangeListener { _, _ -> dispatch(action, null) }
            }
        }
    }

    private fun collectForm(): Map<String, String> {
        val form = linkedMapOf<String, String>()
        fieldStates.forEach { (key, field) ->
            form[key] = field.value.value
        }
        toggleViews.forEach { (key, toggle) ->
            form[key] = toggle.isChecked.toString()
        }
        sessionValues.putAll(form)
        return form
    }

    private fun clearErrors() {
        fieldStates.values.forEach { it.error.value = null }
    }

    private fun applyErrors(errors: Map<String, String>) {
        errors.forEach { (key, message) ->
            val field = fieldStates[key]
            if (field == null) {
                fragment.context?.toastOnUi(message)
            } else {
                field.error.value = message
            }
        }
    }

    private fun dispatch(action: String, countdownSeconds: Int?) {
        if (renderJob?.isActive == true ||
            actionJob?.isActive == true ||
            countdownLeft.getOrDefault(action, 0) > 0
        ) {
            return
        }
        clearErrors()
        val formJson = GSON.toJson(collectForm())
        setActionEnabled(action, false)
        actionJob = scope.launch {
            val result = withContext(IO) {
                runCatching {
                    runScriptWithContext {
                        source.evalLoginActionV2(action, stateJson, formJson, book, chapter)
                    }
                }.onFailure { ensureActive() }
            }
            ensureActive()
            val error = result.exceptionOrNull()
            if (error != null) {
                setActionEnabled(action, true)
                AppLog.put("登录UI v2 动作 $action 出错", error)
                fragment.context?.toastOnUi(
                    fragment.getString(
                        R.string.login_ui_v2_action_error,
                        error.localizedMessage ?: error.toString(),
                    )
                )
                return@launch
            }
            val command = LoginUiV2.parseActionResult(result.getOrNull())
            if (command.malformed) {
                setActionEnabled(action, true)
                AppLog.put("登录UI v2 动作 $action 返回了无效命令")
                fragment.context?.toastOnUi(R.string.login_ui_v2_invalid_action)
                return@launch
            }
            command.unknownKeys.forEach {
                AppLog.put("登录UI v2 动作 $action 返回未知命令 $it,已忽略")
            }
            command.loginJson?.let { loginJson ->
                val saved = withContext(IO) { source.putLoginInfo(loginJson) }
                if (!saved) {
                    setActionEnabled(action, true)
                    fragment.context?.toastOnUi(R.string.login_ui_v2_save_error)
                    return@launch
                }
            }
            val errors = command.error.orEmpty()
            if (command.close) {
                fragment.dismissAllowingStateLoss()
                return@launch
            }
            val nextState = command.stateJson
            if (nextState == null) {
                setActionEnabled(action, true)
            }
            if (errors.isEmpty() && countdownSeconds != null && countdownSeconds > 0) {
                startCountdown(action, countdownSeconds)
            }
            if (nextState == null) {
                applyErrors(errors)
            } else {
                render(nextState, errors, action)
            }
        }
    }

    private fun setActionEnabled(action: String, enabled: Boolean) {
        toggleActionViews.values.forEach {
            it.isEnabled = enabled
            it.alpha = if (enabled) 1f else 0.5f
        }
        buttonViews[action]?.let {
            val buttonEnabled = enabled && countdownLeft.getOrDefault(action, 0) <= 0
            it.isEnabled = buttonEnabled
            it.alpha = if (buttonEnabled) 1f else 0.5f
        }
    }

    private fun startCountdown(action: String, seconds: Int) {
        countdownTimers.remove(action)?.cancel()
        countdownLeft[action] = seconds
        applyCountdown(action, seconds)
        countdownTimers[action] = object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val left = ((millisUntilFinished + 999) / 1000).toInt()
                countdownLeft[action] = left
                applyCountdown(action, left)
            }

            override fun onFinish() {
                countdownLeft.remove(action)
                countdownTimers.remove(action)
                buttonViews[action]?.let {
                    it.isEnabled = true
                    it.alpha = 1f
                    it.text = buttonLabels[action]
                }
            }
        }.apply { start() }
    }

    private fun applyCountdown(action: String, left: Int) {
        buttonViews[action]?.let {
            it.isEnabled = false
            it.alpha = 0.5f
            it.text = "${buttonLabels[action]} (${left}s)"
        }
    }

    private class FieldState(
        val key: String,
        val select: Boolean,
        val password: Boolean,
        options: List<String>?,
        initial: String,
    ) {
        val value: androidx.compose.runtime.MutableState<String> = mutableStateOf(initial)
        val error: androidx.compose.runtime.MutableState<String?> = mutableStateOf(null)
        var passwordVisible: Boolean by mutableStateOf(false)
        var options: List<String>? = options
    }

    @Composable
    private fun PasswordToggle(state: FieldState) {
        val visible = state.passwordVisible
        BasicText(
            text = if (visible) "隐藏" else "显示",
            style = TextStyle(
                color = Color(LocalSkin.current.palette.textSecondary),
                fontSize = 13.sp,
            ),
            modifier = Modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { state.passwordVisible = !visible }
                .padding(horizontal = 8.dp),
        )
    }

    @Composable
    private fun SelectArrow() {
        Image(
            painter = painterResource(R.drawable.ic_arrow_drop_down),
            contentDescription = null,
        )
    }

}
