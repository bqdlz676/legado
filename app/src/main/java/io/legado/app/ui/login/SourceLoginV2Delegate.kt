package io.legado.app.ui.login

import android.os.CountDownTimer
import androidx.lifecycle.lifecycleScope
import com.script.rhino.runScriptWithContext
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.rule.RowUi
import io.legado.app.model.login.LoginUiV2
import io.legado.app.utils.GSON
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 落文 · 登录 UI v2 状态委托（C8 Compose 迁移）。
 *
 * 旧实现持有一组 View / Binding 引用回写表单；迁移后改为持有 Compose 状态映射，
 * 渲染 / 动作 / 倒计时 / 错误回显的机器口径不变，只把视图层换成状态层。
 *
 * 状态由本委托单向写出，[SourceLoginDialog] 的 Compose 屏读取下列映射渲染：
 * - [rowsState]：当前渲染的表单行定义；
 * - [inputs]：文本 / 密码 / 下拉行的当前值（key → value）；
 * - [toggles]：开关行当前选中态（key → checked）；
 * - [errors]：字段错误回显（key → message）；
 * - [buttonEnabled] / [buttonCountdown]：动作按钮可用态与剩余秒数；
 * - [renderError]：首屏渲染失败占位；[loading]：首屏加载转圈。
 */
