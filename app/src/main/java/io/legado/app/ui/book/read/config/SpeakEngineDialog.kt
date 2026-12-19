package io.legado.app.ui.book.read.config

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.HttpTTS
import io.legado.app.help.SourceSharePassphrase
import io.legado.app.help.config.AppConfig
import io.legado.app.help.source.clearSharedGlobalState
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.sourceSharePassphraseButton
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.ui.association.ImportHttpTtsDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.utils.ACache
import io.legado.app.utils.FileUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.isJsonObject
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.setLayout
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.io.File

internal fun HttpTTS.hasLoginCapability(): Boolean {
    return !loginUrl.isNullOrBlank() || !loginUi.isNullOrBlank()
}

internal fun HttpTTS.shouldOpenLoginOnSelection(): Boolean {
    return hasLoginCapability()
}

/**
 * tts 引擎管理（旧 `dialog_recycler_view.xml` / `ItemHttpTtsBinding` 链已替换为
 * Compose [SpeakEnginePanel]）。
 *
 * 对外口径保留：系统默认 + 系统引擎 + HttpTTS 条目单选；本书落 `ReadBook.book.ttsEngine`、
 * 通用落 `AppConfig.ttsEngine`；新增 / 编辑 / 删除 / 本地导入 / 网络导入 / 导出单条 /
 * 导出全部 / 清缓存 / 登录跳转动作链不变；[CallBack.upSpeakEngineSummary] 回调时机不变。
 */
class SpeakEngineDialog() : BaseDialogFragment(R.layout.dialog_recycler_view) {

    private val viewModel: SpeakEngineViewModel by viewModels()
    private var ttsEngine: String? = ReadAloud.ttsEngine
    private val ttsUrlKey = "ttsUrlKey"
    private val callBack: CallBack? get() = parentFragment as? CallBack

