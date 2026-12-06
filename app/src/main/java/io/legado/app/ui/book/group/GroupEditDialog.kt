package io.legado.app.ui.book.group

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import io.legado.app.R
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookGroup
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.ToolTextField
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.widget.image.CoverImageView
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.externalFiles
import io.legado.app.utils.inputStream
import io.legado.app.utils.readUri
import io.legado.app.utils.toastOnUi
import java.io.FileOutputStream

/**
 * 落文 · 书籍分组编辑弹窗（Compose 自绘壳）。
 *
 * 保留旧构造口径 [GroupEditDialog] (bookGroup)，外部调用方不变；分组落库归 [GroupViewModel]。
 * 旧 XML 布局 / ViewBinding / Spinner / CheckBox 编排全部拆除，画面走 Compose 自绘。
 * 兜底：分组名为空 → 提示；新建超 63 组 → 上限提示；封面取图失败 → toast 不崩。
 */
class GroupEditDialog() : DialogFragment() {

    constructor(bookGroup: BookGroup? = null) : this() {
        arguments = Bundle().apply {
            putParcelable("group", bookGroup?.copy())
        }
    }

    private val viewModel by viewModels<GroupViewModel>()

    private var bookGroup: BookGroup? = null
    private var coverPath: String? = null
    private var coverView: CoverImageView? = null

