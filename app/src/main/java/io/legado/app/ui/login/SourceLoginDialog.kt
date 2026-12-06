package io.legado.app.ui.login

import android.annotation.SuppressLint
import android.content.DialogInterface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.script.rhino.runScriptWithContext
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.BaseSource
import io.legado.app.data.entities.rule.RowUi
import io.legado.app.data.entities.rule.RowUi.Type
import io.legado.app.model.jsSource.JsSourceEngine
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkSwitch
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolRow
import io.legado.app.ui.components.ToolTextField
import io.legado.app.ui.components.ToolTopBar
import io.legado.app.utils.GSON
import io.legado.app.utils.buildMainHandler
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.openUrl
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx

/**
 * 落文 · 书源 / 订阅源登录弹窗（C8 Compose 自绘壳）。
 *
 * 旧实现为 `BaseDialogFragment` + `dialog_login.xml` + 多套 Item Binding；迁移后壳只做宿主与生命周期，
 * 表单由 Compose 状态单向渲染。v1（RowUi 静态表单）与 v2（[SourceLoginV2Delegate] 状态委托）两条机器口径不变。
 */
class SourceLoginDialog : DialogFragment(), SourceLoginJsExtensions.Callback {

    private val viewModel by activityViewModels<SourceLoginViewModel>()

    private var lastClickTime: Long = 0
    private var oKToClose = false
    private var rowUis: List<RowUi> = emptyList()
    private val rowUiName = arrayListOf<String>()
    private var hasChange = false
    private var loginUrl: String? = null
    private var renderJob: Job? = null
    private var isRenderingLoginUi = false
    private var isLoginUiV2 = false
    private var v2Delegate: SourceLoginV2Delegate? = null

    private val sourceLoginJsExtensions by lazy {
        SourceLoginJsExtensions(
            activity as? androidx.appcompat.app.AppCompatActivity,
            viewModel.source,
            viewModel.bookType,
            this
        )
    }

    // v1 Compose 状态：行定义 / 各类型字段当前值 / JS 回写标签与提示。
    private val stateRows = mutableStateListOf<RowUi>()
    private val stateInputs = mutableStateMapOf<String, String>()
    private val stateSelects = mutableStateMapOf<String, String>()
    private val stateToggles = mutableStateMapOf<String, String>()
    private val stateLabels = mutableStateMapOf<String, String>()
    private val stateHints = mutableStateMapOf<String, String>()
    private val passwordVisible = mutableStateMapOf<String, Boolean>()

    private val loading = mutableStateOf(false)
    private val renderError = mutableStateOf(false)
    private val headerDialogOpen = mutableStateOf(false)
    private val clearInfoConfirmOpen = mutableStateOf(false)
    private val selectingRow = mutableStateOf<RowUi?>(null)

    private var initHandler = false
    private val handler by lazy {
        initHandler = true
        buildMainHandler()
    }

    override fun upUiData(data: Map<String, Any?>?) {
        try {
            activity?.runOnUiThread {
                handleUpUiData(data)
            }
        } catch (e: Exception) {
            AppLog.put("upLoginData Error: " + e.localizedMessage, e)
        }
    }

    override fun reUiView(deltaUp: Boolean) {
        activity?.runOnUiThread {
            handleReUiView(deltaUp)
        }
    }

    private fun handleReUiView(deltaUp: Boolean) {
        val source = viewModel.source ?: return
        val loginUiStr = source.loginUi ?: return
        val codeStr = source.getLoginUiJs()
        if (codeStr != null) {
            hasChange = true
            renderLoginUi(source, codeStr, deltaUp, installMenu = false)
        } else {
            cancelLoginUiRender()
            rowUis = loginUi(loginUiStr).orEmpty()
            renderRows(source, rowUis, deltaUp)
        }
    }