    private val importDocResult = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            showDialogFragment(ImportHttpTtsDialog(uri.toString()))
        }
    }
    private val exportDirResult = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            val url = uri.toString()
            alert(R.string.export_success) {
                if (url.isAbsUrl()) {
                    setMessage(io.legado.app.help.DirectLinkUpload.getSummary())
                    sourceSharePassphraseButton(
                        layoutInflater,
                        url,
                        SourceSharePassphrase.Type.TTS_RULE,
                    )
                }
                val alertBinding = io.legado.app.databinding.DialogEditTextBinding.inflate(layoutInflater).apply {
                    editView.hint = getString(R.string.path)
                    editView.setText(url)
                }
                customView { alertBinding.root }
                okButton {
                    requireContext().sendToClip(url)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.9f)
    }

    // 旧 ToolBar + RecyclerView + 适配器 View 树已由 ComposeView 替换，无遗留初始化；
    // 抽象成员仍需实现以闭合 BaseDialogFragment 契约。
    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = ComposeView(requireContext())
        view.setContent {
            var httpTtsList by remember { mutableStateOf<List<HttpTTS>>(emptyList()) }
            var selectedTts by remember { mutableStateOf(ttsEngine) }

            androidx.compose.runtime.LaunchedEffect(Unit) {
                appDb.httpTTSDao.flowAll()
                    .catch {
                        AppLog.put("朗读引擎界面获取数据失败\n${it.localizedMessage}", it)
                    }
                    .flowOn(IO)
                    .conflate()
                    .collect { httpTtsList = it }
            }

            // 条目映射只随 HTTP 引擎表 / 系统引擎清单变化；按键 remember，避免每次重组都重建 buildList。
            val entries = remember(httpTtsList, viewModel.sysEngines) { buildEntries(httpTtsList) }
            SpeakEnginePanel(
                title = getString(R.string.speak_engine),
                entries = entries,
                selectedKey = resolveKey(selectedTts),
                onSelect = { entry ->
                    when {
                        entry.httpTts != null -> {
                            upTts(entry.httpTts.id.toString())
                            selectedTts = ttsEngine
                            if (entry.httpTts.shouldOpenLoginOnSelection()) {
                                startActivity<SourceLoginActivity> {
                                    putExtra("type", "httpTts")
                                    putExtra("key", entry.httpTts.id.toString())
                                }
                            }
                        }

                        entry.key.isEmpty() -> {
                            upTts(GSON.toJson(SelectItem("系统默认", "")))
                            selectedTts = ttsEngine
                        }

                        else -> {
                            upTts(GSON.toJson(SelectItem(entry.label, entry.key)))
                            selectedTts = ttsEngine
                        }
                    }
                },
                onAdd = { showDialogFragment<HttpTtsEditDialog>() },
                onEdit = { httpTts -> showDialogFragment(HttpTtsEditDialog(httpTts.id)) },
                onDelete = { httpTts ->
                    alert(R.string.draw) {
                        setMessage(getString(R.string.sure_del) + "\n" + httpTts.name)
                        noButton()
                        yesButton {
                            httpTts.clearSharedGlobalState()
                            appDb.httpTTSDao.delete(httpTts)
                        }
                    }
                },
                onImportLocal = {
                    importDocResult.launch {
                        mode = HandleFileContract.FILE
                        allowExtensions = arrayOf("txt", "json")
                    }
                },
                onImportOnline = { importAlert() },
                onExportAll = {
                    exportDirResult.launch {
                        mode = HandleFileContract.EXPORT
                        fileData = HandleFileContract.FileData(
                            "httpTts.json",
                            GSON.toJson(httpTtsList).toByteArray(),
                            "application/json"
                        )
                    }
                },
                onExportOne = { httpTts ->
                    exportDirResult.launch {
                        mode = HandleFileContract.EXPORT
                        fileData = HandleFileContract.FileData(
                            "httpTts_${httpTts.name}.json",
                            GSON.toJson(httpTts).toByteArray(),
                            "application/json"
                        )
                    }
                },
                onClearCache = { clearCache() },
                onPickBook = {
                    ReadBook.book?.setTtsEngine(ttsEngine)
                    callBack?.upSpeakEngineSummary()
                    ReadAloud.upReadAloudClass()
                    dismissAllowingStateLoss()
                },
                onPickGeneral = {
                    ReadBook.book?.setTtsEngine(null)
                    AppConfig.ttsEngine = ttsEngine
                    callBack?.upSpeakEngineSummary()
                    ReadAloud.upReadAloudClass()
                    dismissAllowingStateLoss()
                },
                onDismiss = { dismissAllowingStateLoss() },
            )
        }
        return view
    }

    private fun buildEntries(httpTtsList: List<HttpTTS>): List<SpeakEngineEntry> {
        val sysEngines = viewModel.sysEngines
        return buildList {
            add(SpeakEngineEntry(key = "", label = "系统默认"))
            sysEngines.forEach { engine ->
                add(SpeakEngineEntry(key = engine.name, label = engine.label))
            }
            httpTtsList.forEach { httpTts ->
                add(SpeakEngineEntry(key = httpTts.id.toString(), label = httpTts.name, httpTts = httpTts))
            }
        }
    }

    private fun resolveKey(tts: String?): String {
        if (tts.isNullOrBlank()) return ""
        if (tts.isJsonObject()) {
            return GSON.fromJsonObject<SelectItem<String>>(tts).getOrNull()?.value ?: ""
        }
        return tts
    }

    private fun upTts(tts: String) {
        ttsEngine = tts
    }

    private fun clearCache() {
        execute {
            ReadAloud.upReadAloudClass()
            val ttsFolderPath = "${requireContext().cacheDir.absolutePath}${File.separator}httpTTS${File.separator}"
            FileUtils.listDirsAndFiles(ttsFolderPath)?.forEach {
                FileUtils.delete(it.absolutePath)
            }
            toastOnUi(R.string.clear_cache_success)
        }
    }

    private fun importAlert() {
        val aCache = ACache.get(cacheDir = false)
        val cacheUrls: MutableList<String> = aCache
            .getAsString(ttsUrlKey)
            ?.splitNotBlank(",")
            ?.toMutableList() ?: mutableListOf()
        alert(R.string.import_on_line) {
            val alertBinding = io.legado.app.databinding.DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "url"
                editView.setFilterValues(cacheUrls)
                editView.delCallBack = {
                    cacheUrls.remove(it)
                    aCache.put(ttsUrlKey, cacheUrls.joinToString(","))
                }
            }
            customView { alertBinding.root }
            okButton {
                alertBinding.editView.text?.toString()?.let { url ->
                    if (url.isAbsUrl() && !cacheUrls.contains(url)) {
                        cacheUrls.add(0, url)
                        aCache.put(ttsUrlKey, cacheUrls.joinToString(","))
                    }
                    showDialogFragment(ImportHttpTtsDialog(url))
                }
            }
        }
    }

    interface CallBack {
        fun upSpeakEngineSummary()
    }

}
