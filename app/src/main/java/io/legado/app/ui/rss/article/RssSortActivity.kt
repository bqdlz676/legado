@file:Suppress("DEPRECATION")

package io.legado.app.ui.rss.article

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MotionEvent
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.Fragment
import io.legado.app.R
import io.legado.app.help.source.sortUrls
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.rss.article.ink.RssSortShell
import io.legado.app.ui.rss.ink.RssTopAction
import io.legado.app.ui.rss.source.edit.RssSourceEditActivity
import io.legado.app.ui.widget.dialog.VariableDialog
import io.legado.app.utils.GSONStrict
import io.legado.app.utils.StartActivityContract
// Gson.fromJsonObject 为 utils 包内扩展函数，需显式导入
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.hideSoftInput
import io.legado.app.utils.isJsonObject
import io.legado.app.utils.shouldHideSoftInput
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * RSS 分类排序页（落文 Compose 壳宿主）。
 *
 * 抓取 / 解析 / 入库链路原样保留：分类仍由 [RssSortViewModel] 经 `sortUrls` / 规则地址解析，
 * 文章拉取仍走各 [RssArticlesFragment] 的 ViewModel 与 DAO 流；本类只把旧 ViewPager、
 * 代码拼线性标签、TitleBar、SearchView 容器换成 Compose 壳（chips + 横向分页 + 壳内搜索框）。
 */
class RssSortActivity : AppCompatActivity(), VariableDialog.Callback {

    private val viewModel by viewModels<RssSortViewModel>()

    // 分类表：名称 + 排序地址；与旧 sortList 同口径，壳层按此渲染 chips 与分页。
    private val sortList = mutableStateListOf<Pair<String, String>>()
    private var currentIndex by mutableStateOf(0)
    private val fragmentMap = hashMapOf<String, Fragment>()
    private var sortUrls: List<Pair<String, String>>? = null

    private val editSourceResult = registerForActivityResult(
        StartActivityContract(RssSourceEditActivity::class.java)
    ) {
        if (it.resultCode == RESULT_OK) {
            viewModel.initData(intent) {
                fragmentMap.clear()
                upFragments()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.initData(intent) {
            upFragments()
        }
        onBackPressedDispatcher.addCallback(this) {
            // 旧返回口径：先退出搜索态，再退页；搜索态清空 searchKey 后重排分类。
            if (viewModel.searchKey != null) {
                viewModel.searchKey = null
                upFragments()
                return@addCallback
            }
            finish()
        }
        setContent {
            RssSortShell(
                title = shellTitle(),
                tabs = sortList,
                currentIndex = currentIndex,
                onTabSelect = { currentIndex = it },
                searchVisible = !viewModel.rssSource?.searchUrl.isNullOrBlank(),
                onSearchSubmit = { query ->
                    val source = viewModel.rssSource ?: return@RssSortShell
                    start(this@RssSortActivity, null, source.sourceUrl, query)
                },
                actions = sortActions(),
                fragmentProvider = ::fragmentFor,
                fragmentManager = supportFragmentManager,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent) // 更新当前intent
        // 重新初始化数据，复用时重建分类与分页。
        viewModel.initData(intent) {
            fragmentMap.clear()
            upFragments()
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.action == MotionEvent.ACTION_DOWN) {
            currentFocus?.let {
                if (it.shouldHideSoftInput(ev)) {
                    it.hideSoftInput()
                }
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    /** 顶栏动作槽：登录（有源登录地址才可见）/ 刷新排序 / 源变量 / 编辑源 / 清空 / 版式 / 阅读记录。 */
    private fun sortActions(): List<RssTopAction> {
        val source = viewModel.rssSource
        val actions = mutableListOf<RssTopAction>()
        if (!source?.loginUrl.isNullOrBlank()) {
            actions.add(RssTopAction(label = "登录") {
                startActivity<SourceLoginActivity> {
                    putExtra("type", "rssSource")
                    putExtra("key", source?.sourceUrl)
                }
            })
        }
        actions.add(RssTopAction(label = "刷新") {
            sortUrls = null
            viewModel.clearSortCache { upFragments() }
        })
        actions.add(RssTopAction(label = "变量") { setSourceVariable() })
        actions.add(RssTopAction(label = "编辑") {
            source?.let {
                editSourceResult.launch { putExtra("sourceUrl", it.sourceUrl) }
            }
        })
        actions.add(RssTopAction(label = "清空", danger = true) {
            viewModel.url?.let { viewModel.clearArticles() }
        })
        actions.add(RssTopAction(label = "版式") {
            viewModel.switchLayout()
            upFragments()
        })
        actions.add(RssTopAction(label = "记录") {
            showDialogFragment(ReadRecordDialog(viewModel.rssSource?.sourceUrl))
        })
        return actions
    }

    /** 标题口径：搜索态显搜索词；单分类显分类名；多分类显源名。 */
    private fun shellTitle(): String {
        val source = viewModel.rssSource
        return when {
            viewModel.searchKey != null -> viewModel.searchKey.orEmpty()
            sortList.size == 1 -> sortList.first().first.ifBlank { source?.sourceName.orEmpty() }
            else -> source?.sourceName.orEmpty()
        }
    }

    private fun fragmentFor(position: Int): Fragment {
        val sort = sortList[position]
        return fragmentMap.getOrPut(sort.first + sort.second) {
            RssArticlesFragment(sort.first, sort.second, viewModel.searchKey)
        }
    }

    private fun upFragments() {
        lifecycleScope.launch {
            val source = viewModel.rssSource ?: return@launch
            if (viewModel.searchKey != null) {
                sortList.apply {
                    val url = source.searchUrl ?: return@launch
                    clear()
                    add(Pair("搜索", url))
                }
                return@launch
            }
            viewModel.sortUrl?.takeIf { it.isNotBlank() }?.let { url ->
                val urls: List<Pair<String, String>> = try {
                    if (url.isJsonObject()) {
                        GSONStrict.fromJsonObject<Map<String, String>>(url)
                            .getOrThrow()
                            .map { Pair(it.key, it.value) }
                    } else {
                        listOf(Pair("", url))
                    }
                } catch (_: Exception) {
                    listOf(Pair("", url))
                }
                sortList.apply {
                    clear()
                    addAll(urls)
                }
                return@launch
            }
            if (sortUrls == null) {
                sortUrls = source.sortUrls()
            }
            sortUrls?.let { urls ->
                sortList.apply {
                    clear()
                    addAll(urls)
                }
            }
        }
    }

    private fun setSourceVariable() {
        lifecycleScope.launch {
            val source = viewModel.rssSource
            if (source == null) {
                return@launch
            }
            val comment =
                source.getDisplayVariableComment("源变量可在js中通过source.getVariable()获取")
            val variable = withContext(Dispatchers.IO) { source.getVariable() }
            showDialogFragment(
                VariableDialog(
                    getString(R.string.set_source_variable),
                    source.getKey(),
                    variable,
                    comment
                )
            )
        }
    }

    override fun setVariable(key: String, variable: String?) {
        viewModel.rssSource?.setVariable(variable)
    }

    companion object {
        fun start(context: Context, sortUrl: String?, sourceUrl: String, key: String? = null) {
            context.startActivity<RssSortActivity> {
                putExtra("sortUrl", sortUrl)
                putExtra("sourceUrl", sourceUrl)
                putExtra("key", key)
            }
        }
    }
}
