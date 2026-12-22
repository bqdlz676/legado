package io.legado.app.ui.widget.dialog

import android.content.DialogInterface
import android.content.res.Configuration
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookMemo
import io.legado.app.databinding.DialogBookMemoBinding
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.widget.DialogHosts
import io.legado.app.utils.hideSoftInput
import io.legado.app.utils.setLayout
import io.legado.app.utils.showSoftInput
import io.legado.app.utils.toastOnUi
import io.noties.markwon.Markwon
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.image.glide.GlideImagesPlugin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * 书籍备忘录弹窗（旧 `dialog_book_memo.xml` / `DialogBookMemoBinding` 链外壳已替换为 Compose
 * [InkBottomSheet] 磨砂毛玻璃 + 暖金描边 + spring 进出；Markdown 渲染 TextView 与多行编辑器
 * 属保留件，经 AndroidView 槽位嵌入壳内）。
 *
 * 对外口径逐字保留：草稿 / 滚动位置 savedInstanceState 回存；编辑中关闭二次确认；清空备忘二次确认；
 * 落库失败 toast；Markwon 插件链（Glide 图 / 表格 / 主题）原样接通。组合层不持 DAO / SP / 位图。
 */
class BookMemoDialog : BaseDialogFragment(R.layout.dialog_book_memo) {
    private lateinit var binding: DialogBookMemoBinding
    private val bookUrl get() = requireArguments().getString("bookUrl")!!
    private var memo: BookMemo? = null
    private var editing = false
    private var loaded = false
    private var saving = false
    private var renderJob: Job? = null
    private var restoredScroll = 0
    private lateinit var markwon: Markwon

    /** 壳内三态：有备忘正文 DEFAULT；无备忘 EMPTY；落库失败走 toast，不落 OFFLINE 视图。 */
    private var sheetState by mutableStateOf(ComponentVisualState.DEFAULT)

    override fun onStart() {
        super.onStart()
        updatePanelLayout()
        dialog?.window?.apply {
            setGravity(Gravity.BOTTOM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val oldRoot = inflater.inflate(R.layout.dialog_book_memo, null)
        binding = DialogBookMemoBinding.bind(oldRoot)
        return ComposeView(requireContext()).apply {
            setContent {
                InkBottomSheet(
                    visible = true,
                    onDismiss = { dismissAllowingStateLoss() },
                    state = sheetState,
                    title = "",
                ) {
                    AndroidView(factory = { oldRoot }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }

    override fun onDismiss(dialog: DialogInterface) {
        DialogHosts.reader.onPanelDetached(activity)
        super.onDismiss(dialog)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        view?.post { if (view != null) updatePanelLayout() }
    }

    private fun updatePanelLayout() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val actions = binding.memoActions
        val container = if (landscape) binding.memoToolbar else binding.root
        if (actions.parent !== container) {
            (actions.parent as ViewGroup).removeView(actions)
            actions.layoutParams = LinearLayout.LayoutParams(
                if (landscape) ViewGroup.LayoutParams.WRAP_CONTENT else ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            container.addView(actions)
        }
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, 0.5f)
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        DialogHosts.reader.onPanelAttached(activity)
        val textColor = ThemeStore.textColorPrimary(requireContext())
        binding.memoTitle.setTextColor(textColor)
        binding.memoContent.setTextColor(textColor)
        binding.memoEditor.setTextColor(textColor)
        binding.memoUpdated.setTextColor(textColor)
        markwon = Markwon.builder(requireContext())
            .usePlugin(GlideImagesPlugin.create(Glide.with(this)))
            .usePlugin(TablePlugin.create(HelpMarkwonTheme.tableTheme(requireContext())))
            .usePlugin(HelpMarkwonTheme.plugin(requireContext()))
            .build()
        editing = savedInstanceState?.getBoolean("editing") ?: false
        restoredScroll = savedInstanceState?.getInt("scroll") ?: 0
        binding.memoEditor.setText(savedInstanceState?.getString("draft").orEmpty())
        binding.memoClose.setOnClickListener {
            if (editing) {
                requireContext().alert(R.string.book_memo_discard) {
                    okButton { dismiss() }
                    cancelButton()
                }
            } else dismiss()
        }
        binding.memoEditSave.setOnClickListener {
            if (editing) save(binding.memoEditor.text.toString()) else {
                editing = true
                binding.memoEditor.setText(memo?.content.orEmpty())
                updateControls()
                binding.memoEditor.requestFocus()
                binding.memoEditor.showSoftInput()
            }
        }
        binding.memoClearCancel.setOnClickListener {
            if (editing) {
                editing = false
                binding.memoEditor.hideSoftInput()
                updateControls()
                renderMemo()
            } else {
                requireContext().alert(R.string.book_memo_clear_confirm) {
                    okButton { save("") }
                    cancelButton()
                }
            }
        }
        updateControls()
        viewLifecycleOwner.lifecycleScope.launch {
            appDb.bookMemoDao.flow(bookUrl).collect {
                memo = it
                loaded = true
                sheetState = if (memo?.content.isNullOrEmpty()) {
                    ComponentVisualState.EMPTY
                } else {
                    ComponentVisualState.DEFAULT
                }
                updateControls()
                if (!editing) renderMemo()
            }
        }
    }

    private fun updateControls() = binding.run {
        isCancelable = !editing && !saving
        memoScroll.isVisible = !editing
        memoEditor.isVisible = editing
        memoEditor.isEnabled = !saving
        memoClose.isEnabled = !saving
        memoEditSave.isEnabled = loaded && !saving
        memoClearCancel.isEnabled = loaded && !saving && (editing || !memo?.content.isNullOrEmpty())
        memoEditSave.setText(if (editing) R.string.book_memo_save else R.string.edit)
        memoClearCancel.setText(if (editing) R.string.cancel else R.string.clear)
        memoUpdated.text = memo?.let {
            getString(R.string.book_memo_updated, DateFormat.getDateTimeInstance().format(Date(it.updatedAt)))
        }.orEmpty()
        memoUpdated.isVisible = memo != null
    }

    private fun renderMemo() {
        renderJob?.cancel()
        val content = memo?.content.orEmpty().ifEmpty { getString(R.string.book_memo_empty) }
        renderJob = viewLifecycleOwner.lifecycleScope.launch {
            val rendered = withContext(IO) { markwon.toMarkdown(content) }
            markwon.setParsedMarkdown(binding.memoContent, rendered)
            if (restoredScroll > 0) {
                val scroll = restoredScroll
                restoredScroll = 0
                val scrollView = binding.memoScroll
                scrollView.post { scrollView.scrollTo(0, scroll) }
            }
        }
    }

    private fun save(content: String) {
        saving = true
        updateControls()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                memo = withContext(IO) {
                    appDb.bookMemoDao.save(bookUrl, content)
                    appDb.bookMemoDao.get(bookUrl)
                }
                editing = false
                binding.memoEditor.hideSoftInput()
                renderMemo()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                AppLog.put("备忘保存失败", error)
                toastOnUi(getString(R.string.book_memo_save_failed))
            } finally {
                saving = false
                if (view != null) updateControls()
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("editing", editing)
        outState.putString("draft", binding.memoEditor.text.toString())
        outState.putInt("scroll", binding.memoScroll.scrollY)
        super.onSaveInstanceState(outState)
    }
}