class SourceLoginV2Delegate(
    private val fragment: SourceLoginDialog,
    private val source: BaseSource,
    private val book: Book?,
    private val chapter: BookChapter?,
) {

    private var stateJson = "{}"
    private var renderJob: Job? = null
    private var actionJob: Job? = null
    private var firstRender = true
    private val sessionValues = linkedMapOf<String, String>()
    private val countdownTimers = hashMapOf<String, CountDownTimer>()

    /** 当前渲染行（含 label / select / toggle / button / text / password）。 */
    val rowsState = androidx.compose.runtime.mutableStateListOf<RowUi>()

    /** 文本类字段当前值。 */
    val inputs = androidx.compose.runtime.mutableStateMapOf<String, String>()

    /** 开关字段当前选中态。 */
    val toggles = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

    /** 字段错误回显；无对应字段的错误由宿主 toast。 */
    val errors = androidx.compose.runtime.mutableStateMapOf<String, String>()

    /** 动作按钮原始文案（action → label）。 */
    private val buttonLabels = hashMapOf<String, String>()

    /** 动作按钮可用态。 */
    val buttonEnabled = androidx.compose.runtime.mutableStateMapOf<String, Boolean>()

    /** 动作按钮倒计时剩余秒数；0 / 缺省表示未在倒计时。 */
    val buttonCountdown = androidx.compose.runtime.mutableStateMapOf<String, Int>()

    /** 首屏渲染失败占位。 */
    val renderError = androidx.compose.runtime.mutableStateOf(false)

    /** 首屏加载中。 */
    val loading = androidx.compose.runtime.mutableStateOf(false)

    private val scope get() = fragment.viewLifecycleOwner.lifecycleScope

    fun start() {
        render()
    }

    fun destroy() {
        renderJob?.cancel()
        actionJob?.cancel()
        countdownTimers.values.forEach(CountDownTimer::cancel)
        countdownTimers.clear()
        rowsState.clear()
        inputs.clear()
        toggles.clear()
        errors.clear()
        buttonLabels.clear()
        buttonEnabled.clear()
        buttonCountdown.clear()
        loading.value = false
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
            if (showLoading) loading.value = true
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
                loading.value = false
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
                if (rowsState.isEmpty()) {
                    showRenderError()
                } else {
                    fragment.context?.toastOnUi(R.string.login_ui_v2_render_error)
                    errors?.let(::applyErrors)
                }
                return@launch
            }
            collectForm()
            stateJson = candidateState
            buildState(rows, result.getOrThrow().second)
            errors?.let(::applyErrors)
        }
    }

    private fun showRenderError() {
        rowsState.clear()
        inputs.clear()
        toggles.clear()
        buttonLabels.clear()
        buttonEnabled.clear()
        buttonCountdown.clear()
        renderError.value = true
    }

    private fun buildState(rows: List<RowUi>, stored: Map<String, String>) {
        rowsState.clear()
        inputs.clear()
        toggles.clear()
        errors.clear()
        buttonLabels.clear()
        buttonEnabled.clear()
        buttonCountdown.clear()
        rows.forEach { row ->
            when (row.type) {
                RowUi.Type.text -> addField(row, stored, password = false)
                RowUi.Type.password -> addField(row, stored, password = true)
                RowUi.Type.label -> rowsState.add(row)
                RowUi.Type.select -> addSelect(row, stored)
                RowUi.Type.toggle -> addToggle(row, stored)
                RowUi.Type.button -> addButton(row)
            }
        }
        buttonCountdown.forEach { (action, left) ->
            if (left > 0) applyCountdown(action, left)
        }
    }

    private fun addField(row: RowUi, stored: Map<String, String>, password: Boolean) {
        val key = requireNotNull(row.key)
        inputs[key] = LoginUiV2.resolveFieldValue(row.value, sessionValues[key], stored[key]).orEmpty()
        rowsState.add(row)
    }

    private fun addSelect(row: RowUi, stored: Map<String, String>) {
        val key = requireNotNull(row.key)
        val options = requireNotNull(row.options)
        val value = LoginUiV2.resolveFieldValue(row.value, sessionValues[key], stored[key])
            ?.takeIf { it in options }
            ?: options.first()
        inputs[key] = value.orEmpty()
        rowsState.add(row)
    }

    private fun addButton(row: RowUi) {
        val action = requireNotNull(row.action)
        buttonLabels[action] = row.name
        buttonEnabled[action] = true
        rowsState.add(row)
    }

    private fun addToggle(row: RowUi, stored: Map<String, String>) {
        val key = requireNotNull(row.key)
        toggles[key] = LoginUiV2.resolveFieldValue(
            row.value,
            sessionValues[key],
            stored[key],
        ) == "true"
        rowsState.add(row)
    }

    /** 汇总当前表单（动作前取草稿用）。 */
    private fun collectForm(): Map<String, String> {
        val form = linkedMapOf<String, String>()
        inputs.forEach { (key, value) -> form[key] = value }
        toggles.forEach { (key, checked) -> form[key] = checked.toString() }
        sessionValues.putAll(form)
        return form
    }

    /** 暴露给宿主：登录动作前收集草稿。 */
    fun collectDraft(): Map<String, String> = collectForm()

    private fun clearErrors() {
        errors.clear()
    }

    private fun applyErrors(errors: Map<String, String>) {
        errors.forEach { (key, message) ->
            if (inputs.containsKey(key) || toggles.containsKey(key)) {
                this.errors[key] = message
            } else {
                fragment.context?.toastOnUi(message)
            }
        }
    }

    /** 文本 / 下拉字段本地改值。 */
    fun onFieldChange(key: String, value: String) {
        inputs[key] = value
    }

    /** 开关切换：若带 action 则派发动作。 */
    fun onToggleChange(row: RowUi, checked: Boolean) {
        val key = requireNotNull(row.key)
        toggles[key] = checked
        row.action?.let { dispatch(it, null) }
    }

    /** 暴露给宿主：动作按钮点击入口。 */
    fun submitAction(action: String, countdownSeconds: Int?) = dispatch(action, countdownSeconds)

    private fun dispatch(action: String, countdownSeconds: Int?) {
        if (renderJob?.isActive == true ||
            actionJob?.isActive == true ||
            buttonCountdown.getOrDefault(action, 0) > 0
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
            val errorMap = command.error.orEmpty()
            if (command.close) {
                fragment.dismissAllowingStateLoss()
                return@launch
            }
            val nextState = command.stateJson
            if (nextState == null) {
                setActionEnabled(action, true)
            }
            if (errorMap.isEmpty() && countdownSeconds != null && countdownSeconds > 0) {
                startCountdown(action, countdownSeconds)
            }
            if (nextState == null) {
                applyErrors(errorMap)
            } else {
                render(nextState, errorMap, action)
            }
        }
    }

    private fun setActionEnabled(action: String, enabled: Boolean) {
        rowsState.forEach { row ->
            row.action?.let { act ->
                if (row.type == RowUi.Type.toggle) buttonEnabled[act] = enabled
            }
        }
        buttonEnabled[action] = enabled && buttonCountdown.getOrDefault(action, 0) <= 0
    }

    private fun startCountdown(action: String, seconds: Int) {
        countdownTimers.remove(action)?.cancel()
        buttonCountdown[action] = seconds
        applyCountdown(action, seconds)
        countdownTimers[action] = object : CountDownTimer(seconds * 1000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val left = ((millisUntilFinished + 999) / 1000).toInt()
                buttonCountdown[action] = left
                applyCountdown(action, left)
            }

            override fun onFinish() {
                countdownTimers.remove(action)
                buttonCountdown.remove(action)
                buttonEnabled[action] = true
            }
        }.apply { start() }
    }

    private fun applyCountdown(action: String, left: Int) {
        buttonCountdown[action] = left
        buttonEnabled[action] = false
    }
}
