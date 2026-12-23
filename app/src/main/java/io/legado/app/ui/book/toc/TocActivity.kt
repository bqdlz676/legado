@file:Suppress("DEPRECATION")

package io.legado.app.ui.book.toc

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.widget.SearchView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentPagerAdapter
import com.google.android.material.tabs.TabLayout
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookHighlight
import io.legado.app.databinding.ActivityChapterListBinding
import io.legado.app.help.book.isEpub
import io.legado.app.help.book.isPdf
import io.legado.app.help.book.isLocalTxt
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadBook
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.read.HighlightNoteDialog
import io.legado.app.ui.book.read.NoteDialogExitGate
import io.legado.app.ui.book.toc.rule.TxtTocRuleDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.sheet.HalfSheetExitDurations
import io.legado.app.ui.widget.dialog.WaitDialog
import io.legado.app.ui2.skin.spec.SkinRegistry
import io.legado.app.utils.applyTint
import io.legado.app.utils.buildMainHandler
import io.legado.app.utils.gone
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.viewbindingdelegate.viewBinding
import io.legado.app.utils.visible

/**
 * 目录
 */
class TocActivity : VMBaseActivity<ActivityChapterListBinding, TocViewModel>(),
    TxtTocRuleDialog.CallBack {

    override val binding by viewBinding(ActivityChapterListBinding::inflate)
    override val viewModel by viewModels<TocViewModel>()

    private lateinit var tabLayout: TabLayout
    private var menu: Menu? = null
    private var searchView: SearchView? = null
    private val waitDialog by lazy { WaitDialog(this) }

    /**
     * B30-R1 宿主级批注弹窗离场闸：与阅读页 `ReadBookActivity.noteEntryGate` 同型，每宿主一份
     * [NoteDialogExitGate] 实例（全仓无全局单例，见 B30 复查 §归属证据）；阶段枚举 / 迁移规则 /
     * 派生口径全部复用 B26 守卫与 B30 纯 JVM 基类，本宿主不另造阶段定义。
     */
    private val noteEntryGate = NoteDialogExitGate()

    /** 离场收束延时：与弹窗内两段动画时长同源（遮罩回亮 + Sheet 下降），不另造魔法数。 */
    private val noteEntryExitMs = HalfSheetExitDurations.exitMs

    /** 离场段收束回调：复位宿主闸到 REMOVED，放行下一次打开。 */
    private val noteEntryExitRunnable = Runnable { noteEntryGate.finishExit() }

    private val handler by lazy { buildMainHandler() }

    private val exportDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            when (it.requestCode) {
                1 -> viewModel.saveBookmark(uri)
                2 -> viewModel.saveBookmarkMd(uri)
            }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        // 旧 View 页运行期读不到 CompositionLocal：回落默认皮肤（绢帛墨金）色板静态档，普通方法不读 LocalSkin.current。
        val palette = SkinRegistry.default.palette
        registerNoteEntryGateMirror()
        tabLayout = binding.titleBar.findViewById(R.id.tab_layout)
        tabLayout.isTabIndicatorFullWidth = false
        tabLayout.setSelectedTabIndicatorColor(Color(palette.accent).toArgb())
        binding.viewPager.adapter = TabFragmentPageAdapter()
        tabLayout.setupWithViewPager(binding.viewPager)
        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                startSearch(tab.position, viewModel.searchKey)
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit

            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
        tabLayout.tabGravity = TabLayout.GRAVITY_CENTER
        viewModel.bookData.observe(this) {
            menu?.setGroupVisible(R.id.menu_group_text, it.isLocalTxt)
        }
        intent.getStringExtra("bookUrl")?.let {
            viewModel.initBook(it)
        }
    }

    /**
     * B30-R1 补强（验收 D1）：Activity 销毁前摘除收束延时 Runnable。
     * 只摘 [noteEntryExitRunnable] 这一条回调：本宿主 [handler] 仅此一条延时负载
     * （见 [registerNoteEntryGateMirror] 内 postDelayed），不存在其它排队消息；
     * 故不照搬参考宿主 `removeCallbacksAndMessages(null)` 全清——全清是面向多消息
     * 宿主的兜底口径，本宿主无此契约，窄口径摘除与镜像回调内的 removeCallbacks 同型。
     */
    override fun onDestroy() {
        handler.removeCallbacks(noteEntryExitRunnable)
        super.onDestroy()
    }

    /**
     * B30-R1 宿主闸阶段镜像：批注 Fragment 恢复在场时把宿主闸同步到 OPEN（覆盖配置重建后
     * Activity 重建、Fragment 被系统保留而宿主闸复位的场景）；Fragment 摘除时先进离场段，
     * 等效离场时长后收束复位。回调只认 [HighlightNoteDialog] 类型，不串其他弹窗阶段。
     * 口径同 `ReadBookActivity.registerNoteEntryGateMirror`。
     */
    @Suppress("DEPRECATION")
    private fun registerNoteEntryGateMirror() {
        supportFragmentManager.registerFragmentLifecycleCallbacks(
            object : FragmentManager.FragmentLifecycleCallbacks() {
                override fun onFragmentResumed(fm: FragmentManager, f: Fragment) {
                    if (f is HighlightNoteDialog && !noteEntryGate.isComposed) {
                        noteEntryGate.open()
                    }
                }

                override fun onFragmentDestroyed(fm: FragmentManager, f: Fragment) {
                    if (f !is HighlightNoteDialog) return
                    noteEntryGate.beginExit()
                    handler.removeCallbacks(noteEntryExitRunnable)
                    handler.postDelayed(noteEntryExitRunnable, noteEntryExitMs)
                }
            },
            false,
        )
    }

    /**
     * B30-R1 批注弹窗唯一宿主打开点：第一道 [noteEntryGate.canOpen] 挡离场动画段（EXITING）
     * 二次打开；第二道 [noteEntryGate.tryOpen] 挡在场段（OPEN）叠第二个 Fragment 节点；
     * 两道都通过才 show。口径同 `ReadBookActivity.openHighlightNoteDialog`。
     */
    fun openHighlightNoteDialog(highlight: BookHighlight) {
        // 第一道：离场段拒收（动画播放中不叠新弹窗）；在场段判重不归本闸，走第二道。
        if (!noteEntryGate.canOpen) return
        // 第二道：在场段不叠第二个 Fragment 节点；tryOpen 仅 REMOVED 放行并登记新会话。
        if (!noteEntryGate.tryOpen()) return
        showDialogFragment(HighlightNoteDialog(highlight))
    }

    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.book_toc, menu)
        this.menu = menu
        val search = menu.findItem(R.id.menu_search)
        searchView = (search.actionView as SearchView).apply {
            // 搜索图标/文字着色取默认皮肤 textPrimary 静态档（旧 View 读不到 CompositionLocal）。
            applyTint(Color(SkinRegistry.default.palette.textPrimary).toArgb())
            maxWidth = resources.displayMetrics.widthPixels
            onActionViewCollapsed()
            setOnCloseListener {
                tabLayout.visible()
                false
            }
            setOnSearchClickListener { tabLayout.gone() }
            setOnQueryTextListener(object : SearchView.OnQueryTextListener {
                override fun onQueryTextSubmit(query: String): Boolean {
                    viewModel.searchKey = query
                    return false
                }

                override fun onQueryTextChange(newText: String): Boolean {
                    viewModel.searchKey = newText
                    startSearch(tabLayout.selectedTabPosition, newText)
                    return false
                }
            })
            setOnQueryTextFocusChangeListener { _, hasFocus ->
                if (!hasFocus) {
                    searchView?.isIconified = true
                }
            }
        }
        return super.onCompatCreateOptionsMenu(menu)
    }

    override fun onMenuOpened(featureId: Int, menu: Menu): Boolean {
        when (tabLayout.selectedTabPosition) {
            1 -> {
                menu.setGroupVisible(R.id.menu_group_bookmark, true)
                menu.setGroupVisible(R.id.menu_group_toc, false)
                menu.setGroupVisible(R.id.menu_group_text, false)
            }

            2 -> {
                menu.setGroupVisible(R.id.menu_group_bookmark, false)
                menu.setGroupVisible(R.id.menu_group_toc, false)
                menu.setGroupVisible(R.id.menu_group_text, false)
            }

            else -> {
                menu.setGroupVisible(R.id.menu_group_bookmark, false)
                menu.setGroupVisible(R.id.menu_group_toc, true)
                menu.setGroupVisible(
                    R.id.menu_group_text,
                    viewModel.bookData.value?.isLocalTxt == true
                )
            }
        }
        menu.findItem(R.id.menu_reverse_toc)?.isChecked = viewModel.bookData.value?.run {
            if (isEpub || isPdf) getReverseToc() else getReverseTocDisplay()
        } == true
        menu.findItem(R.id.menu_use_replace)?.isChecked =
            AppConfig.tocUiUseReplace
        menu.findItem(R.id.menu_load_word_count)?.isChecked =
            AppConfig.tocCountWords
        menu.findItem(R.id.menu_split_long_chapter)?.isChecked =
            viewModel.bookData.value?.getSplitLongChapter() == true
        menu.findItem(R.id.menu_expand_toc)?.isChecked =
            viewModel.bookData.value?.getTocExpanded() != false
        return super.onMenuOpened(featureId, menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_toc_regex -> showDialogFragment(
                TxtTocRuleDialog(viewModel.bookData.value?.tocUrl)
            )

            R.id.menu_split_long_chapter -> {
                viewModel.bookData.value?.let { book ->
                    item.isChecked = !item.isChecked
                    book.setSplitLongChapter(item.isChecked)
                    upBookAndToc(book)
                }
            }

            R.id.menu_expand_toc -> {
                val expanded = !item.isChecked
                item.isChecked = expanded
                viewModel.setTocExpanded(expanded)
            }

            R.id.menu_reverse_toc -> viewModel.reverseToc {
                viewModel.chapterListCallBack?.upChapterList(
                    searchView?.query?.toString(),
                    resetCollapse = true,
                    replaceAll = true,
                )
            }

            R.id.menu_use_replace -> {
                AppConfig.tocUiUseReplace = !item.isChecked
                viewModel.chapterListCallBack?.clearDisplayTitle()
                viewModel.chapterListCallBack?.upChapterList(searchView?.query?.toString())
            }

            R.id.menu_load_word_count -> {
                AppConfig.tocCountWords = !item.isChecked
                viewModel.upChapterListAdapter()
            }

            R.id.menu_export_bookmark -> exportDir.launch {
                requestCode = 1
            }

            R.id.menu_export_md -> exportDir.launch {
                requestCode = 2
            }

            R.id.menu_log -> showDialogFragment<AppLogDialog>()
        }
        return super.onCompatOptionsItemSelected(item)
    }

    override fun onTocRegexDialogResult(tocRegex: String) {
        viewModel.bookData.value?.let { book ->
            book.tocUrl = tocRegex
            upBookAndToc(book)
        }
    }

    private fun upBookAndToc(book: Book) {
        waitDialog.show()
        viewModel.upBookTocRule(book) {
            waitDialog.dismiss()
            if (ReadBook.book == book) {
                if (it == null) {
                    ReadBook.upMsg(null)
                } else {
                    ReadBook.upMsg("LoadTocError:${it.localizedMessage}")
                }
            }
        }
    }

    private fun startSearch(position: Int, searchKey: String?) {
        when (position) {
            1 -> viewModel.startBookmarkSearch(searchKey)
            2 -> viewModel.startHighlightSearch(searchKey)
            else -> viewModel.startChapterListSearch(searchKey)
        }
    }

    private inner class TabFragmentPageAdapter :
        FragmentPagerAdapter(supportFragmentManager, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {

        override fun getItem(position: Int): Fragment {
            return when (position) {
                1 -> BookmarkFragment()
                2 -> HighlightFragment()
                else -> ChapterListFragment()
            }
        }

        override fun getCount(): Int {
            return 3
        }

        override fun getPageTitle(position: Int): CharSequence {
            return when (position) {
                1 -> getString(R.string.bookmark)
                2 -> getString(R.string.highlight_tab)
                else -> getString(R.string.chapter_list)
            }
        }

    }

}
