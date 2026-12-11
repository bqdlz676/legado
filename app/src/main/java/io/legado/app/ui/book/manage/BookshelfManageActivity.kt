package io.legado.app.ui.book.manage

import android.os.Bundle
import android.widget.CheckBox
import android.widget.LinearLayout
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSource
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.DirectLinkUpload
import io.legado.app.help.book.isLocal
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.AutoTask
import io.legado.app.ui.book.group.GroupManageDialog
import io.legado.app.ui.book.group.GroupSelectDialog
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.main.filterBooksForTocUpdate
import io.legado.app.ui.components.SelectionAction
import io.legado.app.ui.components.SelectionState
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.utils.CronSchedule
import io.legado.app.utils.cnCompare
import io.legado.app.utils.dpToPx
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.postEvent
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * 书架批量管理（落文 Compose 壳宿主）。
 *
 * 多选 / 批量换源 / 批量分组 / 批量删除 / 启停更新 / 清缓存 / 封面持久化与恢复 /
 * 区间全选 / 目录更新 / 更新任务创建的业务行为原样保留；数据流仍走 [BookshelfManageViewModel]。
 * 旧 RecyclerView + [BookAdapter] + XML 布局保留在仓内作 legacy 壳，画面层由
 * [BookshelfManageScreen] 自绘；类名与 Manifest 入口不变。
 *
 * 批量换源：复用既有批次链路 [BookshelfManageViewModel.changeSource]（内部走 core `WebBook`
 * 检索与共享 `migrateTo` / `replaceBookAfterSourceChange` 落库原语），Compose 层不直连 DAO / 网络。
 */
