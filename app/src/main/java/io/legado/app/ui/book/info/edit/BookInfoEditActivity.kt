package io.legado.app.ui.book.info.edit

import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.viewbinding.ViewBinding
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import io.legado.app.help.book.addType
import io.legado.app.help.book.hasEditedNetworkCover
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.isImage
import io.legado.app.help.book.isLocal
import io.legado.app.help.book.isVideo
import io.legado.app.help.book.removeType
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.ui.book.changecover.ChangeCoverDialog
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.utils.FileUtils
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.externalFiles
import io.legado.app.utils.inputStream
import io.legado.app.utils.readUri
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi
import splitties.init.appCtx
import java.io.FileOutputStream

/**
 * 书籍元信息编辑（落文 Compose 壳宿主）。
 *
 * 表单回填 / 封面选图契约 / 元数据同步确认链 / 封面落盘 IO 原样保留，仍走 `BookInfoEditViewModel`；
 * 旧 TextInputLayout + Spinner 表单由 Compose 表单替换。类名与 Manifest 入口不变。
 */
class BookInfoEditActivity :
    VMBaseActivity<ViewBinding, BookInfoEditViewModel>(),
    ChangeCoverDialog.CallBack {

    override val viewModel by viewModels<BookInfoEditViewModel>()

    override val isComposeContentView = true

    private var book by mutableStateOf<Book?>(null)
    private var bookName by mutableStateOf("")
    private var bookAuthor by mutableStateOf("")
    private var bookTypeIndex by mutableStateOf(0)
    private var coverUrl by mutableStateOf("")
    private var bookIntro by mutableStateOf("")

    private val selectCover = registerForActivityResult(HandleFileContract()) {
        it.uri?.let { uri ->
            coverChangeTo(uri)
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        viewModel.bookData.observe(this) { upView(it) }
        viewModel.saved.observe(this) { saved ->
            if (saved) {
                setResult(RESULT_OK)
                finish()
            }
        }
        if (viewModel.bookData.value == null) {
            intent.getStringExtra("bookUrl")?.let {
                viewModel.loadBook(it)
            }
        }
    }

    override fun renderCompose() {
        setContent {
            BookInfoEditScreen(
                bookName = bookName,
                bookAuthor = bookAuthor,
                bookTypeIndex = bookTypeIndex,
                coverUrl = coverUrl,
                bookIntro = bookIntro,
                onNameChange = { bookName = it },
                onAuthorChange = { bookAuthor = it },
                onTypeChange = { bookTypeIndex = it },
                onCoverUrlChange = { coverUrl = it },
                onIntroChange = { bookIntro = it },
                onPickCover = { showDialogFragment(ChangeCoverDialog(book?.name ?: "", book?.author ?: "")) },
                onSelectCover = { selectCover.launch { mode = HandleFileContract.IMAGE } },
                onRefreshCover = ::refreshCover,
                onSave = ::saveData,
                onBack = { onBackPressedDispatcher.onBackPressed() },
            )
        }
    }

    private fun upView(book: Book) {
        this.book = book
        bookName = book.name
        bookAuthor = book.author
        bookTypeIndex = when {
            book.isVideo -> 4
            book.isImage -> 2
            book.isAudio -> 1
            else -> 0
        }
        coverUrl = (book.customCoverUrl?.takeIf { it.isNotEmpty() } ?: book.coverUrl).orEmpty()
        bookIntro = book.getDisplayIntro().orEmpty()
    }

    private fun refreshCover() {
        viewModel.book?.customCoverUrl = coverUrl
        viewModel.book?.persistedCoverUrl = null
    }

    private fun saveData() {
        val oldBook = viewModel.book ?: return
        val book = oldBook.copy()
        book.name = bookName
        if (book.name.isBlank()) {
            toastOnUi(getString(R.string.no_book_name))
            return
        }
        book.author = bookAuthor
        val local = if (book.isLocal) BookType.local else 0
        val bookType = when (bookTypeIndex) {
            4 -> BookType.video or local
            2 -> BookType.image or local
            1 -> BookType.audio or local
            else -> BookType.text or local
        }
        book.removeType(BookType.video, BookType.local, BookType.image, BookType.audio, BookType.text)
        book.addType(bookType)
        val customCoverUrl = coverUrl.takeIf { it.isNotEmpty() }
        if (hasEditedNetworkCover(customCoverUrl, book.customCoverUrl, book.coverUrl)) {
            book.persistedCoverUrl = null
        }
        book.customCoverUrl = if (customCoverUrl == book.coverUrl) null else customCoverUrl
        val customIntro = bookIntro
        book.customIntro = if (customIntro == book.intro) null else customIntro
        val changed = oldBook.name != book.name || oldBook.author != book.author
        if (changed && AppConfig.bookMetadataSync == "ask") {
            alert(R.string.book_metadata_sync) {
                setMessage(R.string.book_metadata_sync_question)
                positiveButton(R.string.book_metadata_sync_always) { viewModel.saveBook(oldBook, book, true) }
                negativeButton(R.string.book_metadata_sync_never) { viewModel.saveBook(oldBook, book, false) }
                neutralButton(R.string.cancel)
            }
        } else {
            viewModel.saveBook(oldBook, book, AppConfig.bookMetadataSync == "always")
        }
    }

    override fun coverChangeTo(coverUrl: String) {
        viewModel.book?.customCoverUrl = coverUrl
        viewModel.book?.persistedCoverUrl = null
        this.coverUrl = coverUrl
    }

    private fun coverChangeTo(uri: Uri) {
        if (uri.scheme?.lowercase() in listOf("http", "https")) {
            coverChangeTo(uri.toString())
            return
        }
        readUri(uri) { fileDoc, inputStream ->
            runCatching {
                inputStream.use {
                    var file = this.externalFiles
                    val suffix = if (fileDoc.name.contains(".9.png", true)) {
                        ".9.png"
                    } else {
                        "." + fileDoc.name.substringAfterLast(".")
                    }
                    val fileName = uri.inputStream(this).getOrThrow().use {
                        MD5Utils.md5Encode(it) + suffix
                    }
                    file = FileUtils.createFileIfNotExist(file, "covers", fileName)
                    FileOutputStream(file).use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                    coverChangeTo(file.absolutePath)
                }
            }.onFailure {
                appCtx.toastOnUi(it.localizedMessage)
            }
        }
    }

}
