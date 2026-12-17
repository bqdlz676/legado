package io.legado.app.ui.association

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.core.os.postDelayed
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.permission.Permissions
import io.legado.app.lib.permission.PermissionsCompat
import io.legado.app.ui.autoTask.ImportAutoTaskDialog
import io.legado.app.ui.book.import.local.ImportBook
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.buildMainHandler
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx
import java.io.File

/**
 * 落文 · 文件关联路由宿主（透明壳，C5 重写）。
 * 接收分享 / 打开链接，按类型分流到各导入弹窗；旧宿主基类 / 视图绑定 / 旧式对话框全部移除。
 * 解析 / 落库 / 目录选择归 [FileAssociationViewModel]。
 */
class FileAssociationActivity : FragmentActivity() {

    private val viewModel by viewModels<FileAssociationViewModel>()

    // Compose 状态提到 Activity 字段：dispatchIntent / dispatchUri / chooseBookDirectory 等私有方法
    // 与 onCreate 内观察器都会写这两个状态；旧 ViewBinding 字段已随 Compose 重写移除，不再回引。
    private var loading by mutableStateOf(true)
    private var dirConfirm by mutableStateOf(false)

    private val localBookTreeSelect = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { directory -> AppConfig.defaultBookTreeUri = directory.toString() }
        viewModel.selectLocalBookDirectory(it.uri)
    }

    private val handler by lazy { buildMainHandler() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        var mixedTypes by mutableStateOf(false)
        var notSupported by mutableStateOf<Pair<Uri, String>?>(null)

        setContentView(ComposeView(this).apply {
            setContent {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val blocked = mixedTypes || notSupported != null || dirConfirm
                    when {
                        mixedTypes -> AssociationNoticeCard(
                            title = getString(R.string.wrong_format),
                            message = getString(R.string.shared_local_books_mixed_types),
                            confirmLabel = getString(R.string.ok),
                            onConfirm = { finish() },
                        )

                        notSupported != null -> AssociationNoticeCard(
                            title = appCtx.getString(R.string.draw),
                            message = appCtx.getString(
                                R.string.file_not_supported, notSupported!!.second
                            ),
                            confirmLabel = getString(R.string.ok),
                            onConfirm = { viewModel.importBook(notSupported!!.first) },
                            cancelLabel = getString(R.string.cancel),
                            onCancel = { finish() },
                        )

                        dirConfirm -> AssociationNoticeCard(
                            title = getString(R.string.select_book_folder),
                            message = getString(R.string.shared_local_books_storage) +
                                if (viewModel.importAfterDirectorySelection) ""
                                else "\n\n${AppConfig.defaultBookTreeUri ?: privateBookDirectory().path}",
                            confirmLabel = getString(R.string.select_folder),
                            onConfirm = {
                                viewModel.choosingLocalBookDirectory = true
                                localBookTreeSelect.launch {
                                    title = getString(R.string.select_book_folder)
                                    mode = HandleFileContract.DIR_SYS
                                }
                            },
                            cancelLabel = getString(R.string.shared_local_books_private),
                            onCancel = {
                                AppConfig.defaultBookTreeUri = privateBookDirectory().toString()
                                viewModel.selectLocalBookDirectory(privateBookDirectory())
                            },
                        )

                        blocked -> Unit

                        else -> Box(contentAlignment = Alignment.Center) {
                            BasicText(
                                if (loading) getString(R.string.importing) else "准备中…",
                                style = TextStyle(
                                    color = ComponentTokens.textTertiary,
                                    fontSize = 14.sp,
                                    fontFamily = InkFonts.composeFamily,
                                ),
                            )
                        }
                    }
                }
            }
        })

        viewModel.localBookBatch.observe(this) {
            loading = false
            if (supportFragmentManager.findFragmentByTag("sharedLocalBooks") == null) {
                ImportLocalBookDialog().show(supportFragmentManager, "sharedLocalBooks")
            }
        }
        viewModel.localBookDestination.observe(this) { requested ->
            if (requested && !viewModel.choosingLocalBookDirectory) chooseBookDirectory()
        }
        viewModel.importingLocalBooks.observe(this) { importing ->
            if (viewModel.localBookBatch.value.isNullOrEmpty()) {
                loading = importing
            }
        }
        viewModel.importedLocalBooks.observe(this) { if (it) finish() }
        viewModel.mixedLocalTypes.observe(this) { mixed ->
            if (mixed) {
                loading = false
                mixedTypes = true
            }
        }
        viewModel.onLineImportLive.observe(this) {
            loading = false
            startActivity<OnLineImportActivity> { data = it }
            finish()
        }
        viewModel.successLive.observe(this) {
            loading = false
            if (supportFragmentManager.fragments.any { fragment -> fragment is DialogFragment }) {
                return@observe
            }
            when (it.first) {
                "bookSource" -> showDialog(ImportBookSourceDialog(it.second, true))
                "rssSource" -> showDialog(ImportRssSourceDialog(it.second, true))
                "replaceRule" -> showDialog(ImportReplaceRuleDialog(it.second, true))
                "highlightRule" -> showDialog(ImportHighlightRuleDialog(it.second, true))
                "httpTts" -> showDialog(ImportHttpTtsDialog(it.second, true))
                "theme" -> showDialog(ImportThemeDialog(it.second, true))
                "txtRule" -> showDialog(ImportTxtTocRuleDialog(it.second, true))
                "dictRule" -> showDialog(ImportDictRuleDialog(it.second, true))
                "autoTask" -> showDialog(ImportAutoTaskDialog(it.second, true))
                "bookshelf", "backup" -> showDialog(ImportDataDialog(it.first, it.second))
            }
        }
        viewModel.errorLive.observe(this) {
            loading = false
            toastOnUi(it)
            handler.postDelayed(2000) { finish() }
        }
        viewModel.openBookLiveData.observe(this) {
            loading = false
            startActivityForBook(it)
            finish()
        }
        viewModel.notSupportedLiveData.observe(this) { data ->
            loading = false
            notSupported = data
        }

        if (viewModel.shouldDispatchInitialIntent()) {
            dispatchIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        toastOnUi(R.string.importing)
    }

    private fun dispatchIntent(intent: Intent) {
        loading = true
        when (intent.action) {
            Intent.ACTION_SEND_MULTIPLE -> viewModel.dispatchSharedUris(
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            )

            Intent.ACTION_SEND -> if (isSupportedSharedImportMimeType(intent.type)) {
                dispatchSharedIntent(intent)
            } else {
                viewModel.reportInvalidSharedContent()
            }

            Intent.ACTION_VIEW -> intent.data?.let { data ->
                dispatchUri(data) { viewModel.dispatchIntent(data) }
            } ?: finish()

            else -> viewModel.reportInvalidSharedContent()
        }
    }

    private fun dispatchSharedIntent(intent: Intent) {
        val uri = IntentCompat.getParcelableExtra(
            intent,
            Intent.EXTRA_STREAM,
            Uri::class.java
        )
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        when {
            uri != null -> viewModel.dispatchSharedUri(uri)
            !text.isNullOrBlank() -> viewModel.dispatchSharedText(text)
            else -> viewModel.reportInvalidSharedContent()
        }
    }

    private fun dispatchUri(uri: Uri, block: () -> Unit) {
        if (uri.isContentScheme()) {
            block()
        } else {
            PermissionsCompat.Builder()
                .addPermissions(*Permissions.Group.STORAGE)
                .rationale(R.string.tip_perm_request_storage)
                .onGranted { block() }
                .onDenied {
                    loading = false
                    toastOnUi("请求存储权限失败。")
                    handler.postDelayed(2000) { finish() }
                }.request()
        }
    }

    private fun privateBookDirectory(): Uri = Uri.fromFile(File(filesDir, "books"))

    private fun chooseBookDirectory() {
        val configured = AppConfig.defaultBookTreeUri
        if (!configured.isNullOrBlank() && viewModel.importAfterDirectorySelection) {
            viewModel.selectLocalBookDirectory(Uri.parse(configured))
            return
        }
        dirConfirm = true
    }

    private fun showDialog(dialog: DialogFragment) {
        dialog.show(supportFragmentManager, dialog::class.simpleName)
    }
}