    private val selectImage = registerForActivityResult(HandleFileContract()) { result ->
        val uri = result.uri ?: return@registerForActivityResult
        if (uri.scheme?.lowercase() in listOf("http", "https")) {
            coverPath = uri.toString()
            coverView?.load(coverPath)
            return@registerForActivityResult
        }
        readUri(uri) { fileDoc, inputStream ->
            runCatching {
                var file = requireContext().externalFiles
                val suffix = if (fileDoc.name.contains(".9.png", true)) {
                    ".9.png"
                } else {
                    "." + fileDoc.name.substringAfterLast(".")
                }
                val fileName = uri.inputStream(requireContext()).getOrThrow().use { tmp ->
                    MD5Utils.md5Encode(tmp) + suffix
                }
                file = FileUtils.createFileIfNotExist(file, "covers", fileName)
                FileOutputStream(file).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
                coverPath = file.absolutePath
                coverView?.load(coverPath)
            }.onFailure {
                requireContext().toastOnUi(it.localizedMessage)
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        @Suppress("DEPRECATION")
        bookGroup = arguments?.getParcelable("group")
        coverPath = bookGroup?.cover
        val editableDelete = bookGroup?.let { it.groupId > 0 || it.groupId == Long.MIN_VALUE } == true
        return ComposeView(requireContext()).apply {
            setContent {
                var name by remember { mutableStateOf(bookGroup?.groupName.orEmpty()) }
                var sortIndex by remember { mutableStateOf((bookGroup?.bookSort ?: -1) + 1) }
                var enableRefresh by remember { mutableStateOf(bookGroup?.enableRefresh ?: true) }
                var onlyUpdateRead by remember { mutableStateOf(bookGroup?.onlyUpdateRead ?: false) }
                var showCoverActions by remember { mutableStateOf(false) }
                var confirmDelete by remember { mutableStateOf(false) }
                val sortLabels = remember {
                    resources.getStringArray(R.array.book_sort).toList()
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AndroidView(
                            factory = { ctx ->
                                CoverImageView(ctx).also {
                                    coverView = it
                                    it.load(coverPath)
                                }
                            },
                            modifier = Modifier
                                .width(90.dp)
                                .height(126.dp)
                                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                                .clickable { showCoverActions = true },
                            update = { it.load(coverPath) },
                        )
                        Spacer(Modifier.width(12.dp))
                        ToolTextField(
                            label = getString(R.string.group_name),
                            value = name,
                            onChange = { name = it },
                            modifier = Modifier.weight(1f),
                        )
                    }

                    if (showCoverActions) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InkButton(
                                text = getString(R.string.select_image),
                                variant = InkButtonVariant.SECONDARY,
                                onClick = {
                                    showCoverActions = false
                                    selectImage.launch { mode = HandleFileContract.IMAGE }
                                },
                            )
                            if (!coverPath.isNullOrEmpty()) {
                                InkButton(
                                    text = getString(R.string.delete),
                                    variant = InkButtonVariant.GHOST,
                                    onClick = {
                                        coverPath = null
                                        showCoverActions = false
                                        coverView?.load(null)
                                    },
                                )
                            }
                        }
                    }

                    SortChips(
                        labels = sortLabels,
                        selected = sortIndex,
                        onSelect = { sortIndex = it },
                    )

                    ToggleRow(
                        label = getString(R.string.allow_drop_down_refresh),
                        checked = enableRefresh,
                        onToggle = { enableRefresh = it },
                    )
                    ToggleRow(
                        label = getString(R.string.only_update_read),
                        checked = onlyUpdateRead,
                        onToggle = { onlyUpdateRead = it },
                    )

                    if (confirmDelete) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            InkButton(
                                text = getString(R.string.sure_del),
                                variant = InkButtonVariant.GHOST,
                                onClick = {
                                    val target = bookGroup ?: return@InkButton
                                    viewModel.delGroup(target) { dismissAllowingStateLoss() }
                                },
                            )
                            InkButton(
                                text = getString(R.string.cancel),
                                variant = InkButtonVariant.SECONDARY,
                                onClick = { confirmDelete = false },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (editableDelete) {
                            InkButton(
                                text = getString(R.string.delete),
                                variant = InkButtonVariant.GHOST,
                                onClick = { confirmDelete = true },
                            )
                        }
                        InkButton(
                            text = getString(R.string.cancel),
                            variant = InkButtonVariant.SECONDARY,
                            onClick = { dismissAllowingStateLoss() },
                        )
                        Spacer(Modifier.width(8.dp))
                        InkButton(
                            text = getString(R.string.ok),
                            variant = InkButtonVariant.PRIMARY,
                            onClick = { save(name, sortIndex - 1, enableRefresh, onlyUpdateRead) },
                        )
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        coverView = null
        super.onDestroyView()
    }

    private fun save(
        groupName: String,
        bookSort: Int,
        enableRefresh: Boolean,
        onlyUpdateRead: Boolean,
    ) {
        if (groupName.isEmpty()) {
            toastOnUi("分组名称不能为空")
            return
        }
        if (bookGroup == null && !appDb.bookGroupDao.canAddGroup) {
            toastOnUi("分组已达上限(63个)")
            return
        }
        val target = bookGroup
        if (target != null) {
            target.groupName = groupName
            target.cover = coverPath
            target.bookSort = bookSort
            target.enableRefresh = enableRefresh
            target.onlyUpdateRead = onlyUpdateRead
            viewModel.upGroup(target) { dismissAllowingStateLoss() }
        } else {
            viewModel.addGroup(
                groupName = groupName,
                bookSort = bookSort,
                enableRefresh = enableRefresh,
                onlyUpdateRead = onlyUpdateRead,
                cover = coverPath,
            ) { dismissAllowingStateLoss() }
        }
    }
}

@Composable
private fun SortChips(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.foundation.text.BasicText(
            text = androidx.compose.ui.res.stringResource(R.string.sort),
            style = TextStyle(
                color = ComponentTokens.stoneBlue,
                fontSize = 13.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            labels.forEachIndexed { index, label ->
                val active = index == selected
                BoxChip(
                    label = label,
                    active = active,
                    onClick = { onSelect(index) },
                )
            }
        }
    }
}

@Composable
private fun BoxChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(if (active) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(
                color = if (active) ComponentTokens.textPrimary else ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 15.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.weight(1f),
        )
        io.legado.app.ui.components.InkSwitch(
            checked = checked,
            onToggle = onToggle,
        )
    }
}