    @SuppressLint("SetTextI18n")
    private fun handleUpUiData(data: Map<String, Any?>?) {
        hasChange = true
        if (data == null) {
            val newLoginInfo: MutableMap<String, String> = mutableMapOf()
            rowUis.forEach { rowUi ->
                val default = rowUi.default
                when (rowUi.type) {
                    Type.text, Type.password -> {
                        val value = default ?: ""
                        newLoginInfo[rowUi.name] = value
                        stateInputs[rowUi.name] = value
                    }

                    Type.button -> stateLabels[rowUi.name] = rowUi.viewName ?: rowUi.name

                    Type.toggle -> {
                        val char = default ?: run {
                            val chars = rowUi.chars?.filterNotNull() ?: listOf("chars is null")
                            chars.getOrNull(0) ?: ""
                        }
                        newLoginInfo[rowUi.name] = char
                        stateToggles[rowUi.name] = char
                    }

                    Type.select -> {
                        val chars = rowUi.chars?.filterNotNull() ?: listOf("chars", "is null")
                        val index = chars.indexOf(default)
                        newLoginInfo[rowUi.name] = default ?: run { chars.getOrNull(0) ?: "" }
                        stateSelects[rowUi.name] = chars.getOrNull(index) ?: chars.firstOrNull().orEmpty()
                    }

                    else -> {}
                }
            }
            viewModel.loginInfo = newLoginInfo
            return
        }
        val loginInfo = viewModel.loginInfo
        data.forEach { (key, value) ->
            val value = value?.toString()
            val index = rowUiName.indexOf(key)
            if (index != -1) {
                val rowUi = rowUis.getOrNull(index) ?: return@forEach
                val value = value ?: rowUi.default
                when (rowUi.type) {
                    Type.text, Type.password -> {
                        val value = value ?: ""
                        loginInfo[rowUi.name] = value
                        stateInputs[rowUi.name] = value
                    }

                    Type.button -> stateLabels[rowUi.name] = value ?: rowUi.viewName ?: key

                    Type.toggle -> {
                        val char = value ?: run {
                            val chars = rowUi.chars?.filterNotNull() ?: listOf("chars is null")
                            chars.getOrNull(0) ?: ""
                        }
                        loginInfo[rowUi.name] = char
                        stateToggles[rowUi.name] = char
                    }

                    Type.select -> {
                        val items = rowUi.chars?.filterNotNull() ?: listOf("chars", "is null")
                        stateSelects[rowUi.name] =
                            items.indexOf(value).let { items.getOrNull(it) ?: items.firstOrNull().orEmpty() }
                    }

                    else -> {}
                }
            } else {
                loginInfo[key] = value ?: ""
            }
        }
    }

    suspend fun evalUiJs(jsStr: String): String? {
        return evalUiJsResult(jsStr).getOrNull()
    }

    private suspend fun evalUiJsResult(jsStr: String): Result<String> {
        val source = viewModel.source
            ?: return Result.failure(IllegalStateException("Missing login source"))
        val loginJS = loginUrl ?: ""
        val result = rowUis.takeIf { it.isNotEmpty() }?.let {
            getLoginData(it)
        } ?: viewModel.loginInfo.toMutableMap()
        return evaluateLoginUiScript(
            block = {
                runScriptWithContext {
                    JsSourceEngine.normalizeJsResult(
                        source.evalJS("$loginJS\n$jsStr") {
                            put("result", result)
                            put("book", viewModel.book)
                            put("chapter", viewModel.chapter)
                        }
                    ).orEmpty()
                }
            },
            onFailure = { error ->
                AppLog.put(
                    source.getTag() + " loginUi err:" +
                        (error.localizedMessage ?: error.toString()),
                    error,
                )
            },
        )
    }

    fun loginUi(json: String?): List<RowUi>? {
        return parseLoginUi(json).getOrNull()
    }

    private fun parseLoginUi(json: String?): Result<List<RowUi>> {
        return GSON.fromJsonArray<RowUi>(json).onFailure {
            AppLog.put("loginUi json parse err:" + it.localizedMessage, it)
        }
    }

