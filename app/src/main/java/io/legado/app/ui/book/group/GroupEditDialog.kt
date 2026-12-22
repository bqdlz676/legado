package io.legado.app.ui.book.group

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookGroup
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.components.dialog.GroupEditState
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.image.CoverImageView
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.externalFiles
import io.legado.app.utils.inputStream
import io.legado.app.utils.readUri
import io.legado.app.utils.setLayout
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx
import java.io.FileOutputStream

/**
 * 分组新建 / 编辑弹窗（旧 `dialog_book_group_edit.xml` / `DialogBookGroupEditBinding` 链已替换为
 * Compose [GroupEditDialog] 面板，外壳走 [InkBottomSheet] 磨砂毛玻璃 + 暖金描边 + spring 进出）。
 *
 * 对外口径逐字保留：构造参数 `group`（Parcelable）不变；封面选图 / 清除、分组名非空校验、
 * 新建 63 个上限校验、排序档、下拉刷新 / 仅更新已读完开关、删除二次确认原样接通；落库归 [GroupViewModel]。
 * 组合层不持 DAO / SP / 位图；封面位图仍由保留件 [CoverImageView] 承载，经 AndroidView 槽位嵌入面板。
 */
class GroupEditDialog() : BaseDialogFragment(R.layout.dialog_book_group_edit) {

    constructor(bookGroup: BookGroup? = null) : this() {
        arguments = Bundle().apply {
            putParcelable("group", bookGroup?.copy())
        }
    }

    private val viewModel by viewModels<GroupViewModel>()
    private var bookGroup: BookGroup? = null

    /** 分组名；排序档（面板下拉位 = bookSort + 1）；两开关；封面路径。 */
    private var groupName by mutableStateOf("")
    private var sortIndex by mutableStateOf(0)
    private var enableRefresh by mutableStateOf(true)
    private var onlyUpdateRead by mutableStateOf(false)
    private var coverPath by mutableStateOf<String?>(null)

    /** 封面保留件：选图回调与位图读取仍走它，经 AndroidView 槽位上屏。 */
    private lateinit var coverView: CoverImageView

    private val selectImage = registerForActivityResult(HandleFileContract()) {
        val uri = it.uri ?: return@registerForActivityResult
        if (uri.scheme?.lowercase() in listOf("http", "https")) {
            coverView.load(uri.toString())
            coverPath = uri.toString()
            return@registerForActivityResult
        }
        readUri(uri) { fileDoc, inputStream ->
            try {
                var file = requireContext().externalFiles
                val suffix = if (fileDoc.name.contains(".9.png", true)) {
                    ".9.png"
                } else {
                    "." + fileDoc.name.substringAfterLast(".")
                }
                val fileName = it.uri.inputStream(requireContext()).getOrThrow().use { tmp ->
                    MD5Utils.md5Encode(tmp) + suffix
                }
                file = FileUtils.createFileIfNotExist(file, "covers", fileName)
                FileOutputStream(file).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
                coverView.load(file.absolutePath)
                coverPath = file.absolutePath
            } catch (e: Exception) {
                appCtx.toastOnUi(e.localizedMessage)
            }
        }
    }

    /** 基类抽象回调：本件装配全在 [onCreateView] 内一次完成，故留空实现。 */
    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
    }

    override fun onStart() {
        super.onStart()
        setLayout(0.9f, ViewGroup.LayoutParams.WRAP_CONTENT)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        coverView = CoverImageView(requireContext())
        @Suppress("DEPRECATION")
        bookGroup = arguments?.getParcelable("group")
        bookGroup?.let {
            groupName = it.groupName
            coverPath = it.cover
            if (it.bookSort + 1 !in 0..<7) {
                it.bookSort = -1
            }
            sortIndex = it.bookSort + 1
            enableRefresh = it.enableRefresh
            onlyUpdateRead = it.onlyUpdateRead
            coverView.load(it.cover)
        } ?: let {
            coverView.load()
        }
        val canDelete = bookGroup?.let { it.groupId > 0 || it.groupId == Long.MIN_VALUE } == true
        val sortOptions = resources.getStringArray(R.array.book_sort).toList()
        return ComposeView(requireContext()).apply {
            setContent {
                InkBottomSheet(
                    visible = true,
                    onDismiss = { dismiss() },
                    state = ComponentVisualState.DEFAULT,
                    title = "",
                ) {
                    io.legado.app.ui.components.dialog.GroupEditDialog(
                        state = GroupEditState(
                            title = if (bookGroup != null) {
                                getString(R.string.group_edit)
                            } else {
                                getString(R.string.add_group)
                            },
                            name = groupName,
                            coverUrl = coverPath,
                            sortIndex = sortIndex,
                            sortOptions = sortOptions,
                            enableRefresh = enableRefresh,
                            onlyUpdateRead = onlyUpdateRead,
                            isEditing = bookGroup != null,
                            canDelete = canDelete,
                        ),
                        onNameChange = { groupName = it },
                        onCoverPick = { pickCover() },
                        onCoverClear = {
                            coverView.load()
                            coverPath = null
                        },
                        onSortChange = { sortIndex = it },
                        onRefreshChange = { enableRefresh = it },
                        onOnlyReadChange = { onlyUpdateRead = it },
                        onDelete = {
                            deleteGroup {
                                bookGroup?.let { group ->
                                    viewModel.delGroup(group) { dismiss() }
                                }
                            }
                        },
                        onCancel = { dismiss() },
                        onOk = { submit() },
                        coverSlot = {
                            AndroidView(
                                factory = { coverView },
                                modifier = Modifier,
                            )
                        },
                    )
                }
            }
        }
    }

    private fun pickCover() {
        if (!coverPath.isNullOrEmpty()) {
            val actions = arrayListOf(
                getString(R.string.select_image),
                getString(R.string.delete),
            )
            context?.selector(items = actions) { _, i ->
                when (i) {
                    0 -> selectImage.launch {
                        mode = HandleFileContract.IMAGE
                    }
                    1 -> {
                        coverView.load()
                        coverPath = null
                    }
                }
            }
        } else {
            selectImage.launch {
                mode = HandleFileContract.IMAGE
            }
        }
    }

    private fun submit() {
        val name = groupName.trim()
        if (name.isEmpty()) {
            toastOnUi("分组名称不能为空")
        } else if (bookGroup == null && !appDb.bookGroupDao.canAddGroup) {
            toastOnUi(R.string.group_limit_reached)
        } else {
            val bookSort = sortIndex - 1
            val coverPath = coverView.bitmapPath
            val enableRefresh = enableRefresh
            val onlyUpdateRead = onlyUpdateRead
            bookGroup?.let {
                it.groupName = name
                it.cover = coverPath
                it.bookSort = bookSort
                it.enableRefresh = enableRefresh
                it.onlyUpdateRead = onlyUpdateRead
                viewModel.upGroup(it) {
                    dismiss()
                }
            } ?: let {
                viewModel.addGroup(
                    name,
                    bookSort,
                    enableRefresh,
                    onlyUpdateRead,
                    coverPath,
                ) {
                    dismiss()
                }
            }
        }
    }

    private fun deleteGroup(ok: () -> Unit) {
        alert(R.string.delete, R.string.sure_del) {
            yesButton {
                ok.invoke()
            }
            noButton()
        }
    }
}
