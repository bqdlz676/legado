package io.legado.app.ui.book.toc.rule

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.MenuItem
import android.widget.LinearLayout
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.widget.PopupMenu
import androidx.appcompat.widget.SearchView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.viewbinding.ViewBinding
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.TxtTocRule
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.DirectLinkUpload
import io.legado.app.help.SourceSharePassphrase
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.sourceSharePassphraseButton
import io.legado.app.lib.theme.primaryColor
import io.legado.app.lib.theme.primaryTextColor
import io.legado.app.ui.association.ImportTxtTocRuleDialog
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui.components.ToolPageScaffold
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.qrcode.QrCodeResult
import io.legado.app.ui.widget.SelectActionBar
import io.legado.app.ui.widget.SearchView as LegadoSearchView
import io.legado.app.ui.widget.recycler.DragSelectTouchHelper
import io.legado.app.ui.widget.recycler.ItemTouchCallback
import io.legado.app.ui.widget.recycler.VerticalDivider
import io.legado.app.ui.widget.recycler.scroller.FastScrollRecyclerView
import io.legado.app.utils.ACache
import io.legado.app.utils.GSON
import io.legado.app.utils.applyTint
import io.legado.app.utils.dpToPx
import io.legado.app.utils.isAbsUrl
import io.legado.app.utils.launch
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setEdgeEffectColor
import io.legado.app.utils.share
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.showHelp
import io.legado.app.utils.splitNotBlank
import io.legado.app.utils.stackTraceStr
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.io.File

/**
 * TXT 目录规则页（落文 Compose 壳宿主）。
 *
 * 走 [VMBaseActivity] 双路分派：[isComposeContentView] = true，根视图由 [renderCompose] 的
 * `setContent` 装配，不再挂旧 `ActivityTxtTocRuleBinding` 委托。
 *
 * 拖拽排序 / 多选通道在新侧 Compose 通道补齐前，旧拖拽脚手架（[DragSelectTouchHelper] /
 * [ItemTouchCallback]）随原生 [FastScrollRecyclerView] 表面保留；搜索态 / 选择集仍由
 * Activity 与旧适配器持有，不在 Compose 壳下沉第二份状态。规则编辑弹窗、导入（本地 /
 * 在线 / 二维码 / 默认）、导出 / 分享 / 启停置顶置底等契约原样保留。
 */