/** 通知卡片：标题 + 说明 + 确认 / 可选取消，令牌配色，无 Material 对话框。 */
@Composable
private fun AssociationNoticeCard(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    cancelLabel: String? = null,
    onCancel: (() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BasicText(
            title,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 17.sp,
                fontFamily = InkFonts.composeTitleFamily,
            ),
        )
        BasicText(
            message,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (cancelLabel != null && onCancel != null) {
                    InkButton(cancelLabel, onCancel, variant = InkButtonVariant.GHOST)
                    Spacer(Modifier.width(8.dp))
                }
                InkButton(confirmLabel, onConfirm, variant = InkButtonVariant.PRIMARY)
            }
        }
    }
}

internal fun isSupportedSharedImportMimeType(mimeType: String?): Boolean =
    mimeType.equals("text/plain", ignoreCase = true) ||
        mimeType.equals("text/*", ignoreCase = true) ||
        mimeType.equals("application/json", ignoreCase = true) ||
        mimeType.equals("application/epub+zip", ignoreCase = true) ||
        mimeType.equals("application/pdf", ignoreCase = true) ||
        mimeType.equals("application/zip", ignoreCase = true) ||
        mimeType.equals("application/x-zip-compressed", ignoreCase = true) ||
        mimeType.equals("application/x-rar-compressed", ignoreCase = true) ||
        mimeType.equals("application/vnd.rar", ignoreCase = true) ||
        mimeType.equals("application/x-7z-compressed", ignoreCase = true) ||
        mimeType.equals("application/mobi", ignoreCase = true) ||
        mimeType.equals("application/x-mobipocket-ebook", ignoreCase = true) ||
        mimeType.equals("application/azw", ignoreCase = true) ||
        mimeType.equals("application/azw3", ignoreCase = true) ||
        mimeType.equals("application/x-mobi8-ebook", ignoreCase = true) ||
        mimeType.equals("application/octet-stream", ignoreCase = true)
