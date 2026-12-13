package io.legado.app.ui.book.read.config

import android.annotation.SuppressLint
import android.content.DialogInterface
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.graphics.toColorInt
import androidx.lifecycle.lifecycleScope
import com.jaredrummler.android.colorpicker.ColorPickerDialog
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.DefaultData
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.http.addHeaders
import io.legado.app.help.http.newCallResponseBody
import io.legado.app.help.http.newCallResponse
import io.legado.app.help.http.okHttpClient
import io.legado.app.lib.dialogs.SelectItem
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.dialogs.selector
import io.legado.app.model.analyzeRule.AnalyzeUrl
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.FileDoc
import io.legado.app.utils.FileUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.SvgUtils
import io.legado.app.utils.compress.ZipUtils
import io.legado.app.utils.createFileIfNotExist
import io.legado.app.utils.createFileReplace
import io.legado.app.utils.delete
import io.legado.app.utils.createFolderReplace
import io.legado.app.utils.externalCache
import io.legado.app.utils.externalFiles
import io.legado.app.utils.find
import io.legado.app.utils.getFile
import io.legado.app.utils.inputStream
import io.legado.app.utils.longToast
import io.legado.app.utils.openInputStream
import io.legado.app.utils.openOutputStream
import io.legado.app.utils.outputStream
import io.legado.app.utils.postEvent
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.readBytes
import io.legado.app.utils.readUri
import io.legado.app.utils.stackTraceStr
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.launch
import splitties.init.appCtx
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * 阅读背景 / 文字配置（旧 `dialog_read_bg_text.xml` / `ItemBgImageBinding` 链已替换为
 * Compose [BgTextConfigPanel]）。
 *
 * 对外口径保留：样式名编辑与恢复；暗色状态栏图标；下划线线型 / 正文 / 标题 / 粗细 /
 * 间距 / 颜色；字色 / 底色 / 强调色；批注图标 SVG / 尺寸 / 颜色；导入 / 导出 / 删除；
 * 底色透明度；背景图条目点选。样式实体与落库仍走 [ReadBookConfig]；颜色选择器、SVG
 * 模板弹窗、背景图导入导出由本壳层既有链路口径承接。
 *
 * 批注图标 SVG 模板网格的 Compose 列表层承接挂账见回执 §3.6；本批模板选择入口接到
 * 既有 SVG 源编辑 / 命名链，模板预览网格不另造 View 双轨。
 */
class BgTextConfigDialog : BaseDialogFragment(R.layout.dialog_read_bg_text) {

    companion object {
        const val TEXT_COLOR = 121
        const val BG_COLOR = 122
        const val TEXT_ACCENT_COLOR = 123
        const val REVIEW_ICON_COLOR = 124
        const val UNDERLINE_COLOR = 125
    }