class TxtTocRuleActivity : VMBaseActivity<ViewBinding, TxtTocRuleViewModel>(),
    TxtTocRuleAdapter.CallBack,
    SelectActionBar.CallBack,
    TxtTocRuleEditDialog.Callback,
    PopupMenu.OnMenuItemClickListener {

    override val viewModel by viewModels<TxtTocRuleViewModel>()

    override val isComposeContentView = true

    private val adapter: TxtTocRuleAdapter by lazy {
        TxtTocRuleAdapter(this, this)
    }
    private val importTocRuleKey = "tocRuleUrl"
    private lateinit var itemTouchCallback: ItemTouchCallback
    private var allRules: List<TxtTocRule> = emptyList()
    private var searchKey = ""

    private lateinit var searchView: LegadoSearchView
    private lateinit var recyclerView: FastScrollRecyclerView
    private lateinit var selectActionBar: SelectActionBar

    private val qrCodeResult = registerForActivityResult(QrCodeResult()) {
        it ?: return@registerForActivityResult
        showDialogFragment(ImportTxtTocRuleDialog(it))
    }
    private val importDoc = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            showDialogFragment(ImportTxtTocRuleDialog(uri.toString()))
        }
    }
    private val exportResult = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            val url = uri.toString()
            alert(R.string.export_success) {
                if (url.isAbsUrl()) {
                    setMessage(DirectLinkUpload.getSummary())
                    sourceSharePassphraseButton(
                        layoutInflater,
                        url,
                        SourceSharePassphrase.Type.TOC_RULE,
                    )
                }
                val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                    editView.hint = getString(R.string.path)
                    editView.setText(url)
                }
                customView { alertBinding.root }
                okButton {
                    sendToClip(url)
                }
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        initData()
    }

    override fun renderCompose() {
        setContent {
            ToolPageScaffold(
                title = stringResource(R.string.txt_toc_rule),
                onBack = { onBackPressedDispatcher.onBackPressed() },
                actions = listOf(
                    ToolAction(label = stringResource(R.string.add), onClick = ::onAddRule),
                    ToolAction(
                        label = stringResource(R.string.import_local),
                        onClick = ::onImportLocal,
                    ),
                    ToolAction(
                        label = stringResource(R.string.import_on_line),
                        onClick = ::showImportDialog,
                    ),
                    ToolAction(
                        label = stringResource(R.string.import_by_qr_code),
                        onClick = { qrCodeResult.launch() },
                    ),
                    ToolAction(
                        label = stringResource(R.string.import_default_rule),
                        onClick = { viewModel.importDefault() },
                    ),
                    ToolAction(
                        label = stringResource(R.string.help),
                        onClick = { showHelp("txtTocRuleHelp") },
                    ),
                ),
            ) {
                RuleClusterSlot()
            }
        }
    }

    @Composable
    private fun RuleClusterSlot() {
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val root = LinearLayout(ctx)
                    root.orientation = LinearLayout.VERTICAL

                    // 搜索条（旧 search_bar + view_search）
                    val pad = 16.dpToPx()
                    val searchBar = LinearLayout(ctx).apply {
                        orientation = LinearLayout.HORIZONTAL
                        setPadding(pad, 0, pad, 0)
                        setBackgroundColor(primaryColor)
                    }
                    searchView = LegadoSearchView(ctx).apply {
                        applyTint(primaryTextColor)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            30.dpToPx(),
                        ).apply {
                            topMargin = 10.dpToPx()
                            bottomMargin = 10.dpToPx()
                        }
                    }
                    searchBar.addView(searchView)
                    root.addView(
                        searchBar,
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ),
                    )

                    // 规则列表（旧 recycler_view；拖拽 / 多选脚手架随原生 RecyclerView 保留）
                    recyclerView = FastScrollRecyclerView(ctx).apply {
                        // 保留旧 `recycler_view` 视图 id：既有 androidTest 经 findViewById 取适配器
                        id = R.id.recycler_view
                        layoutManager = LinearLayoutManager(ctx)
                    }
                    root.addView(
                        recyclerView,
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
                        ),
                    )

                    selectActionBar = SelectActionBar(ctx).apply {
                        setMainActionText(R.string.delete)
                        inflateMenu(R.menu.txt_toc_rule_sel)
                        setOnMenuItemClickListener(this@TxtTocRuleActivity)
                        setCallBack(this@TxtTocRuleActivity)
                    }
                    root.addView(
                        selectActionBar,
                        LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                        ),
                    )

                    initView()
                    initSearchView()
                    root
                },
            )
        }
    }

    private fun initView() {
        recyclerView.setEdgeEffectColor(primaryColor)
        recyclerView.addItemDecoration(VerticalDivider(this@TxtTocRuleActivity))
        recyclerView.adapter = adapter
        // When this page is opened, it is in selection mode
        val dragSelectTouchHelper =
            DragSelectTouchHelper(adapter.dragSelectCallback).setSlideArea(16, 50)
        dragSelectTouchHelper.attachToRecyclerView(recyclerView)
        dragSelectTouchHelper.activeSlideSelect()
        // Note: need judge selection first, so add ItemTouchHelper after it.
        itemTouchCallback = ItemTouchCallback(adapter)
        itemTouchCallback.isCanDrag = true
        ItemTouchHelper(itemTouchCallback).attachToRecyclerView(recyclerView)
    }

    private fun initSearchView() {
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean = false

            override fun onQueryTextChange(newText: String?): Boolean {
                val newKey = newText.orEmpty()
                if (newKey != searchKey) {
                    adapter.clearSelection()
                }
                searchKey = newKey
                updateAdapter()
                return true
            }
        })
    }

    private fun initData() {
        lifecycleScope.launch {
            appDb.txtTocRuleDao.observeAll().catch {
                AppLog.put("TXT目录规则界面获取数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect { tocRules ->
                allRules = tocRules
                updateAdapter()
            }
        }
    }

    private fun updateAdapter() {
        itemTouchCallback.isCanDrag = searchKey.isBlank()
        adapter.setItems(allRules.filterByKeyword(searchKey), adapter.diffItemCallBack)
    }

    override fun onResume() {
        super.onResume()
        adapter.upResumed(true)
    }

    override fun onPause() {
        adapter.upResumed(false)
        super.onPause()
    }

    // ── 顶部菜单动作（旧 txt_toc_rule.xml 六条） ──

    private fun onAddRule() {
        showDialogFragment(TxtTocRuleEditDialog())
    }

    private fun onImportLocal() {
        importDoc.launch {
            mode = HandleFileContract.FILE
            allowExtensions = arrayOf("txt", "json")
        }
    }

    override fun del(source: TxtTocRule) {
        alert(R.string.draw) {
            setMessage(getString(R.string.sure_del) + "\n" + source.name)
            noButton()
            yesButton {
                viewModel.del(source)
            }
        }
    }

    override fun edit(source: TxtTocRule) {
        showDialogFragment(TxtTocRuleEditDialog(source.id))
    }

    override fun onClickSelectBarMainAction() {
        delSourceDialog()
    }

    override fun revertSelection() {
        adapter.revertSelection()
    }

    override fun selectAll(selectAll: Boolean) {
        if (selectAll) {
            adapter.selectAll()
        } else {
            adapter.revertSelection()
        }
    }

    override fun saveTxtTocRule(txtTocRule: TxtTocRule) {
        viewModel.save(txtTocRule)
    }

    override fun update(vararg source: TxtTocRule) {
        viewModel.update(*source)
    }

    override fun toTop(source: TxtTocRule) {
        viewModel.toTop(source)
    }

    override fun toBottom(source: TxtTocRule) {
        viewModel.toBottom(source)
    }

    override fun upOrder() {
        viewModel.upOrder()
    }

    override fun upCountView() {
        selectActionBar
            .upCountView(adapter.selection.size, adapter.itemCount)
    }

    private fun delSourceDialog() {
        alert(titleResource = R.string.draw, messageResource = R.string.sure_del) {
            yesButton { viewModel.del(*adapter.selection.toTypedArray()) }
            noButton()
        }
    }

    @SuppressLint("InflateParams")
    private fun showImportDialog() {
        val aCache = ACache.get(cacheDir = false)
        val defaultUrl = "https://gitee.com/fisher52/YueDuJson/raw/master/myTxtChapterRule.json"
        val cacheUrls: MutableList<String> = aCache
            .getAsString(importTocRuleKey)
            ?.splitNotBlank(",")
            ?.toMutableList()
            ?: mutableListOf()
        if (!cacheUrls.contains(defaultUrl)) {
            cacheUrls.add(0, defaultUrl)
        }
        alert(titleResource = R.string.import_on_line) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "url"
                editView.setFilterValues(cacheUrls)
                editView.delCallBack = {
                    cacheUrls.remove(it)
                    aCache.put(importTocRuleKey, cacheUrls.joinToString(","))
                }
            }
            customView { alertBinding.root }
            okButton {
                val text = alertBinding.editView.text?.toString()
                text?.let {
                    if (it.isAbsUrl() && !cacheUrls.contains(it)) {
                        cacheUrls.add(0, it)
                        aCache.put(importTocRuleKey, cacheUrls.joinToString(","))
                    }
                    showDialogFragment(ImportTxtTocRuleDialog(it))
                }
            }
            cancelButton()
        }
    }

    override fun onMenuItemClick(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_enable_selection -> viewModel.enableSelection(
                *adapter.selection.toTypedArray()
            )

            R.id.menu_disable_selection -> viewModel.disableSelection(
                *adapter.selection.toTypedArray()
            )

            R.id.menu_share_source -> shareSelection()
            R.id.menu_export_selection -> exportResult.launch {
                mode = HandleFileContract.EXPORT
                fileData = HandleFileContract.FileData(
                    "exportTxtTocRule.json",
                    GSON.toJson(adapter.selection).toByteArray(),
                    "application/json"
                )
            }
        }
        return true
    }

    private fun shareSelection() {
        val rules = adapter.selection.toList()
        if (rules.isEmpty()) return
        viewModel.execute(scope = lifecycleScope) {
            File.createTempFile("txtTocRule_", ".json", cacheDir).apply {
                writeText(GSON.toJson(rules))
            }
        }.onSuccess {
            share(it)
        }.onError {
            toastOnUi(it.stackTraceStr)
        }
    }

}
