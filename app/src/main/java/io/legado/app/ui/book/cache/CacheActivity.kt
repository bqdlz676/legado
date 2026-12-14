package io.legado.app.ui.book.cache

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import com.google.android.material.textfield.TextInputLayout
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppConst.charsets
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.constant.IntentAction
import io.legado.app.data.AppDatabase
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookGroup
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.databinding.DialogSelectSectionExportBinding
import io.legado.app.help.book.getExportFileName
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.tryParesExportFileName
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.model.CacheBook
import io.legado.app.service.ExportBookService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.cache.CacheActions
import io.legado.app.ui.book.cache.CacheLabels
import io.legado.app.ui.book.cache.CacheScreen
import io.legado.app.ui.book.cache.CacheUiState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.ACache
import io.legado.app.utils.FileDoc
import io.legado.app.utils.checkWrite
import io.legado.app.utils.cnCompare
import io.legado.app.utils.enableCustomExport
import io.legado.app.utils.flowWithLifecycleAndDatabaseChange
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.observeEvent
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startService
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.verificationField
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import kotlin.math.max

/**
 * 离线缓存管理页宿主（旧 View 九页 Compose 壳）。
 *
 * 业务链路原样保留：书目 / 分组数据流、批量与单本起停、导出契约、章节自定义导出、文件名 /
 * 格式 / 编码配置、事件总线刷新、导出进度与消息回传；文件 / 数据库操作实现不随画面搬迁。
 * 画面层由 [CacheScreen] 自绘；类名与 Manifest 入口保持不变。
 */