    private val configFileName = "readConfig.zip"
    private val importFormNet = "网络导入"
    private val selectBgImage = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            setBgFromUri(uri)
        }
    }
    private val selectExportDir = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            exportConfig(uri)
        }
    }
    private val selectImportDoc = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            if (uri.path == "/$importFormNet") {
                importNetConfigAlert()
            } else {
                importConfig(uri)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.run {
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setBackgroundDrawableResource(R.color.background)
            decorView.setPadding(0, 0, 0, 0)
            val attr = attributes
            attr.dimAmount = 0.0f
            attr.gravity = Gravity.BOTTOM
            attributes = attr
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        (activity as ReadBookActivity).bottomDialog++
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        ReadBookConfig.save()
        (activity as ReadBookActivity).bottomDialog--
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = ComposeView(requireContext())
        view.setContent {
            var state by remember { mutableStateOf(buildState()) }
            val assetBgList = remember { assetBgNames() }

            BgTextConfigPanel(
                state = state,
                onEditName = { editStyleName() },
                onRestore = { restoreDefault() },
                onDarkStatusIcon = { checked ->
                    ReadBookConfig.durConfig.setCurStatusIconDark(checked)
                    (activity as? ReadBookActivity)?.upSystemUiVisibility()
                },
                onPickUnderlineKind = { pickUnderlineKind() },
                onUnderlineBody = { checked ->
                    ReadBookConfig.underlineBodyEnabled = checked
                    postEvent(EventBus.UP_CONFIG, arrayListOf(6, 9, 11))
                },
                onUnderlineTitle = { checked ->
                    ReadBookConfig.underlineTitleEnabled = checked
                    postEvent(EventBus.UP_CONFIG, arrayListOf(6, 9, 11))
                },
                onUnderlineWidth = { progress ->
                    ReadBookConfig.underlineWidth = progress / 2f
                    postEvent(EventBus.UP_CONFIG, arrayListOf(6, 9, 11))
                },
                onUnderlineDistance = { progress ->
                    ReadBookConfig.underlineDistance = progress / 2f
                    postEvent(EventBus.UP_CONFIG, arrayListOf(6, 9, 11))
                },
                onPickUnderlineColor = {
                    ColorPickerDialog.newBuilder()
                        .setColor(
                            ReadBookConfig.underlineColor.takeIf { ReadBookConfig.underlineColorSet }
                                ?: ReadBookConfig.textColor
                        )
                        .setShowAlphaSlider(true)
                        .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
                        .setDialogId(UNDERLINE_COLOR)
                        .show(requireActivity())
                },
                onPickTextColor = {
                    ColorPickerDialog.newBuilder()
                        .setColor(ReadBookConfig.durConfig.curTextColor())
                        .setShowAlphaSlider(false)
                        .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
                        .setDialogId(TEXT_COLOR)
                        .show(requireActivity())
                },
                onPickBgColor = {
                    val bgColor = if (ReadBookConfig.durConfig.curBgType() == 0) {
                        ReadBookConfig.durConfig.curBgStr().toColorInt()
                    } else {
                        "#015A86".toColorInt()
                    }
                    ColorPickerDialog.newBuilder()
                        .setColor(bgColor)
                        .setShowAlphaSlider(false)
                        .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
                        .setDialogId(BG_COLOR)
                        .show(requireActivity())
                },
                onPickAccentColor = {
                    ColorPickerDialog.newBuilder()
                        .setColor(ReadBookConfig.durConfig.curTextAccentColor())
                        .setShowAlphaSlider(false)
                        .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
                        .setDialogId(TEXT_ACCENT_COLOR)
                        .show(requireActivity())
                },
                onPickReviewSvg = { showReviewIconSvgEditor() },
                onPickReviewSize = { editReviewIconSize() },
                onPickReviewColor = {
                    ColorPickerDialog.newBuilder()
                        .setColor(
                            ReadBookConfig.reviewIconColor.takeIf { it != 0 }
                                ?: ChapterProvider.reviewPaint.color
                        )
                        .setShowAlphaSlider(false)
                        .setDialogType(ColorPickerDialog.TYPE_CUSTOM)
                        .setDialogId(REVIEW_ICON_COLOR)
                        .show(requireActivity())
                },
                // 重置后回读快照：标签由 "Set" 翻回 "Default"，与 Compose 状态单一真值保持一致。
                onLongClickReviewColor = { resetReviewIconColor(); state = buildState() },
                onApplyReviewSvgTemplate = { item ->
                    applyReviewIconTemplate(item)
                    state = buildState()
                },
                onLongClickReviewSvgTemplate = lng@{ item ->
                    val template = ReadBookConfig.durConfig.reviewIconSvgTemplates
                        .firstOrNull { it.svg.trim() == item.svg.trim() }
                        ?: return@lng
                    val refresh: () -> Unit = { state = buildState() }
                    context?.selector(
                        getString(R.string.review_icon_templates_title),
                        listOf(
                            getString(R.string.edit),
                            getString(R.string.review_icon_template_save),
                            getString(R.string.delete),
                        ),
                    ) { _, index ->
                        when (index) {
                            0 -> showReviewIconTemplateNameEditor(template, refresh)
                            1 -> showReviewIconTemplateNameEditor(null, refresh)
                            2 -> confirmDeleteReviewIconTemplate(template, refresh)
                        }
                    }
                },
                onSaveReviewSvgTemplate = {
                    showReviewIconTemplateNameEditor(null) { state = buildState() }
                },
                onImport = {
                    selectImportDoc.launch {
                        mode = HandleFileContract.FILE
                        title = getString(R.string.import_str)
                        allowExtensions = arrayOf("zip")
                        otherActions = arrayListOf(SelectItem(importFormNet, -1))
                    }
                },
                onExport = {
                    selectExportDir.launch {
                        title = getString(R.string.export_str)
                    }
                },
                onDelete = {
                    if (ReadBookConfig.deleteDur()) {
                        postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
                        dismissAllowingStateLoss()
                    } else {
                        toastOnUi("数量已是最少,不能删除.")
                    }
                },
                onBgAlpha = { progress ->
                    ReadBookConfig.bgAlpha = progress
                    postEvent(EventBus.UP_CONFIG, arrayListOf(3))
                },
                onSelectBgImage = { index ->
                    val name = assetBgList.getOrNull(index) ?: return@BgTextConfigPanel
                    ReadBookConfig.durConfig.setCurBg(1, name)
                    postEvent(EventBus.UP_CONFIG, arrayListOf(1))
                },
            )

            state = buildState()
        }
        return view
    }

    private fun buildState(): BgTextConfigState {
        val dur = ReadBookConfig.durConfig
        val textStyles = underlineStyleLabels()
        return BgTextConfigState(
            styleName = dur.name.ifBlank { "文字" },
            darkStatusIcon = dur.curStatusIconDark(),
            underlineKindLabel = textStyles.getOrElse(ReadBookConfig.underlineMode) { textStyles.first() },
            underlineBody = ReadBookConfig.underlineBodyEnabled,
            underlineTitle = ReadBookConfig.underlineTitleEnabled,
            underlineWidth = (ReadBookConfig.underlineWidth * 2f).roundToInt().coerceIn(0, 20),
            underlineDistance = (ReadBookConfig.underlineDistance * 2f).roundToInt().coerceIn(0, 60),
            bgAlpha = dur.bgAlpha,
            underlineColorLabel = if (ReadBookConfig.underlineColorSet) {
                ReadBookConfig.underlineColor.toString()
            } else {
                "Text"
            },
            textColorLabel = ReadBookConfig.durConfig.curTextColor().toString(),
            bgColorLabel = dur.curBgStr().ifBlank { "BG" },
            accentColorLabel = "Accent",
            reviewSvgLabel = dur.reviewIconSvgTemplates
                .firstOrNull { it.svg.trim() == ReadBookConfig.reviewIconSvg.trim() }
                ?.name ?: "SVG",
            reviewSizeLabel = ReadBookConfig.reviewIconScale.toString(),
            reviewColorLabel = if (ReadBookConfig.reviewIconColor != 0) "Set" else "Default",
            reviewSvgTemplates = dur.reviewIconSvgTemplates.map { template ->
                ReviewSvgTemplateUi(
                    name = template.name.ifBlank { getString(R.string.review_icon_template_unnamed) },
                    svg = template.svg,
                    selected = template.svg.trim() == ReadBookConfig.reviewIconSvg.trim(),
                )
            },
            bgImages = assetBgNames().map { name ->
                BgImageUi(
                    label = name,
                    selected = dur.curBgType() == 1 && dur.curBgStr() == name,
                )
            },
        )
    }

    private fun underlineStyleLabels(): List<String> = listOf(
        getString(R.string.highlight_action_trigger_off),
        getString(R.string.highlight_underline_solid),
        getString(R.string.highlight_underline_dashed),
        getString(R.string.highlight_underline_dotted),
        getString(R.string.highlight_underline_double),
        getString(R.string.highlight_underline_wavy),
        getString(R.string.underline_double_dashed),
    )

    private fun assetBgNames(): List<String> =
        requireContext().assets.list("bg")?.toList().orEmpty()

    private fun editStyleName() {
        alert(R.string.style_name) {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "name"
                editView.setText(ReadBookConfig.durConfig.name)
            }
            customView { alertBinding.root }
            okButton {
                alertBinding.editView.text?.toString()?.let {
                    ReadBookConfig.durConfig.name = it
                }
            }
            cancelButton()
        }
    }

    private fun restoreDefault() {
        val defaultConfigs = DefaultData.readConfigs
        val layoutNames = defaultConfigs.map { it.name }
        context?.selector("选择预设布局", layoutNames) { _, i ->
            if (i >= 0) {
                ReadBookConfig.durConfig = defaultConfigs[i].copy()
                postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5, 13))
            }
        }
    }

    private fun pickUnderlineKind() {
        val labels = underlineStyleLabels()
        context?.selector("下划线线型", labels) { _, i ->
            if (i >= 0) {
                ReadBookConfig.underlineMode = i
                postEvent(EventBus.UP_CONFIG, arrayListOf(6, 9, 11))
            }
        }
    }

    private fun editReviewIconSize() {
        val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
            editView.hint = getString(R.string.review_icon_size_hint)
            editView.inputType = InputType.TYPE_CLASS_NUMBER
            editView.setSingleLine(true)
            editView.setText(ReadBookConfig.reviewIconScale.toString())
            editView.setSelection(editView.text?.length ?: 0)
        }
        val dialog = alert(R.string.review_icon_size_title) {
            customView { alertBinding.root }
            okButton()
            cancelButton()
        }
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val scale = alertBinding.editView.text?.toString()?.trim()?.toIntOrNull()
            if (scale == null || scale !in 50..200) {
                toastOnUi(R.string.review_icon_size_invalid)
                return@setOnClickListener
            }
            if (scale != ReadBookConfig.reviewIconScale) {
                ReadBookConfig.reviewIconScale = scale
                notifyReviewIconStyleChanged()
            }
            dialog.dismiss()
        }
    }

    private fun showReviewIconSvgEditor() {
        val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
            editView.hint = getString(R.string.review_icon_svg_hint)
            editView.setSingleLine(false)
            editView.maxLines = 8
            editView.setText(ReadBookConfig.reviewIconSvg)
            editView.setSelection(editView.text?.length ?: 0)
        }
        val dialog = alert(R.string.review_icon_svg_title) {
            customView { alertBinding.root }
            okButton()
            cancelButton()
        }
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val newSvg = alertBinding.editView.text?.toString().orEmpty().trim()
            if (newSvg.isNotBlank() && !isValidReviewIconSvg(newSvg)) {
                toastOnUi(R.string.review_icon_svg_invalid)
                return@setOnClickListener
            }
            if (newSvg != ReadBookConfig.reviewIconSvg) {
                ReadBookConfig.reviewIconSvg = newSvg
                notifyReviewIconStyleChanged()
            }
            dialog.dismiss()
        }
    }

    /** 点按套用模板：校验通过后写回当前 SVG 并刷新批注列。 */
    private fun applyReviewIconTemplate(item: ReviewSvgTemplateUi) {
        val svg = item.svg.trim()
        if (!isValidReviewIconSvg(svg)) {
            toastOnUi(R.string.review_icon_svg_invalid)
            return
        }
        if (svg != ReadBookConfig.reviewIconSvg) {
            ReadBookConfig.reviewIconSvg = svg
            notifyReviewIconStyleChanged()
        }
    }

    /**
     * 模板命名 / 重命名弹窗。`template` 为 null 时把当前 SVG 另存为新模板；
     * 否则按模板 svg 覆盖改名。落库走 [ReadBookConfig.Config.putReviewIconSvgTemplate]。
     */
    private fun showReviewIconTemplateNameEditor(
        template: ReadBookConfig.ReviewIconSvgTemplate?,
        onRefresh: () -> Unit,
    ) {
        val svg = template?.svg?.trim() ?: ReadBookConfig.reviewIconSvg.trim()
        if (svg.isBlank() || (template == null && !isValidReviewIconSvg(svg))) {
            toastOnUi(R.string.review_icon_template_no_svg)
            return
        }
        val existing = template ?: ReadBookConfig.durConfig.reviewIconSvgTemplates
            .firstOrNull { it.svg.trim() == svg }
        val defaultName = existing?.name?.ifBlank { getString(R.string.review_icon_template_unnamed) }
            ?: getString(
                R.string.review_icon_template_default_name,
                ReadBookConfig.durConfig.reviewIconSvgTemplates.size + 1,
            )
        val alertBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
            editView.setHint(R.string.review_icon_template_name)
            editView.setSingleLine(true)
            editView.setText(defaultName)
            editView.setSelection(editView.text?.length ?: 0)
        }
        val dialog = alert(R.string.review_icon_template_name) {
            customView { alertBinding.root }
            okButton()
            cancelButton()
        }
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val name = alertBinding.editView.text?.toString().orEmpty().trim()
            if (name.isEmpty()) {
                toastOnUi(R.string.review_icon_template_name_empty)
                return@setOnClickListener
            }
            ReadBookConfig.durConfig.putReviewIconSvgTemplate(name, svg)
            toastOnUi(
                if (template == null) R.string.review_icon_template_saved
                else R.string.review_icon_template_renamed,
            )
            onRefresh()
            dialog.dismiss()
        }
    }

    /**
     * 删除模板确认弹窗：确认后按 svg 移除；中性钮转重命名。
     * 落库走 [ReadBookConfig.Config.removeReviewIconSvgTemplate]。
     */
    private fun confirmDeleteReviewIconTemplate(
        template: ReadBookConfig.ReviewIconSvgTemplate,
        onRefresh: () -> Unit,
    ) {
        val name = template.name.ifBlank { getString(R.string.review_icon_template_unnamed) }
        alert(name, getString(R.string.sure_del)) {
            yesButton { dialog ->
                dialog.dismiss()
                ReadBookConfig.durConfig.removeReviewIconSvgTemplate(template.svg)
                toastOnUi(R.string.review_icon_template_deleted)
                onRefresh()
            }
            neutralButton(R.string.edit) { dialog ->
                dialog.dismiss()
                showReviewIconTemplateNameEditor(template, onRefresh)
            }
            noButton()
        }
    }

    private fun notifyReviewIconStyleChanged() {
        ChapterProvider.clearReviewIconCache()
        ChapterProvider.refreshReviewColumnsForStyleChange()
        postEvent(EventBus.UP_CONFIG, arrayListOf(9, 11))
    }

    // 长按批注颜色条目恢复跟随主题：旧 tvReviewIconColor.setOnLongClickListener 同口径——
    // 仅当已自设色（≠0）才清零并刷新；未设色本就跟随主题，不重复发事件。
    // 事件码 8/9/11 与取色回调一致：刷新段评图标列、清缓存并重排。
    private fun resetReviewIconColor() {
        if (ReadBookConfig.reviewIconColor != 0) {
            ReadBookConfig.reviewIconColor = 0
            postEvent(EventBus.UP_CONFIG, arrayListOf(8, 9, 11))
            toastOnUi(R.string.review_icon_color_reset)
        }
    }

    private fun isValidReviewIconSvg(svg: String): Boolean {
        val resolvedSvg = svg.replace("{{count}}", "88")
        val aspectRatio = SvgUtils.getAspectRatioFromSvgText(resolvedSvg)
            ?: return false
        if (!ChapterProvider.isReviewIconAspectRatioSupported(aspectRatio)) return false
        val bitmap = SvgUtils.createBitmapFromSvgText(resolvedSvg, 48, 48)
        return bitmap?.let {
            it.recycle()
            true
        } ?: false
    }

    private fun exportConfig(uri: Uri) {
        val exportFileName = if (ReadBookConfig.config.name.isBlank()) {
            configFileName
        } else {
            "${ReadBookConfig.config.name}.zip"
        }
        execute {
            val exportFiles = arrayListOf<File>()
            val configDir = requireContext().externalCache.getFile("readConfig")
            configDir.createFolderReplace()
            val configFile = configDir.getFile("readConfig.json")
            configFile.createFileReplace()
            val config = ReadBookConfig.getExportConfig()
            fun exportFont(fontPath: String, archiveName: String? = null): String? {
                if (fontPath.isEmpty()) return null
                val fontDoc = FileDoc.fromFile(fontPath)
                val fontName = archiveName ?: fontDoc.name
                val fontInputStream = fontDoc.openInputStream().getOrNull()
                return fontInputStream?.use {
                    val fontExportFile = FileUtils.createFileIfNotExist(configDir, fontName)
                    fontExportFile.outputStream().use { out ->
                        it.copyTo(out)
                    }
                    exportFiles.add(fontExportFile)
                    fontName
                }
            }

            val textFontPath = ReadBookConfig.textFont
            val exportedTextFont = exportFont(textFontPath)
            config.textFont = exportedTextFont.orEmpty()

            val titleFontPath = ReadBookConfig.titleFont
            config.titleFont = if (titleFontPath == textFontPath && exportedTextFont != null) {
                exportedTextFont
            } else if (titleFontPath.isNotEmpty()) {
                val titleFontName = FileDoc.fromFile(titleFontPath).name.let {
                    if (it == exportedTextFont) "title_$it" else it
                }
                exportFont(titleFontPath, titleFontName).orEmpty()
            } else ""
            configFile.writeText(GSON.toJson(config))
            exportFiles.add(configFile)
            repeat(3) {
                val path = ReadBookConfig.durConfig.getBgPath(it) ?: return@repeat
                val bgExportFile = copyBgImage(path, configDir) ?: return@repeat
                exportFiles.add(bgExportFile)
            }
            val configZipPath = FileUtils.getPath(requireContext().externalCache, configFileName)
            if (ZipUtils.zipFiles(exportFiles, File(configZipPath))) {
                val exportDir = FileDoc.fromDir(uri)
                exportDir.find(exportFileName)?.delete()
                val exportFileDoc = exportDir.createFileIfNotExist(exportFileName)
                exportFileDoc.openOutputStream().getOrThrow().use { out ->
                    File(configZipPath).inputStream().use {
                        it.copyTo(out)
                    }
                }
            }
        }.onSuccess {
            toastOnUi("导出成功, 文件名为 $exportFileName")
        }.onError {
            it.printOnDebug()
            AppLog.put("导出失败:${it.localizedMessage}", it)
            longToast("导出失败:${it.localizedMessage}")
        }
    }

    private fun copyBgImage(path: String, configDir: File): File? {
        val bgName = FileUtils.getName(path)
        val bgFile = File(path)
        if (bgFile.exists()) {
            val bgExportFile = File(FileUtils.getPath(configDir, bgName))
            if (!bgExportFile.exists()) {
                bgFile.copyTo(bgExportFile)
                return bgExportFile
            }
        }
        return null
    }

    @SuppressLint("InflateParams")
    private fun importNetConfigAlert() {
        alert("输入地址") {
            val alertBinding = DialogEditTextBinding.inflate(layoutInflater)
            customView { alertBinding.root }
            okButton {
                alertBinding.editView.text?.toString()?.let { url ->
                    importNetConfig(url)
                }
            }
            cancelButton()
        }
    }

    private fun importNetConfig(url: String) {
        execute {
            okHttpClient.newCallResponseBody {
                url(url)
            }.bytes().let {
                importConfig(it)
            }
        }.onError {
            longToast(it.stackTraceStr)
        }
    }

    private fun importConfig(uri: Uri) {
        execute {
            importConfig(uri.readBytes(requireContext()))
        }.onError {
            it.printOnDebug()
            longToast("导入失败:${it.localizedMessage}")
        }
    }

    private fun importConfig(byteArray: ByteArray) {
        execute {
            ReadBookConfig.import(byteArray)
        }.onSuccess {
            ReadBookConfig.durConfig = it
            postEvent(EventBus.UP_CONFIG, arrayListOf(1, 2, 5))
            toastOnUi("导入成功")
        }.onError {
            it.printOnDebug()
            longToast("导入失败:${it.localizedMessage}")
        }
    }

    private fun setBgFromUri(uri: Uri) {
        if (uri.scheme?.lowercase() in listOf("http", "https")) {
            lifecycleScope.launch {
                kotlin.runCatching {
                    appCtx.toastOnUi("下载图片中...")
                    val analyzeUrl = AnalyzeUrl(uri.toString())
                    val url = analyzeUrl.urlNoQuery
                    var file = requireContext().externalFiles
                    val res = okHttpClient.newCallResponse(0) {
                        addHeaders(analyzeUrl.headerMap)
                        url(url)
                    }
                    val contentType = res.header("Content-Type") ?: "image/jpeg"
                    val imageType = when {
                        contentType.contains("png", ignoreCase = true) -> "png"
                        contentType.contains("gif", ignoreCase = true) -> "gif"
                        contentType.contains("webp", ignoreCase = true) -> "webp"
                        else -> "jpg"
                    }
                    val suffix = if (url.contains(".9.png", true)) {
                        ".9.png"
                    } else {
                        ".$imageType"
                    }
                    val fileName = MD5Utils.md5Encode(url) + suffix
                    file = FileUtils.createFileIfNotExist(file, "bg", fileName)
                    res.body.byteStream().use { inputStream ->
                        FileOutputStream(file).use { outputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                    ReadBookConfig.durConfig.setCurBg(2, fileName)
                    postEvent(EventBus.UP_CONFIG, arrayListOf(1))
                }.onSuccess {
                    appCtx.toastOnUi("设定成功")
                }.onFailure {
                    appCtx.toastOnUi(it.localizedMessage)
                }
            }
            return
        }
        readUri(uri) { fileDoc, inputStream ->
            kotlin.runCatching {
                var file = requireContext().externalFiles
                val suffix = if (fileDoc.name.contains(".9.png", true)) {
                    ".9.png"
                } else {
                    "." + fileDoc.name.substringAfterLast(".")
                }
                val fileName = uri.inputStream(requireContext()).getOrThrow().use {
                    MD5Utils.md5Encode(it) + suffix
                }
                file = FileUtils.createFileIfNotExist(file, "bg", fileName)
                FileOutputStream(file).use { outputStream ->
                    inputStream.copyTo(outputStream)
                }
                ReadBookConfig.durConfig.setCurBg(2, fileName)
                postEvent(EventBus.UP_CONFIG, arrayListOf(1))
            }.onFailure {
                appCtx.toastOnUi(it.localizedMessage)
            }
        }
    }

}