class BookshelfManageActivity :
    VMBaseActivity<ViewBinding, BookshelfManageViewModel>(),
    SourcePickerDialog.Callback,
    GroupSelectDialog.CallBack {

    override val viewModel by viewModels<BookshelfManageViewModel>()

    override val isComposeContentView = true

    private val booksState = mutableStateListOf<Book>()
    private val groupListState = mutableStateListOf<BookGroup>()
    private var queryState by mutableStateOf("")
    private var titleState by mutableStateOf("")
    private var clickTitleOpensInfo by mutableStateOf(AppConfig.openBookInfoByClickTitle)

    /** 当前分组是否手动排序（sort=3）；仅手动排序开放拖拽排序。 */
    private var manualSort by mutableStateOf(false)

    private val selectionState = SelectionState<Book>(keyOf = { it.bookUrl })

    private val groupRequestCode = 22
    private val addToGroupRequestCode = 34
    private val removeToGroupRequestCode = 42
    private val adapterGroupRequestCode = 12
    private var actionItem: Book? = null
    private var booksFlowJob: Job? = null
    private val waitDialog by lazy { WaitDialog(this) }

    /** 当前选中书卷（按可见列表解析选中键）。 */
    private val selection: List<Book>
        get() = selectionState.selectedOf(booksState)

    private val exportDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            alert(R.string.export_success) {
                if (uri.toString().isAbsUrl()) {
                    setMessage(DirectLinkUpload.getSummary())
                }
                val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                    editView.hint = getString(R.string.path)
                    editView.setText(uri.toString())
                }
                customView { alertBinding.root }
                okButton {
                    sendToClip(uri.toString())
                }
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.groupId = intent.getLongExtra("groupId", -1)
        lifecycleScope.launch {
            viewModel.groupName = withContext(IO) {
                appDb.bookGroupDao.getByID(viewModel.groupId)?.groupName
                    ?: getString(R.string.no_group)
            }
            upTitle()
        }
        initGroupData()
        upBookDataByGroupId()
    }

    override fun observeLiveBus() {
        viewModel.batchChangeSourceState.observe(this) {
            if (it) {
                waitDialog.setText(R.string.change_source_batch)
                waitDialog.show()
            } else {
                waitDialog.dismiss()
            }
        }
        viewModel.batchChangeSourceProcessLiveData.observe(this) {
            waitDialog.setText(it)
        }
        viewModel.batchPersistCoverState.observe(this) {
            if (it) {
                waitDialog.setText(R.string.persist_network_covers)
                waitDialog.show()
            } else {
                waitDialog.dismiss()
            }
        }
        viewModel.batchPersistCoverProcess.observe(this) {
            waitDialog.setText(it)
        }
        waitDialog.setOnCancelListener {
            viewModel.batchChangeSourceCoroutine?.cancel()
            viewModel.batchPersistCoverCoroutine?.cancel()
        }
    }

    override fun renderCompose() {
        setContent {
            BookshelfManageScreen(
                title = titleState,
                books = booksState,
                groups = groupListState,
                currentGroupId = viewModel.groupId,
                selection = selectionState,
                query = queryState,
                onQueryChange = { queryState = it },
                clickTitleOpensInfo = clickTitleOpensInfo,
                topActions = listOf(
                    ToolAction(
                        label = getString(R.string.group_manage),
                        onClick = { showDialogFragment<GroupManageDialog>() },
                    ),
                    ToolAction(
                        label = getString(R.string.export_all_use_book_source),
                        onClick = ::exportAllSources,
                    ),
                    ToolAction(
                        label = getString(R.string.open_book_info_by_click_title),
                        onClick = ::toggleClickTitle,
                    ),
                ),
                onBack = { onBackPressedDispatcher.onBackPressed() },
                onToggleSelect = { selectionState.toggle(it) },
                onOpenBook = ::openBook,
                onDeleteBook = ::deleteBook,
                onEditGroup = { book ->
                    actionItem = book
                    selectGroup(adapterGroupRequestCode, book.group)
                },
                onSwitchGroup = ::switchGroup,
                mainSelectionAction = SelectionAction(
                    id = R.string.move_to_group,
                    label = getString(R.string.move_to_group),
                    onClick = { selectGroup(groupRequestCode, 0) },
                ),
                selectionActions = buildSelectionActions(),
                manualSort = manualSort,
                onReorder = ::persistReorder,
            )
        }
    }

    private fun upTitle() {
        titleState = getString(R.string.screen) + " • " + (viewModel.groupName ?: "")
    }

    private fun initGroupData() {
        lifecycleScope.launch {
            appDb.bookGroupDao.flowAll().catch {
                AppLog.put("书架管理界面获取分组数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect { groups ->
                groupListState.clear()
                groupListState.addAll(groups)
            }
        }
    }

    private fun upBookDataByGroupId() {
        booksFlowJob?.cancel()
        booksFlowJob = lifecycleScope.launch {
            val bookSort = AppConfig.getBookSortByGroupId(viewModel.groupId)
            appDb.bookDao.flowByGroup(viewModel.groupId).map { list ->
                when (bookSort) {
                    1 -> list.sortedByDescending { it.latestChapterTime }
                    2 -> list.sortedWith { o1, o2 -> o1.name.cnCompare(o2.name) }
                    3 -> list.sortedBy { it.order }
                    4 -> list.sortedByDescending {
                        max(it.latestChapterTime, it.durChapterTime)
                    }
                    else -> list.sortedByDescending { it.durChapterTime }
                }
            }.catch {
                AppLog.put("书架管理界面获取书籍列表失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect { list ->
                booksState.clear()
                booksState.addAll(list)
                manualSort = AppConfig.getBookSortByGroupId(viewModel.groupId) == 3
            }
        }
    }

    private fun buildSelectionActions(): List<SelectionAction> = listOf(
        SelectionAction(R.id.menu_del_selection, getString(R.string.delete), danger = true) {
            onSelectionAction(R.id.menu_del_selection)
        },
        SelectionAction(R.id.menu_update_enable, getString(R.string.allow_update)) {
            onSelectionAction(R.id.menu_update_enable)
        },
        SelectionAction(R.id.menu_update_disable, getString(R.string.disable_update)) {
            onSelectionAction(R.id.menu_update_disable)
        },
        SelectionAction(R.id.menu_add_to_group, getString(R.string.add_to_group)) {
            onSelectionAction(R.id.menu_add_to_group)
        },
        SelectionAction(R.id.menu_remove_to_group, getString(R.string.remove_group)) {
            onSelectionAction(R.id.menu_remove_to_group)
        },
        SelectionAction(R.id.menu_change_source, getString(R.string.change_source_batch)) {
            onSelectionAction(R.id.menu_change_source)
        },
        SelectionAction(R.id.menu_clear_cache, getString(R.string.clear_cache)) {
            onSelectionAction(R.id.menu_clear_cache)
        },
        SelectionAction(R.id.menu_persist_covers, getString(R.string.persist_network_covers)) {
            onSelectionAction(R.id.menu_persist_covers)
        },
        SelectionAction(R.id.menu_restore_network_covers, getString(R.string.restore_network_covers)) {
            onSelectionAction(R.id.menu_restore_network_covers)
        },
        SelectionAction(R.id.menu_restore_source_covers, getString(R.string.restore_source_covers)) {
            onSelectionAction(R.id.menu_restore_source_covers)
        },
        SelectionAction(R.id.menu_check_selected_interval, getString(R.string.check_selected_interval)) {
            onSelectionAction(R.id.menu_check_selected_interval)
        },
        SelectionAction(R.id.menu_update_toc, getString(R.string.update_book_info_toc)) {
            onSelectionAction(R.id.menu_update_toc)
        },
        SelectionAction(
            R.id.menu_create_book_update_tasks,
            getString(R.string.create_book_update_task),
        ) { onSelectionAction(R.id.menu_create_book_update_tasks) },
    )

    private fun onSelectionAction(id: Int) = when (id) {
        R.id.menu_del_selection -> alertDelSelection()
        R.id.menu_update_enable -> viewModel.upCanUpdate(selection, true)
        R.id.menu_update_disable -> viewModel.upCanUpdate(selection, false)
        R.id.menu_add_to_group -> selectGroup(addToGroupRequestCode, 0)
        R.id.menu_remove_to_group -> selectGroup(removeToGroupRequestCode, 0)
        R.id.menu_change_source -> showDialogFragment<SourcePickerDialog>()
        R.id.menu_clear_cache -> viewModel.clearCache(selection)
        R.id.menu_persist_covers -> viewModel.persistNetworkCovers(selection)
        R.id.menu_restore_network_covers -> alertRestoreNetworkCovers()
        R.id.menu_restore_source_covers -> alertRestoreSourceCovers()
        R.id.menu_check_selected_interval -> selectionState.intervalFill(booksState)
        R.id.menu_update_toc -> updateBooksToc()
        R.id.menu_create_book_update_tasks -> showCreateBookUpdateTasksDialog()
        else -> Unit
    }

    private fun exportAllSources() {
        viewModel.saveAllUseBookSourceToFile { file ->
            exportDir.launch {
                mode = HandleFileContract.EXPORT
                fileData = HandleFileContract.FileData(
                    "bookSource.json",
                    file,
                    "application/json",
                )
            }
        }
    }

    private fun toggleClickTitle() {
        AppConfig.openBookInfoByClickTitle = !clickTitleOpensInfo
        clickTitleOpensInfo = AppConfig.openBookInfoByClickTitle
    }

    /** 拖拽松手落库：沿用既有 `updateBookOrder` 链路写 `order` 有序字段，不另写字段。 */
    private fun persistReorder(books: List<Book>) {
        viewModel.updateBookOrder(books, needsOrderReset(books))
    }

    /**
     * 是否需要全架重排：当前可见条目存在相同 `order`（旧适配器 `needsOrderReset` 口径）。
     * 有碰撞时走事务合并全架顺序并重排 1..N；否则只回写被移动条目自身 order。
     */
    private fun needsOrderReset(books: List<Book>): Boolean {
        val orders = books.map { it.order }
        return orders.size != orders.distinct().size
    }

    private fun switchGroup(group: BookGroup) {
        viewModel.groupName = group.groupName
        upTitle()
        viewModel.groupId = appDb.bookGroupDao.getByName(group.groupName)?.groupId ?: 0
        upBookDataByGroupId()
    }

    private fun alertDelSelection() {
        alert(titleResource = R.string.draw, messageResource = R.string.sure_del) {
            val checkBox = CheckBox(this@BookshelfManageActivity).apply {
                setText(R.string.delete_book_file)
                isChecked = LocalConfig.deleteBookOriginal
            }
            val view = LinearLayout(this@BookshelfManageActivity).apply {
                setPadding(16.dpToPx(), 0, 16.dpToPx(), 0)
                addView(checkBox)
            }
            customView { view }
            okButton {
                LocalConfig.deleteBookOriginal = checkBox.isChecked
                viewModel.deleteBook(selection, checkBox.isChecked)
            }
            noButton()
        }
    }

    private fun alertRestoreNetworkCovers() {
        alert(
            titleResource = R.string.restore_network_covers,
            messageResource = R.string.restore_network_covers_confirm,
        ) {
            okButton {
                viewModel.restoreNetworkCovers(selection)
            }
            noButton()
        }
    }

    private fun alertRestoreSourceCovers() {
        alert(
            titleResource = R.string.restore_source_covers,
            messageResource = R.string.restore_source_covers_confirm,
        ) {
            okButton {
                viewModel.restoreSourceCovers(selection)
            }
            noButton()
        }
    }

    private fun showCreateBookUpdateTasksDialog() {
        val selectedBooks = filterBooksForTocUpdate(selection)
        if (selectedBooks.isEmpty()) {
            toastOnUi(R.string.no_book_can_update)
            return
        }
        val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
            editView.hint = getString(R.string.auto_task_cron_hint)
            editView.setText(AutoTask.DEFAULT_CRON)
        }
        val dialog = alert(titleResource = R.string.create_book_update_task) {
            customView { alertBinding.root }
            okButton()
            cancelButton()
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val cron = alertBinding.editView.text?.toString()?.trim().orEmpty()
            if (CronSchedule.parse(cron) == null) {
                alertBinding.editView.error = getString(R.string.auto_task_cron_invalid)
                return@setOnClickListener
            }
            lifecycleScope.launch(IO) {
                val tasks = AutoTask.buildBookUpdateTasks(
                    books = selectedBooks,
                    existingTasks = AutoTask.all(),
                    cron = cron,
                    nameOf = { getString(R.string.auto_task_book_update_name, it.name) },
                )
                AutoTask.importRules(tasks, this@BookshelfManageActivity)
                toastOnUi(R.string.success)
            }
            dialog.dismiss()
        }
    }

    private fun updateBooksToc() {
        val books = filterBooksForTocUpdate(selection)
        if (books.isEmpty()) {
            toastOnUi(R.string.no_book_can_update)
            return
        }
        postEvent(EventBus.UP_BOOKS_TOC, books)
        toastOnUi(getString(R.string.update_book_info_toc_submitted, books.size))
    }

    private fun selectGroup(requestCode: Int, groupId: Long) {
        showDialogFragment(GroupSelectDialog(groupId, requestCode))
    }

    override fun upGroup(requestCode: Int, groupId: Long) {
        when (requestCode) {
            groupRequestCode -> selection.let { books ->
                val array = Array(books.size) { books[it].copy(group = groupId) }
                viewModel.updateBook(*array)
            }

            adapterGroupRequestCode -> actionItem?.let {
                viewModel.updateBook(it.copy(group = groupId))
            }

            addToGroupRequestCode -> selection.let { books ->
                val array = Array(books.size) { index ->
                    val book = books[index]
                    book.copy(group = book.group or groupId)
                }
                viewModel.updateBook(*array)
            }

            removeToGroupRequestCode -> selection.let { books ->
                val array = Array(books.size) { index ->
                    val book = books[index]
                    book.copy(group = book.group and groupId.inv())
                }
                viewModel.updateBook(*array)
            }
        }
    }

    private fun deleteBook(book: Book) {
        alert(titleResource = R.string.draw, messageResource = R.string.sure_del) {
            var checkBox: CheckBox? = null
            if (book.isLocal) {
                checkBox = CheckBox(this@BookshelfManageActivity).apply {
                    setText(R.string.delete_book_file)
                    isChecked = LocalConfig.deleteBookOriginal
                }
                val view = LinearLayout(this@BookshelfManageActivity).apply {
                    setPadding(16.dpToPx(), 0, 16.dpToPx(), 0)
                    addView(checkBox)
                }
                customView { view }
            }
            okButton {
                if (checkBox != null) {
                    LocalConfig.deleteBookOriginal = checkBox.isChecked
                }
                viewModel.deleteBook(listOf(book), LocalConfig.deleteBookOriginal)
            }
        }
    }

    private fun openBook(book: Book) {
        startActivity<BookInfoActivity> {
            putExtra("name", book.name)
            putExtra("author", book.author)
        }
    }

    override fun sourceOnClick(source: BookSource) {
        viewModel.changeSource(selection, source)
        viewModel.batchChangeSourceState.value = true
    }
}