class CacheActivity : VMBaseActivity<ViewBinding, CacheViewModel>(),
    CacheAdapter.CallBack {

    override val viewModel by viewModels<CacheViewModel>()

    override val isComposeContentView = true

    private val exportBookPathKey = "exportBookPath"
    private val exportTypes = arrayListOf("txt", "epub", "pdf")
    private var booksFlowJob: Job? = null
    private val groupList = mutableStateListOf<BookGroup>()
    private var groupId: Long = -1

    // ── 画面快照：值取自数据流 / Service / ViewModel 真值，本类不另立画面状态 ──
    private val booksState = mutableStateListOf<Book>()
    private var subtitleState by mutableStateOf("")
    private var cacheRunningState by mutableStateOf(CacheBook.isRun)
    private var loadingState by mutableStateOf(true)
    private var confirmPendingAll by mutableStateOf(false)
    private var pendingAll = false
    private var revisionState by mutableLongStateOf(0)

    private val exportDir = registerForActivityResult(HandleFileContract()) { result ->
        var isReadyPath = false
        var dirPath = ""
        result.uri?.let { uri ->
            if (uri.isContentScheme()) {
                ACache.get().put(exportBookPathKey, uri.toString())
                dirPath = uri.toString()
                isReadyPath = true
            } else {
                uri.path?.let { path ->
                    ACache.get().put(exportBookPathKey, path)
                    dirPath = path
                    isReadyPath = true
                }
            }
        }
        if (!isReadyPath) {
            return@registerForActivityResult
        }
        if (enableCustomExport()) {// 启用自定义导出 and 导出类型为Epub
            configExportSection(dirPath, result.requestCode)
        } else {
            startExport(dirPath, result.requestCode)
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        groupId = intent.getLongExtra("groupId", -1)
        lifecycleScope.launch {
            subtitleState = withContext(IO) {
                appDb.bookGroupDao.getByID(groupId)?.groupName
                    ?: getString(R.string.no_group)
            }
        }
        initGroupData()
        initBookData()
    }

    override fun renderCompose() {
        setContent {
            CacheScreen(
                state = CacheUiState(
                    title = getString(R.string.offline_cache),
                    subtitle = subtitleState,
                    books = booksState.toList(),
                    groups = groupList.toList(),
                    selectedGroupId = groupId,
                    cacheRunning = cacheRunningState,
                    loading = loadingState,
                    confirmPending = confirmPendingAll,
                    revision = revisionState,
                    cacheChapters = viewModel.cacheChapters,
                    exportProgress = { ExportBookService.exportProgress[it] },
                    exportMsg = { ExportBookService.exportMsg[it] },
                ),
                labels = CacheLabels(
                    emptyMessage = getString(R.string.no_book),
                    export = getString(R.string.export),
                    authorShow = getString(R.string.author_show, ""),
                    localBook = getString(R.string.local_book),
                    downloadCount = getString(R.string.download_count),
                    loading = getString(R.string.loading),
                    confirmTitle = getString(R.string.draw),
                    confirmMessage = getString(R.string.sure_cache_book),
                    confirmYes = getString(R.string.ok),
                    confirmNo = getString(R.string.cancel),
                    startLabel = getString(R.string.download_start),
                    stopLabel = getString(R.string.stop),
                    group = getString(R.string.group),
                    overflow = getString(R.string.menu),
                ),
                actions = CacheActions(
                    onBack = { onBackPressedDispatcher.onBackPressed() },
                    onToggleAfterCurrent = ::startDownloadAfterCurrent,
                    onToggleAll = ::startDownloadAll,
                    onExportAll = ::exportAll,
                    onRowToggle = ::toggleBook,
                    onRowExport = ::export,
                    onGroupSelect = ::selectGroup,
                    onExportFolder = { selectExportFolder(-1) },
                    onExportFileName = ::alertExportFileName,
                    onExportType = ::showExportTypeConfig,
                    onExportCharset = ::showCharsetConfig,
                    onToggleReplace = { AppConfig.exportUseReplace = !AppConfig.exportUseReplace },
                    onToggleCustomExport = { AppConfig.enableCustomExport = !AppConfig.enableCustomExport },
                    onToggleWebDav = { AppConfig.exportToWebDav = !AppConfig.exportToWebDav },
                    onToggleNoChapterName = { AppConfig.exportNoChapterName = !AppConfig.exportNoChapterName },
                    onTogglePicsFile = { AppConfig.exportPictureFile = !AppConfig.exportPictureFile },
                    onToggleParallel = { AppConfig.parallelExportBook = !AppConfig.parallelExportBook },
                    onOpenLog = { showDialogFragment<AppLogDialog>() },
                    onConfirmYes = ::confirmBulkCache,
                    onConfirmDismiss = { confirmPendingAll = false },
                ),
                menuActions = buildMenuActions(),
            )
        }
    }

    /** 溢出菜单条目：旧 options menu 逐条承接；勾选态由 AppConfig 真值解析到标签。 */
    private fun buildMenuActions(): List<ToolAction> = listOf(
        ToolAction(
            label = getString(R.string.menu_download_after),
            onClick = ::startDownloadAfterCurrent,
        ),
        ToolAction(
            label = getString(R.string.menu_download_all),
            onClick = ::startDownloadAll,
        ),
        ToolAction(
            label = getString(R.string.export_all),
            onClick = ::exportAll,
        ),
        ToolAction(
            label = checkableLabel(AppConfig.exportUseReplace, R.string.replace_purify),
            onClick = { AppConfig.exportUseReplace = !AppConfig.exportUseReplace },
        ),
        ToolAction(
            label = checkableLabel(
                AppConfig.enableCustomExport,
                R.string.custom_export_section,
            ),
            onClick = { AppConfig.enableCustomExport = !AppConfig.enableCustomExport },
        ),
        ToolAction(
            label = checkableLabel(AppConfig.exportToWebDav, R.string.export_to_web_dav),
            onClick = { AppConfig.exportToWebDav = !AppConfig.exportToWebDav },
        ),
        ToolAction(
            label = checkableLabel(
                AppConfig.exportNoChapterName,
                R.string.export_no_chapter_name,
            ),
            onClick = { AppConfig.exportNoChapterName = !AppConfig.exportNoChapterName },
        ),
        ToolAction(
            label = checkableLabel(AppConfig.exportPictureFile, R.string.export_pics_file),
            onClick = { AppConfig.exportPictureFile = !AppConfig.exportPictureFile },
        ),
        ToolAction(
            label = checkableLabel(AppConfig.parallelExportBook, R.string.parallel_export_book),
            onClick = { AppConfig.parallelExportBook = !AppConfig.parallelExportBook },
        ),
        ToolAction(
            label = getString(R.string.export_folder),
            onClick = { selectExportFolder(-1) },
        ),
        ToolAction(
            label = getString(R.string.export_file_name),
            onClick = ::alertExportFileName,
        ),
        ToolAction(
            label = "${getString(R.string.export_type)}(${getTypeName()})",
            onClick = ::showExportTypeConfig,
        ),
        ToolAction(
            label = "${getString(R.string.export_charset)}(${AppConfig.exportCharset})",
            onClick = ::showCharsetConfig,
        ),
        ToolAction(
            label = getString(R.string.log),
            onClick = { showDialogFragment<AppLogDialog>() },
        ),
    )

    private fun checkableLabel(checked: Boolean, resId: Int): String =
        if (checked) "✓ ${getString(resId)}" else getString(resId)

    private fun initBookData() {
        booksFlowJob?.cancel()
        booksFlowJob = lifecycleScope.launch {
            appDb.bookDao.flowByGroup(groupId).map { books ->
                val booksDownload = books.filter {
                    !it.isAudio
                }
                when (AppConfig.getBookSortByGroupId(groupId)) {
                    1 -> booksDownload.sortedByDescending { it.latestChapterTime }
                    2 -> booksDownload.sortedWith { o1, o2 ->
                        o1.name.cnCompare(o2.name)
                    }

                    3 -> booksDownload.sortedBy { it.order }
                    4 -> booksDownload.sortedByDescending {
                        max(it.latestChapterTime, it.durChapterTime)
                    }

                    else -> booksDownload.sortedByDescending { it.durChapterTime }
                }
            }.flowWithLifecycleAndDatabaseChange(
                lifecycle, table = AppDatabase.BOOK_TABLE_NAME
            ).catch {
                AppLog.put("缓存管理界面获取书籍列表失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect { books ->
                booksState.clear()
                booksState.addAll(books)
                loadingState = false
                viewModel.loadCacheFiles(books)
            }
        }
    }

    @SuppressLint("NotifyDataSetChanged")
    private fun initGroupData() {
        lifecycleScope.launch {
            appDb.bookGroupDao.flowAll().catch {
                AppLog.put("缓存管理界面获取分组数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect {
                groupList.clear()
                groupList.addAll(it)
            }
        }
    }

    private fun selectGroup(groupId: Long) {
        this.groupId = groupId
        subtitleState = groupList.firstOrNull { it.groupId == groupId }?.groupName
            ?: getString(R.string.no_group)
        initBookData()
    }

    private fun startDownloadAfterCurrent() {
        if (!CacheBook.isRun) {
            confirmPendingAll = true
            pendingAll = false
        } else {
            CacheBook.stop(this)
            cacheRunningState = false
        }
    }

    private fun startDownloadAll() {
        if (!CacheBook.isRun) {
            confirmPendingAll = true
            pendingAll = true
        } else {
            CacheBook.stop(this)
            cacheRunningState = false
        }
    }

    /** 确认档：承接旧 `sureCacheBook` 确认框，确认后按待执行口径批量起停。 */
    private fun confirmBulkCache() {
        confirmPendingAll = false
        val all = pendingAll
        booksState.toList().forEach { book ->
            if (all) {
                CacheBook.start(this, book, 0, book.lastChapterIndex)
            } else {
                CacheBook.start(this, book, book.durChapterIndex, book.lastChapterIndex)
            }
        }
        cacheRunningState = CacheBook.isRun
    }

    private fun toggleBook(book: Book) {
        CacheBook.cacheBookMap[book.bookUrl]?.let {
            if (!it.isStop()) {
                CacheBook.remove(this, book.bookUrl)
            } else {
                CacheBook.start(this, book, 0, book.lastChapterIndex)
            }
        } ?: CacheBook.start(this, book, 0, book.lastChapterIndex)
    }

    private fun notifyItemChanged(bookUrl: String) {
        revisionState++
    }

    override fun observeLiveBus() {
        viewModel.upAdapterLiveData.observe(this) {
            notifyItemChanged(it)
        }
        observeEvent<String>(EventBus.EXPORT_BOOK) {
            notifyItemChanged(it)
        }
        observeEvent<String>(EventBus.UP_DOWNLOAD) {
            notifyItemChanged(it)
        }
        observeEvent<String>(EventBus.UP_DOWNLOAD_STATE) {
            cacheRunningState = CacheBook.isRun
        }
        observeEvent<Pair<Book, BookChapter>>(EventBus.SAVE_CONTENT) { (book, chapter) ->
            viewModel.cacheChapters[book.bookUrl]?.add(chapter.url)
            notifyItemChanged(book.bookUrl)
        }
    }

    override fun export(position: Int) {
        val path = ACache.get().getAsString(exportBookPathKey)
        lifecycleScope.launch {
            if (path.isNullOrEmpty() ||
                withContext(IO) { !FileDoc.fromDir(path).checkWrite() }
            ) {
                selectExportFolder(position)
            } else if (enableCustomExport()) {// 启用自定义导出 and 导出类型为Epub
                configExportSection(path, position)
            } else {
                startExport(path, position)
            }
        }
    }

    private fun exportAll() {
        val path = ACache.get().getAsString(exportBookPathKey)
        if (path.isNullOrEmpty()) {
            selectExportFolder(-10)
        } else {
            startExport(path, -10)
        }
    }

    /**
     * 配置自定义导出对话框
     *
     * @param path  导出路径
     * @param position  book位置
     * @author Discut
     * @since 1.0.0
     */
    private fun configExportSection(path: String, position: Int) {

        val alertBinding = DialogSelectSectionExportBinding.inflate(layoutInflater)
            .apply {
                fun verifyExportFileNameJsStr(js: String): Boolean {
                    return tryParesExportFileName(js) && etEpubFilename.text.toString()
                        .isNotEmpty()
                }

                fun enableLyEtEpubFilenameIcon() {
                    lyEtEpubFilename.endIconMode = TextInputLayout.END_ICON_CUSTOM
                    lyEtEpubFilename.setEndIconOnClickListener {
                        booksState.getOrNull(position)?.run {
                            lyEtEpubFilename.helperText =
                                if (verifyExportFileNameJsStr(etEpubFilename.text.toString()))
                                    "${resources.getString(R.string.result_analyzed)}: ${
                                        getExportFileName(
                                            "epub",
                                            1,
                                            etEpubFilename.text.toString()
                                        )
                                    }"
                                else "Error"
                        } ?: run {
                            lyEtEpubFilename.helperText = "Error"
                            AppLog.put("未找到书籍，position is $position")
                        }
                    }
                }
                etEpubSize.setText("1")
                // lyEtEpubFilename.endIconMode = TextInputLayout.END_ICON_NONE
                etEpubFilename.text?.append(AppConfig.episodeExportFileName)
                // 存储解析文件名的jsStr
                etEpubFilename.let {
                    it.setOnFocusChangeListener { _, hasFocus ->
                        if (hasFocus)
                            return@setOnFocusChangeListener
                        it.text?.run {
                            if (verifyExportFileNameJsStr(toString())) {
                                AppConfig.episodeExportFileName = toString()
                            }
                        }
                    }
                }
                tvAllExport.setOnClickListener {
                    cbAllExport.callOnClick()
                }
                tvSelectExport.setOnClickListener {
                    cbSelectExport.callOnClick()
                }
                cbSelectExport.onCheckedChangeListener = { _, isChecked ->
                    if (isChecked) {
                        etEpubSize.isEnabled = true
                        etInputScope.isEnabled = true
                        etEpubFilename.isEnabled = true
                        enableLyEtEpubFilenameIcon()
                        cbAllExport.isChecked = false
                    }
                }
                cbAllExport.onCheckedChangeListener = { _, isChecked ->
                    if (isChecked) {
                        etEpubSize.isEnabled = false
                        etInputScope.isEnabled = false
                        etEpubFilename.isEnabled = false
                        lyEtEpubFilename.endIconMode = TextInputLayout.END_ICON_NONE
                        cbSelectExport.isChecked = false
                    }
                }

                etInputScope.onFocusChangeListener =
                    View.OnFocusChangeListener { _, hasFocus ->
                        if (hasFocus) {
                            etInputScope.hint = "1-5,8,10-18"
                        } else {
                            etInputScope.hint = ""
                        }
                    }

                // 默认选择自定义导出
                cbSelectExport.callOnClick()
            }
        val alertDialog = alert(titleResource = R.string.select_section_export) {
            customView { alertBinding.root }
            positiveButton(R.string.ok)
            cancelButton()
        }
        alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            alertBinding.apply {
                if (cbAllExport.isChecked) {
                    startExport(path, position)
                    alertDialog.hide()
                    return@apply
                }
                val epubScope = etInputScope.text.toString()
                if (!verificationField(epubScope)) {
                    etInputScope.error = appCtx.getString(R.string.error_scope_input)//"请输入正确的范围"
                    return@apply
                }
                etInputScope.error = null
                val epubSize = etEpubSize.text.toString().toIntOrNull() ?: 1
                booksState.getOrNull(position)?.let { book ->
                    startService<ExportBookService> {
                        action = IntentAction.start
                        putExtra("bookUrl", book.bookUrl)
                        putExtra("exportType", "epub")
                        putExtra("exportPath", path)
                        putExtra("epubSize", epubSize)
                        putExtra("epubScope", epubScope)
                    }
                }
                alertDialog.hide()
            }
        }
    }

    private fun selectExportFolder(exportPosition: Int) {
        val default = arrayListOf<SelectItem<Int>>()
        val path = ACache.get().getAsString(exportBookPathKey)
        if (!path.isNullOrEmpty()) {
            default.add(SelectItem(path, -1))
        }
        exportDir.launch {
            otherActions = default
            requestCode = exportPosition
        }
    }

    private fun startExport(path: String, exportPosition: Int) {
        val exportType = when (AppConfig.exportType) {
            1 -> "epub"
            2 -> "pdf"
            else -> "txt"
        }
        if (exportPosition == -10) {
            if (booksState.isNotEmpty()) {
                booksState.forEach { book ->
                    startService<ExportBookService> {
                        action = IntentAction.start
                        putExtra("bookUrl", book.bookUrl)
                        putExtra("exportType", exportType)
                        putExtra("exportPath", path)
                    }
                }
            } else {
                toastOnUi(R.string.no_book)
            }
        } else if (exportPosition >= 0) {
            booksState.getOrNull(exportPosition)?.let { book ->
                startService<ExportBookService> {
                    action = IntentAction.start
                    putExtra("bookUrl", book.bookUrl)
                    putExtra("exportType", exportType)
                    putExtra("exportPath", path)
                }
            }
        }
    }

    @SuppressLint("SetTextI18n")
    private fun alertExportFileName() {
        alert(R.string.export_file_name) {
            val message = "Variable: name, author."
            setMessage(message)
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "file name js"
                editView.setText(AppConfig.bookExportFileName)
            }
            customView { alertBinding.root }
            okButton {
                AppConfig.bookExportFileName = alertBinding.editView.text?.toString()
            }
            cancelButton()
        }
    }

    private fun getTypeName(): String {
        return exportTypes.getOrElse(AppConfig.exportType) {
            exportTypes[0]
        }
    }

    private fun showExportTypeConfig() {
        selector(R.string.export_type, exportTypes) { _, i ->
            AppConfig.exportType = i
        }
    }

    private fun showCharsetConfig() {
        alert(R.string.set_charset) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "charset name"
                editView.setFilterValues(charsets)
                editView.setText(AppConfig.exportCharset)
            }
            customView { alertBinding.root }
            okButton {
                AppConfig.exportCharset = alertBinding.editView.text?.toString() ?: "UTF-8"
            }
            cancelButton()
        }
    }

    override val cacheChapters: HashMap<String, HashSet<String>>
        get() = viewModel.cacheChapters

    override fun exportProgress(bookUrl: String): Int? {
        return ExportBookService.exportProgress[bookUrl]
    }

    override fun exportMsg(bookUrl: String): String? {
        return ExportBookService.exportMsg[bookUrl]
    }
}