    private fun renderRows(source: BaseSource, rows: List<RowUi>?, deltaUp: Boolean) {
        val loginInfo = viewModel.loginInfo
        if (!deltaUp) {
            stateRows.clear()
            stateInputs.clear()
            stateSelects.clear()
            stateToggles.clear()
            stateLabels.clear()
            stateHints.clear()
            rowUiName.clear()
        }
        rows?.forEach { rowUi ->
            val type = rowUi.type
            val name = rowUi.name
            if (!deltaUp) rowUiName.add(name)
            when (type) {
                Type.text, Type.password -> {
                    stateInputs.putIfAbsent(name, loginInfo[name] ?: rowUi.default.orEmpty())
                    stateRows.add(rowUi)
                    evalLabelOrHintAsync(source, rowUi, isHint = true)
                }

                Type.select -> {
                    val chars = rowUi.chars?.filterNotNull() ?: listOf("chars", "is null")
                    val infoV = loginInfo[name]
                    val char = if (infoV.isNullOrEmpty()) {
                        hasChange = true
                        rowUi.default ?: chars.firstOrNull().orEmpty()
                    } else infoV
                    loginInfo[name] = char
                    stateSelects.putIfAbsent(name, char)
                    stateRows.add(rowUi)
                    evalLabelOrHintAsync(source, rowUi, isHint = true)
                }

                Type.button -> {
                    stateLabels.putIfAbsent(name, rowUi.viewName ?: name)
                    stateRows.add(rowUi)
                    evalLabelOrHintAsync(source, rowUi, isHint = false)
                }

                Type.toggle -> {
                    val chars = rowUi.chars?.filterNotNull() ?: listOf("chars is null")
                    val infoV = loginInfo[name]
                    val char = if (infoV.isNullOrEmpty()) {
                        hasChange = true
                        rowUi.default ?: chars.firstOrNull().orEmpty()
                    } else infoV
                    loginInfo[name] = char
                    stateToggles.putIfAbsent(name, char)
                    stateRows.add(rowUi)
                    evalLabelOrHintAsync(source, rowUi, isHint = false)
                }

                else -> stateRows.add(rowUi)
            }
        }
        if (deltaUp && rows != null) {
            if (stateRows.size > rows.size) {
                repeat(stateRows.size - rows.size) { stateRows.removeAt(rows.size) }
            }
            if (rowUiName.size > rows.size) {
                rowUiName.subList(rows.size, rowUiName.size).clear()
            }
        }
    }

    /** viewName 为 JS 表达式时异步求值回写标签 / 提示；引号字面量直接取内层文本。 */
    private fun evalLabelOrHintAsync(source: BaseSource, rowUi: RowUi, isHint: Boolean) {
        val viewName = rowUi.viewName ?: return
        if (viewName.length in 3..19 && viewName.first() == '\'' && viewName.last() == '\'') {
            val literal = viewName.substring(1, viewName.length - 1)
            if (isHint) stateHints[rowUi.name] = literal else stateLabels[rowUi.name] = literal
            return
        }
        lifecycleScope.launch(IO) {
            val result = runCatching { evalUiJs(viewName) }.getOrNull()
            withContext(Main) {
                val text = if (result.isNullOrEmpty()) "null" else result
                if (isHint) stateHints[rowUi.name] = text else stateLabels[rowUi.name] = text
            }
        }
    }

