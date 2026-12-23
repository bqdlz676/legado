package io.legado.app.ui.book.import.local

import android.net.Uri
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.CheckBox
import android.widget.LinearLayout
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.activity.compose.setContent
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.legado.app.R
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.book.cacheLocalUri
import io.legado.app.help.book.removeLocalUriCache
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import io.legado.app.model.localBook.LocalBook
import io.legado.app.ui.book.import.BaseImportBookActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.SelectActionBar
import io.legado.app.utils.ArchiveUtils
import io.legado.app.utils.FileDoc
import io.legado.app.utils.dpToPx
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.isUri
import io.legado.app.utils.launch
import io.legado.app.utils.putPrefInt
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 导入本地书籍界面。
 *
 * 〔换皮口径〕界面层改为 ink 风格 Compose（[ImportBookInkScreen]），导入业务逻辑、ViewModel 方法、
 * 回调与 Intent 结果一律沿用原路径；选择集 / 列表内容由 Activity 持有，Screen 只渲染与回传点击。
 */
class ImportBookActivity : BaseImportBookActivity<ImportBookViewModel>(),
    PopupMenu.OnMenuItemClickListener,
    ImportBookAdapter.CallBack,
    SelectActionBar.CallBack {

    override val viewModel by viewModels<ImportBookViewModel>()

    // ── Compose 持有态（业务状态仍归 Activity；旧 Adapter 退役，选择集本地维护）──
    private val docs = mutableStateListOf<ImportBook>()
    private val selected = HashSet<ImportBook>()
    private var selectionTick by mutableStateOf(0)
    private var docsTick by mutableStateOf(0)
    private var sortTick by mutableStateOf(0)
    private var pathText by mutableStateOf("")
    private var canPop by mutableStateOf(false)
    private var scanning by mutableStateOf(false)
    private var rootMissing by mutableStateOf(false)
    private var query by mutableStateOf("")

    private var scanDocJob: Job? = null
    private var startReadJob: Job? = null
    private var isRecursiveScan = false

    private val selectFolder = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            AppConfig.importBookPath = uri.toString()
            initRootDoc(true)
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        onBackPressedDispatcher.addCallback(this) {
            if (!goBackDir()) {
                finish()
            }
        }
        setContent {
            ImportBookInkScreen(
                docs = docs,
                selected = selected,
                selectionTick = selectionTick,
                docsTick = docsTick,
                sortTick = sortTick,
                pathText = pathText,
                canPop = canPop,
                scanning = scanning,
                rootMissing = rootMissing,
                sort = viewModel.sort,
                query = query,
                labels = ImportBookInkLabels(
                    title = "导入书籍",
                    searchHint = getString(R.string.screen) + " • " + getString(R.string.local_book),
                    emptyMessage = getString(R.string.empty_msg_import_book),
                    emptyDir = "当前目录暂无书籍",
                    scanningText = "正在扫描子目录…",
                    addToBookshelf = getString(R.string.add_to_bookshelf),
                    goBack = getString(R.string.go_back),
                    selectFolder = getString(R.string.select_folder),
                    scanFolder = getString(R.string.scan_folder),
                    sortName = getString(R.string.sort_by_name),
                    sortSize = getString(R.string.sort_by_size),
                    sortTime = getString(R.string.sort_by_time),
                    fileNameRule = getString(R.string.import_file_name),
                    savePath = getString(R.string.local_book_save_path),
                    delete = getString(R.string.delete),
                    revert = getString(R.string.revert_selection),
                    selectAll = getString(R.string.select_all),
                    shelfBadge = "已在书架",
                ),
                onQueryChange = {
                    query = it
                    onSearchTextChange(it)
                },
                onBack = {
                    if (!goBackDir()) finish()
                },
                onPopDir = { goBackDir() },
                onPickFolder = { selectFolder.launch() },
                onScanFolder = { scanFolder() },
                onSort = { upSort(it) },
                onFileNameRule = { alertImportFileName() },
                onSavePath = { showSavePathDialog() },
                onRowClick = { rowClick(it) },
                onSelectAll = { selectAll(it) },
                onRevertSelection = { revertSelection() },
                onDeleteSelection = { deleteSelection() },
                onAddToBookshelf = { onClickSelectBarMainAction() },
            )
        }
        lifecycleScope.launch {
            initData()
            if (setBookStorage() && AppConfig.importBookPath.isNullOrBlank()) {
                AppConfig.importBookPath = AppConfig.defaultBookTreeUri
            }
            initRootDoc()
        }
    }

    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.import_book, menu)
        return super.onCompatCreateOptionsMenu(menu)
    }

    override fun onMenuOpened(featureId: Int, menu: Menu): Boolean {
        menu.findItem(R.id.menu_sort_name)?.isChecked = viewModel.sort == 0
        menu.findItem(R.id.menu_sort_size)?.isChecked = viewModel.sort == 1
        menu.findItem(R.id.menu_sort_time)?.isChecked = viewModel.sort == 2
        return super.onMenuOpened(featureId, menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_select_folder -> selectFolder.launch()
            R.id.menu_scan_folder -> scanFolder()
            R.id.menu_import_file_name -> alertImportFileName()
            R.id.menu_local_book_save_path -> showSavePathDialog()
            R.id.menu_sort_name -> upSort(0)
            R.id.menu_sort_size -> upSort(1)
            R.id.menu_sort_time -> upSort(2)
        }
        return super.onCompatOptionsItemSelected(item)
    }

    override fun onMenuItemClick(item: MenuItem?): Boolean {
        when (item?.itemId) {
            R.id.menu_del_selection -> deleteSelection()
        }
        return false
    }

    override fun selectAll(selectAll: Boolean) {
        if (selectAll) {
            docs.forEach {
                if (!it.isDir && !it.isOnBookShelf) {
                    selected.add(it)
                }
            }
        } else {
            selected.clear()
        }
        selectionTick++
    }

    override fun revertSelection() {
        docs.forEach {
            if (!it.isDir && !it.isOnBookShelf) {
                if (selected.contains(it)) {
                    selected.remove(it)
                } else {
                    selected.add(it)
                }
            }
        }
        selectionTick++
    }

    override fun onClickSelectBarMainAction() {
        val selectedList = HashSet(selected)
        val groupName = (viewModel.subDocs.lastOrNull() ?: viewModel.rootDoc)?.name
        if (selectedList.size < 2 || isRecursiveScan || groupName.isNullOrBlank()) {
            addToBookshelf(selectedList)
            return
        }
        lifecycleScope.launch(IO) {
            val canAddGroup = appDb.bookGroupDao.canAddGroup
            withContext(Main) {
                alertDirectoryGroup(selectedList, groupName, canAddGroup)
            }
        }
    }

    private fun addToBookshelf(selected: HashSet<ImportBook>, groupName: String? = null) {
        viewModel.addToBookshelf(selected, groupName) { importedUris ->
            selected.filter { it.file.uri in importedUris }.forEach {
                it.isOnBookShelf = true
            }
            this.selected.clear()
            selectionTick++
            docsTick++
        }
    }

    private fun alertDirectoryGroup(
        selected: HashSet<ImportBook>,
        groupName: String,
        canAddGroup: Boolean,
    ) {
        val checkBox = CheckBox(this).apply {
            setText(R.string.import_directory_group)
            isEnabled = canAddGroup
        }
        val view = LinearLayout(this).apply {
            setPadding(16.dpToPx(), 0, 16.dpToPx(), 0)
            addView(checkBox)
        }
        val dialog = alert(
            titleResource = R.string.import_directory_group_title,
            messageResource = if (canAddGroup) null else R.string.book_group_limit,
        ) {
            setCancelable(false)
            customView { view }
            okButton {
                addToBookshelf(selected, groupName.takeIf { checkBox.isChecked })
            }
            cancelButton {
                addToBookshelf(selected)
            }
        }
        if (!canAddGroup) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
        }
    }

    private fun initData() {
        viewModel.dataFlowStart = {
            initRootDoc()
        }
        lifecycleScope.launch {
            viewModel.dataFlow.conflate().collect { list ->
                docs.clear()
                docs.addAll(list)
                docsTick++
                rootMissing = false
            }
        }
    }

    private fun initRootDoc(changedFolder: Boolean = false) {
        if (viewModel.rootDoc != null && !changedFolder) {
            upPath()
        } else {
            val lastPath = AppConfig.importBookPath
            if (lastPath.isNullOrBlank()) {
                rootMissing = true
                selectFolder.launch()
            } else {
                val rootUri = if (lastPath.isUri()) {
                    lastPath.toUri()
                } else {
                    Uri.fromFile(File(lastPath))
                }
                when {
                    rootUri.isContentScheme() -> initRootPath(rootUri)
                    else -> initRootPath(rootUri.path!!)
                }
            }
        }
    }

    private fun initRootPath(rootUri: Uri) {
        kotlin.runCatching {
            val doc = DocumentFile.fromTreeUri(this, rootUri)
            if (doc == null || doc.name.isNullOrEmpty() || !doc.isDirectory) {
                rootMissing = true
                selectFolder.launch()
            } else {
                viewModel.subDocs.clear()
                viewModel.rootDoc = FileDoc.fromDocumentFile(doc)
                upPath()
            }
        }.onFailure {
            rootMissing = true
            selectFolder.launch()
        }
    }

    private fun initRootPath(path: String) {
        rootMissing = true
        PermissionsCompat.Builder()
            .addPermissions(*Permissions.Group.STORAGE)
            .rationale(R.string.tip_perm_request_storage)
            .onGranted {
                kotlin.runCatching {
                    val file = File(path)
                    if (!file.isDirectory) {
                        rootMissing = true
                        selectFolder.launch()
                    } else {
                        viewModel.subDocs.clear()
                        viewModel.rootDoc = FileDoc.fromFile(file)
                        upPath()
                    }
                }.onFailure {
                    rootMissing = true
                    selectFolder.launch()
                }
            }
            .request()
    }

    private fun upSort(sort: Int) {
        viewModel.sort = sort
        putPrefInt(PreferKey.localBookImportSort, sort)
        sortTick++
        if (scanDocJob?.isActive != true) {
            viewModel.dataCallback?.upAdapter()
        }
    }

    @Synchronized
    private fun upPath() {
        canPop = viewModel.subDocs.isNotEmpty()
        viewModel.rootDoc?.let {
            scanDocJob?.cancel()
            upDocs(it)
        }
    }

    private fun upDocs(rootDoc: FileDoc) {
        isRecursiveScan = false
        rootMissing = false
        var path = rootDoc.name + File.separator
        var lastDoc = rootDoc
        for (doc in viewModel.subDocs) {
            lastDoc = doc
            path = path + doc.name + File.separator
        }
        pathText = path
        selected.clear()
        selectionTick++
        docs.clear()
        docsTick++
        viewModel.loadDoc(lastDoc)
    }

    /**
     * 扫描当前文件夹及所有子文件夹
     */
    private fun scanFolder() {
        viewModel.rootDoc?.let { doc ->
            isRecursiveScan = true
            docs.clear()
            docsTick++
            val lastDoc = viewModel.subDocs.lastOrNull() ?: doc
            scanning = true
            scanDocJob?.cancel()
            scanDocJob = lifecycleScope.launch(IO) {
                viewModel.scanDoc(lastDoc)
                withContext(Main) {
                    scanning = false
                }
            }
        }
    }

    private fun alertImportFileName() {
        alert(R.string.import_file_name) {
            setMessage("""使用js处理文件名变量src，将书名作者分别赋值到变量name author""")
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "js"
                editView.setText(AppConfig.bookImportFileName)
            }
            customView { alertBinding.root }
            okButton {
                AppConfig.bookImportFileName = alertBinding.editView.text?.toString()
            }
            cancelButton()
        }
    }

    /** 书籍保存位置对话框：沿用原 AlertDialog 分支，选择目录走既有 [localBookTreeSelect] 契约。 */
    private fun showSavePathDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.local_book_save_path)
            .setMessage(AppConfig.defaultBookTreeUri ?: File(filesDir, "books").path)
            .setPositiveButton(R.string.select_folder) { _, _ ->
                localBookTreeSelect.launch {
                    title = getString(R.string.local_book_save_path)
                    mode = HandleFileContract.DIR_SYS
                }
            }
            .setNegativeButton(R.string.shared_local_books_private) { _, _ ->
                AppConfig.defaultBookTreeUri = Uri.fromFile(File(filesDir, "books")).toString()
            }
            .show()
    }

    @Synchronized
    override fun nextDoc(fileDoc: FileDoc) {
        viewModel.subDocs.add(fileDoc)
        upPath()
    }

    @Synchronized
    private fun goBackDir(): Boolean {
        return if (viewModel.subDocs.isNotEmpty()) {
            viewModel.subDocs.removeAt(viewModel.subDocs.lastIndex)
            upPath()
            true
        } else {
            false
        }
    }

    override fun onSearchTextChange(newText: String?) {
        viewModel.updateCallBackFlow(newText)
    }

    override fun upCountView() {
        // 选择栏计数由 Compose 侧按当前列表与选中集推导，此处保留接口占位。
    }

    /** 单行点击分流：目录进入；未入架文件切换选中；已在书架点击进入阅读。 */
    private fun rowClick(item: ImportBook) {
        when {
            item.isDir -> nextDoc(item.file)
            !item.isOnBookShelf -> {
                if (!selected.contains(item)) {
                    selected.add(item)
                } else {
                    selected.remove(item)
                }
                selectionTick++
            }
            else -> startRead(item.file)
        }
    }

    /** 删除选中条目：走既有 ViewModel 删除回调，完成后从列表移除并清空选中。 */
    private fun deleteSelection() {
        if (selected.isEmpty()) return
        viewModel.deleteDoc(HashSet(selected)) {
            docs.removeAll { it in selected }
            selected.clear()
            selectionTick++
            docsTick++
        }
    }

    override fun startRead(fileDoc: FileDoc) {
        if (!ArchiveUtils.isArchive(fileDoc.name)) {
            if (startReadJob?.isActive == true) return
            startReadJob = lifecycleScope.launch(IO) {
                val filePath = fileDoc.toString()
                val book = appDb.bookDao.getBook(filePath)
                    ?: appDb.bookDao.getBookByFileName(fileDoc.name)
                    ?: return@launch
                LocalBook.withParserCacheInvalidated(
                    book.bookUrl,
                    book.originName,
                ) {
                    book.removeLocalUriCache()
                    book.cacheLocalUri(fileDoc.uri)
                }
                withContext(Main) {
                    if (!isFinishing && !isDestroyed) {
                        startReadBook(book)
                    }
                }
            }
        } else {
            onArchiveFileClick(fileDoc)
        }
    }

}