    private fun buttonUi(source: BaseSource, rows: List<RowUi>?) {
        renderRows(source, rows, false)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val source = viewModel.source
        loginUrl = source?.getLoginJs()
        val loginUiStr = source?.loginUi
        isLoginUiV2 = source?.isLoginUiV2() == true
        if (isLoginUiV2) {
            v2Delegate = SourceLoginV2Delegate(
                this,
                source!!,
                viewModel.book,
                viewModel.chapter,
            )
        } else {
            val codeStr = source?.getLoginUiJs()
            if (codeStr != null) {
                renderLoginUi(source, codeStr, deltaUp = false, installMenu = true)
            } else {
                rowUis = loginUi(loginUiStr).orEmpty()
                buttonUi(source!!, rowUis)
            }
        }
        v2Delegate?.start()

        return ComposeView(requireContext()).apply {
            setContent {
                val title = source?.let { getString(R.string.login_source, it.getTag()) }
                    ?: getString(R.string.login)
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(ComponentTokens.bgPage),
                ) {
                    ToolTopBar(
                        title = title,
                        onBack = { dismissAllowingStateLoss() },
                        actions = buildToolbarActions(source),
                    )
                    FormContent(source)
                }
                HeaderDialog()
                ClearInfoConfirmDialog()
                SelectPickerDialog()
            }
        }
    }

    private fun buildToolbarActions(source: BaseSource?): List<ToolAction> {
        if (source == null) return emptyList()
        val actions = mutableListOf<ToolAction>()
        if (!isLoginUiV2) {
            actions.add(
                ToolAction(
                    getString(R.string.ok),
                    onClick = {
                        oKToClose = true
                        login(source)
                    },
                    enabled = !isRenderingLoginUi && rowUis.isNotEmpty(),
                ),
            )
        }
        actions.add(
            ToolAction(getString(R.string.login_header)).copy(
                onClick = { headerDialogOpen.value = true },
            ),
        )
        actions.add(ToolAction(getString(R.string.delete), onClick = { source.removeLoginHeader() }))
        actions.add(ToolAction(getString(R.string.clear_login_info), onClick = {
            clearInfoConfirmOpen.value = true
        }, danger = true))
        actions.add(ToolAction(getString(R.string.log), onClick = { showDialogFragment<AppLogDialog>() }))
        return actions
    }

    @androidx.compose.runtime.Composable
    private fun FormContent(source: BaseSource?) {
        when {
            loading.value -> CenterMessage(getString(R.string.loading))
            renderError.value -> CenterMessage(getString(R.string.login_ui_v2_render_error))
            isLoginUiV2 -> V2Form()
            else -> V1Form(source)
        }
    }

    @androidx.compose.runtime.Composable
    private fun CenterMessage(text: String) {
        Column(
            Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                text,
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 14.sp),
            )
        }
    }

    @androidx.compose.runtime.Composable
    private fun V1Form(source: BaseSource?) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            stateRows.forEach { row ->
                when (row.type) {
                    Type.text -> V1TextField(row, password = false)
                    Type.password -> V1TextField(row, password = true)
                    Type.select -> V1Select(row)
                    Type.button -> V1Button(row)
                    Type.toggle -> V1Toggle(row)
                    Type.label -> LabelRow(row)
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun LabelRow(row: RowUi) {
        BasicText(
            stateLabels[row.name] ?: row.name,
            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp),
            modifier = Modifier.padding(vertical = 6.dp),
        )
    }

    @androidx.compose.runtime.Composable
    private fun V1TextField(row: RowUi, password: Boolean) {
        val name = row.name
        val value = stateInputs[name] ?: row.default.orEmpty()
        val visible = passwordVisible[name] ?: false
        ToolTextField(
            label = stateHints[name] ?: name,
            value = value,
            onChange = { next ->
                stateInputs[name] = next
                hasChange = true
                row.action?.let { jsStr -> scheduleAction(sourceRef(), jsStr, name) }
            },
            modifier = Modifier.fillMaxWidth(),
            trailing = if (password) {
                {
                    Box(
                        Modifier
                            .clickable { passwordVisible[name] = !visible }
                            .padding(horizontal = 8.dp),
                    ) {
                        BasicText(
                            if (visible) "隐藏" else "显示",
                            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                        )
                    }
                }
            } else null,
        )
    }

    @androidx.compose.runtime.Composable
    private fun V1Select(row: RowUi) {
        val name = row.name
        val chars = row.chars?.filterNotNull() ?: listOf("chars", "is null")
        val current = stateSelects[name] ?: chars.firstOrNull().orEmpty()
        ToolRow(onClick = { selectingRow.value = row }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    stateHints[name] ?: name,
                    style = TextStyle(color = ComponentTokens.stoneBlue, fontSize = 13.sp),
                    modifier = Modifier.weight(1f),
                )
                BasicText(
                    current,
                    style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp),
                )
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun V1Button(row: RowUi) {
        val label = stateLabels[row.name] ?: row.name
        Box(
            Modifier.combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { handleButtonClick(sourceRef(), row.action, row.name, false) },
                onLongClick = { handleButtonClick(sourceRef(), row.action, row.name, true) },
            ),
        ) {
            InkButton(label, {}, modifier = Modifier.fillMaxWidth())
        }
    }

    @androidx.compose.runtime.Composable
    private fun V1Toggle(row: RowUi) {
        val name = row.name
        val chars = row.chars?.filterNotNull() ?: listOf("chars is null")
        val char = stateToggles[name] ?: chars.firstOrNull().orEmpty()
        val justifyRight = row.style?.layout_justifySelf == "right"
        val label = stateLabels[name] ?: name
        val text = if (justifyRight) label + char else char + label
        ToolRow(onClick = { cycleToggle(row, false) }, onLongClick = { cycleToggle(row, true) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text,
                    style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp),
                    modifier = Modifier.weight(1f),
                )
                InkSwitch(
                    checked = char == chars.getOrNull(1) ?: char,
                    onToggle = { cycleToggle(row, false) },
                )
            }
        }
    }

    private fun cycleToggle(row: RowUi, isLongClick: Boolean) {
        val name = row.name
        val chars = row.chars?.filterNotNull() ?: listOf("chars is null")
        val currentIndex = chars.indexOf(stateToggles[name])
        val nextIndex = (currentIndex + 1) % chars.size
        val next = chars.getOrNull(nextIndex) ?: ""
        hasChange = true
        viewModel.loginInfo[name] = next
        stateToggles[name] = next
        handleButtonClick(sourceRef(), row.action, name, isLongClick)
    }

    @androidx.compose.runtime.Composable
    private fun V2Form() {
        val delegate = v2Delegate ?: return
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            delegate.rowsState.forEach { row ->
                when (row.type) {
                    Type.text -> V2Field(delegate, row, password = false)
                    Type.password -> V2Field(delegate, row, password = true)
                    Type.select -> V2Select(delegate, row)
                    Type.button -> V2Button(delegate, row)
                    Type.toggle -> V2Toggle(delegate, row)
                    Type.label -> LabelRow(row)
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun V2Field(delegate: SourceLoginV2Delegate, row: RowUi, password: Boolean) {
        val key = requireNotNull(row.key)
        val value = delegate.inputs[key].orEmpty()
        val visible = passwordVisible[key] ?: false
        ToolTextField(
            label = row.name,
            value = value,
            onChange = { delegate.onFieldChange(key, it) },
            modifier = Modifier.fillMaxWidth(),
            trailing = if (password) {
                {
                    Box(
                        Modifier
                            .clickable { passwordVisible[key] = !visible }
                            .padding(horizontal = 8.dp),
                    ) {
                        BasicText(
                            if (visible) "隐藏" else "显示",
                            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                        )
                    }
                }
            } else null,
        )
        delegate.errors[key]?.let { error ->
            BasicText(
                error,
                style = TextStyle(color = ComponentTokens.textAccent, fontSize = 12.sp),
                modifier = Modifier.padding(start = 14.dp),
            )
        }
    }

    @androidx.compose.runtime.Composable
    private fun V2Select(delegate: SourceLoginV2Delegate, row: RowUi) {
        val key = requireNotNull(row.key)
        val options = requireNotNull(row.options)
        val current = delegate.inputs[key].orEmpty()
        ToolRow(onClick = { selectingRow.value = row }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    row.name,
                    style = TextStyle(color = ComponentTokens.stoneBlue, fontSize = 13.sp),
                    modifier = Modifier.weight(1f),
                )
                BasicText(
                    current,
                    style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp),
                )
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun V2Button(delegate: SourceLoginV2Delegate, row: RowUi) {
        val action = requireNotNull(row.action)
        val countdown = delegate.buttonCountdown[action] ?: 0
        val enabled = (delegate.buttonEnabled[action] ?: true) && countdown <= 0
        val label = if (countdown > 0) "${row.name} (${countdown}s)" else row.name
        InkButton(
            label,
            onClick = { delegate.submitAction(action, row.countdown) },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }

    @androidx.compose.runtime.Composable
    private fun V2Toggle(delegate: SourceLoginV2Delegate, row: RowUi) {
        val key = requireNotNull(row.key)
        val checked = delegate.toggles[key] ?: false
        ToolRow(onClick = { delegate.onToggleChange(row, !checked) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    row.name,
                    style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp),
                    modifier = Modifier.weight(1f),
                )
                InkSwitch(checked = checked, onToggle = { delegate.onToggleChange(row, it) })
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun DialogShell(
        title: String,
        onDismiss: () -> Unit,
        content: @Composable () -> Unit,
    ) {
        androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(ComponentTokens.bgSurface)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BasicText(
                    title,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 17.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                content()
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun HeaderDialog() {
        if (!headerDialogOpen.value) return
        val source = viewModel.source
        val header = source?.getLoginHeader()?.takeIf { it.isNotBlank() }
        DialogShell(getString(R.string.login_header), { headerDialogOpen.value = false }) {
            BasicText(
                header ?: getString(R.string.empty),
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 14.sp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                InkButton(
                    getString(R.string.cancel),
                    { headerDialogOpen.value = false },
                    variant = InkButtonVariant.GHOST,
                )
                Spacer(Modifier.width(8.dp))
                InkButton(
                    getString(R.string.copy_text),
                    {
                        header?.let { appCtx.sendToClip(it) }
                        headerDialogOpen.value = false
                    },
                )
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun ClearInfoConfirmDialog() {
        if (!clearInfoConfirmOpen.value) return
        val source = viewModel.source
        DialogShell(getString(R.string.clear_login_info), { clearInfoConfirmOpen.value = false }) {
            BasicText(
                getString(R.string.sure_del),
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 14.sp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                InkButton(
                    getString(R.string.cancel),
                    { clearInfoConfirmOpen.value = false },
                    variant = InkButtonVariant.GHOST,
                )
                Spacer(Modifier.width(8.dp))
                InkButton(
                    getString(R.string.confirm),
                    {
                        source?.removeLoginInfo()
                        source?.removeLoginHeader()
                        viewModel.loginInfo.clear()
                        oKToClose = true
                        context?.toastOnUi(R.string.success)
                        clearInfoConfirmOpen.value = false
                        dismiss()
                    },
                )
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun SelectPickerDialog() {
        val row = selectingRow.value ?: return
        val options: List<String> = if (isLoginUiV2) {
            requireNotNull(row.options)
        } else {
            row.chars?.filterNotNull() ?: emptyList()
        }
        DialogShell(row.name, { selectingRow.value = null }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { option ->
                    ToolRow(onClick = {
                        if (isLoginUiV2) {
                            v2Delegate?.onFieldChange(requireNotNull(row.key), option)
                        } else {
                            stateSelects[row.name] = option
                            viewModel.loginInfo[row.name] = option
                            row.action?.let { jsStr ->
                                handleButtonClick(sourceRef(), jsStr, row.name, false)
                            }
                        }
                        selectingRow.value = null
                    }) {
                        BasicText(
                            option,
                            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp),
                        )
                    }
                }
            }
        }
    }

    private fun sourceRef(): BaseSource? = viewModel.source

    /** 文本变化后 600ms 防抖派发动作，口径同旧 TextWatcher。 */
    private fun scheduleAction(source: BaseSource?, jsStr: String, name: String) {
        val runnable = Runnable { handleButtonClick(source, jsStr, name, false) }
        handler.removeCallbacks(runnable)
        handler.postDelayed(runnable, 600)
    }

    private fun renderLoginUi(
        source: BaseSource,
        codeStr: String,
        deltaUp: Boolean,
        installMenu: Boolean,
    ) {
        renderJob?.cancel()
        isRenderingLoginUi = true
        loading.value = true
        renderJob = lifecycleScope.launch(Main) {
            val renderedRowsResult = withContext(IO) {
                evalUiJsResult(codeStr).fold(
                    onSuccess = ::parseLoginUi,
                    onFailure = { Result.failure(it) },
                )
            }
            ensureActive()
            isRenderingLoginUi = false
            renderJob = null
            loading.value = false
            val renderDecision = resolveLoginUiRender(rowUis, renderedRowsResult)
            if (!renderDecision.shouldApply) return@launch
            val renderedRows = requireNotNull(renderDecision.value)
            rowUis = renderedRows
            if (installMenu) {
                buttonUi(source, renderedRows)
            } else {
                renderRows(source, renderedRows, deltaUp)
            }
        }
    }

    private fun cancelLoginUiRender() {
        renderJob?.cancel()
        renderJob = null
        isRenderingLoginUi = false
        loading.value = false
    }

    override fun onDestroyView() {
        v2Delegate?.destroy()
        v2Delegate = null
        renderJob?.cancel()
        renderJob = null
        isRenderingLoginUi = false
        super.onDestroyView()
    }

    private fun handleButtonClick(source: BaseSource?, action: String?, name: String, isLongClick: Boolean) {
        lifecycleScope.launch(IO) {
            if (source == null) return@launch
            if (action.isAbsUrl()) {
                context?.openUrl(action!!)
            } else if (action != null) {
                val buttonFunctionJS = action
                val loginJS = loginUrl ?: return@launch
                kotlin.runCatching {
                    runScriptWithContext {
                        source.evalJS("$loginJS\n$buttonFunctionJS") {
                            put("java", sourceLoginJsExtensions)
                            put("result", getLoginData(rowUis))
                            put("book", viewModel.book)
                            put("chapter", viewModel.chapter)
                            put("isLongClick", isLongClick)
                        }
                    }
                }.onFailure { e ->
                    ensureActive()
                    AppLog.put("LoginUI Button $name JavaScript error", e)
                }
            }
        }
    }

    private fun getLoginData(rowUis: List<RowUi>?): MutableMap<String, String> {
        val loginData = hashMapOf<String, String>()
        rowUis?.forEach { rowUi ->
            when (rowUi.type) {
                Type.text, Type.password -> {
                    loginData[rowUi.name] = stateInputs[rowUi.name] ?: rowUi.default ?: ""
                }

                Type.select -> stateSelects[rowUi.name]?.let { loginData[rowUi.name] = it }
                Type.toggle -> stateToggles[rowUi.name]?.let { loginData[rowUi.name] = it }

                else -> {}
            }
        }
        return viewModel.loginInfo.toMutableMap().apply { putAll(loginData) }
    }

    private fun login(source: BaseSource) {
        val loginData = getLoginData(rowUis)
        lifecycleScope.launch(IO) {
            if (loginData.isEmpty()) {
                source.removeLoginInfo()
                withContext(Main) { dismiss() }
            } else if (source.putLoginInfo(GSON.toJson(loginData))) {
                try {
                    val loginJS = loginUrl
                    if (!loginJS.isNullOrBlank()) {
                        val buttonFunctionJS = "if (typeof login=='function'){ login.apply(this); } else { throw('Function login not implements!!!') }"
                        runScriptWithContext {
                            source.evalJS("$loginJS\n$buttonFunctionJS") {
                                put("java", sourceLoginJsExtensions)
                                put("result", loginData)
                                put("book", viewModel.book)
                                put("chapter", viewModel.chapter)
                                put("isLongClick", false)
                            }
                        }
                    }
                    context?.toastOnUi(R.string.success)
                    withContext(Main) { dismiss() }
                } catch (e: Exception) {
                    AppLog.put("登录出错\n${e.localizedMessage}", e)
                    context?.toastOnUi("登录出错\n${e.localizedMessage}")
                    e.printOnDebug()
                }
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        if (!isLoginUiV2 && !oKToClose && hasChange) {
            val loginInfo = viewModel.loginInfo
            if (loginInfo.isEmpty()) {
                viewModel.source?.removeLoginInfo()
            } else {
                viewModel.source?.putLoginInfo(GSON.toJson(loginInfo))
            }
        }
        if (initHandler) {
            handler.removeCallbacksAndMessages(null)
        }
        super.onDismiss(dialog)
        activity?.finish()
    }
}
