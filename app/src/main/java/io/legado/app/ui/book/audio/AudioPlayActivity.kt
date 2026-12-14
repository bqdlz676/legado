package io.legado.app.ui.book.audio

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.doOnLayout
import androidx.core.view.doOnNextLayout
import androidx.lifecycle.lifecycleScope
import androidx.viewbinding.ViewBinding
import com.dirror.lyricviewx.LyricEntry
import com.dirror.lyricviewx.LyricUtil
import com.dirror.lyricviewx.LyricViewX
import com.dirror.lyricviewx.OnPlayClickListener
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.BookType
import io.legado.app.constant.EventBus
import io.legado.app.constant.Status
import io.legado.app.constant.Theme
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.replaceBookAfterSourceChange
import io.legado.app.databinding.DialogDownloadChoiceBinding
import io.legado.app.help.audio.AudioCacheManager
import io.legado.app.help.audio.AudioCachePolicy
import io.legado.app.help.book.isAudio
import io.legado.app.help.book.removeType
import io.legado.app.help.book.simulatedTotalChapterNum
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.AudioCacheKey
import io.legado.app.model.AudioCacheStateChanged
import io.legado.app.model.AudioPlay
import io.legado.app.model.SourceCallBack
import io.legado.app.service.AudioCacheService
import io.legado.app.service.AudioPlayService
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.audio.config.AudioSkipCredits
import io.legado.app.ui.book.changesource.ChangeBookSourceDialog
import io.legado.app.ui.book.search.SourceCompareSheetDialog
import io.legado.app.ui.book.source.edit.BookSourceEditActivity
import io.legado.app.ui.book.toc.TocActivityResult
import io.legado.app.ui.file.HandleFileContract
import io.legado.app.ui.login.SourceLoginActivity
import io.legado.app.ui.widget.dialog.SleepTimerDialog
import io.legado.app.ui2.skin.spec.SkinRegistry
import io.legado.app.utils.StartActivityContract
import io.legado.app.utils.dpToPx
import io.legado.app.utils.gone
import io.legado.app.utils.invisible
import io.legado.app.utils.observeEvent
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.postEvent
import io.legado.app.utils.sendToClip
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.startActivityForBook
import io.legado.app.utils.toDurationTime
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.visible
import io.legado.app.ui.components.ToolAction
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.model.SkinId
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Default
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * 音频播放页宿主（旧 View 九页 Compose 装配第一页样板）。
 *
 * 画面层由 [AudioPlayScreen] 自绘；本类只保留原有业务链路：ViewModel 初始化、音频播放
 * Service / [AudioPlay] 回调注册、定时与倍速、章节跳转、菜单动作、缓存清理、源编辑与换源。
 * 播放控制 / 定时器 / MediaPlayer 实现不随画面搬迁。
 */
@SuppressLint("ObsoleteSdkInt")
class AudioPlayActivity :
    VMBaseActivity<ViewBinding, AudioPlayViewModel>(toolBarTheme = Theme.Dark),
    ChangeBookSourceDialog.CallBack,
    AudioPlay.CallBack,
    SleepTimerDialog.CallBack {

    override val viewModel by viewModels<AudioPlayViewModel>()

    override val isComposeContentView = true

    // ── 画面快照：值取自 AudioPlay / ViewModel 真值，本类不另立播放状态 ──

    private var titleState by mutableStateOf("")
    private var coverPathState by mutableStateOf<String?>(null)
    private var subtitleState by mutableStateOf("")
    private var chapterIndexState by mutableStateOf<String?>(null)
    private var durTimeState by mutableStateOf("")
    private var allTimeState by mutableStateOf("")
    private var progressState by mutableStateOf(0)
    private var bufferState by mutableStateOf(0)
    private var maxProgressState by mutableStateOf(0)
    private var speedLabelState by mutableStateOf<String?>(null)
    private var timerLabelState by mutableStateOf<String?>(null)
    private var playIconResState by mutableStateOf(R.drawable.ic_play_24dp)
    private var prevEnabledState by mutableStateOf(false)
    private var nextEnabledState by mutableStateOf(false)
    private var playModeIconResState by mutableStateOf(AudioPlay.playMode.iconRes)
    private var loadingState by mutableStateOf(false)
    private var customBtnVisibleState by mutableStateOf(false)
    private var loginVisibleState by mutableStateOf(false)
    private val speedAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M

    private val speedControlPopup by lazy { SliderPopup(this, SliderPopup.SPEED) }
    private var adjustProgress = false
    private var playMode = AudioPlay.PlayMode.LIST_END_STOP
    private var lyricOn = false
    private var oldLyric: String? = null
    private var lyricPresentState by mutableStateOf(false)
    private var pendingAudioCacheAction: (() -> Unit)? = null
    private var lyricView: LyricViewX? = null

    private val tocActivityResult = registerForActivityResult(TocActivityResult()) {
        it?.let {
            if (it[0] != AudioPlay.book?.durChapterIndex
                || it[1] == 0
            ) {
                AudioPlay.skipTo(it[0] as Int)
            }
        }
    }
    private val sourceEditResult =
        registerForActivityResult(StartActivityContract(BookSourceEditActivity::class.java)) {
            if (it.resultCode == RESULT_OK) {
                viewModel.upSource()
            }
        }
    private val audioCacheDirSelect = registerForActivityResult(HandleFileContract()) { result ->
        val treeUri = result.uri?.toString()
        if (treeUri == null) {
            pendingAudioCacheAction = null
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            val available = withContext(IO) {
                runCatching { AudioCacheManager.isCacheDirAvailable(treeUri) }
                    .getOrDefault(false)
            }
            if (available) {
                if (AppConfig.audioCacheTreeUri != treeUri) {
                    AudioCacheService.stop(this@AudioPlayActivity)
                }
                AppConfig.audioCacheTreeUri = treeUri
                toastOnUi(R.string.audio_cache_folder_selected)
                pendingAudioCacheAction?.invoke()
            } else {
                toastOnUi(R.string.audio_cache_folder_invalid)
            }
            pendingAudioCacheAction = null
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        onBackPressedDispatcher.addCallback(this) { finish() }
        AudioPlay.register(this)
        viewModel.titleData.observe(this) { name ->
            titleState = name
            val lyric = AudioPlay.durChapter?.getVariable("lyric")?.takeIf { it.isNotBlank() }
            upLyric(lyric ?: AudioPlay.durLyric)
        }
        viewModel.coverData.observe(this) {
            upCover(it)
        }
        viewModel.customBtnListData.observe(this) {
            customBtnVisibleState = it == true
            loginVisibleState = AudioPlay.bookSource?.hasLogin() == true
        }
        viewModel.initData(
            intent = intent,
            success = { },
            error = ::finishAfterInitError,
        )
    }

    private fun finishAfterInitError() {
        super.finish()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val requestedBookUrl = intent.getStringExtra("bookUrl")
        if (shouldReuseCurrentAudioPlay(requestedBookUrl, AudioPlay.book?.bookUrl)) return
        viewModel.initData(
            intent = intent,
            success = { },
            error = ::finishAfterInitError,
        )
    }

    override fun renderCompose() {
        setContent {
            SkinProvider(SkinRegistry.byId(SkinId(AppConfig.uiSkinId))) {
                AudioPlayScreen(
                    state = AudioPlayUiState(
                        title = titleState,
                        coverPath = coverPathState,
                        coverSourceOrigin = AudioPlay.book?.getCoverSourceOrigin(),
                        subtitle = subtitleState,
                        chapterIndex = chapterIndexState,
                        durTime = durTimeState,
                        allTime = allTimeState,
                        progress = progressState,
                        buffer = bufferState,
                        maxProgress = maxProgressState,
                        speedLabel = speedLabelState,
                        timerLabel = timerLabelState,
                        playIconRes = playIconResState,
                        prevEnabled = prevEnabledState,
                        nextEnabled = nextEnabledState,
                        playModeIconRes = playModeIconResState,
                        loading = loadingState,
                        speedAvailable = speedAvailable,
                        hasBook = AudioPlay.book != null,
                        chapterCount = AudioPlay.simulatedChapterSize,
                        active = AudioPlay.status == Status.PLAY || AudioPlay.status == Status.PAUSE,
                        lyricPresent = lyricPresentState,
                    ),
                    labels = AudioPlayLabels(
                        loading = getString(R.string.loading),
                        emptyMessage = getString(R.string.no_book),
                        timer = getString(R.string.set_timer),
                        speed = getString(R.string.speed_control),
                        previous = getString(R.string.skip_previous),
                        next = getString(R.string.skip_next),
                        playMode = getString(R.string.play_mode),
                        chapterList = getString(R.string.chapter_list),
                        play = getString(R.string.audio_play),
                        pause = getString(R.string.pause),
                    ),
                    actions = AudioPlayActions(
                        onBack = { onBackPressedDispatcher.onBackPressed() },
                        onTogglePlay = { playButton() },
                        onStopLongClick = { AudioPlay.stop() },
                        onPrev = { AudioPlay.prev() },
                        onNext = { AudioPlay.next() },
                        onPlayMode = { AudioPlay.changePlayMode() },
                        onChapterList = {
                            AudioPlay.book?.let { tocActivityResult.launch(it.bookUrl) }
                        },
                        onTimer = {
                            showDialogFragment(
                                SleepTimerDialog.newInstance(
                                    AudioPlayService.timeMinute,
                                    AudioPlayService.chapterToStop,
                                    useEpisodes = true,
                                )
                            )
                        },
                        onSpeed = { showSpeedControl() },
                        onSeek = { progress ->
                            adjustProgress = true
                            progressState = progress
                            durTimeState = progress.toDurationTime()
                        },
                        onSeekFinish = { progress ->
                            adjustProgress = false
                            AudioPlay.adjustProgress(progress)
                        },
                    ),
                    menuActions = buildMenuActions(),
                    onLyricViewReady = ::onLyricViewAttached,
                )
            }
        }
    }

    // ── 菜单动作（旧 options menu 条目逐条承接进溢出菜单） ──

    private fun buildMenuActions(): List<ToolAction> = buildList {
        if (customBtnVisibleState) {
            add(ToolAction(getString(R.string.custom_button), onClick = {
                AudioPlay.bookSource?.let { source ->
                    AudioPlay.book?.let { book ->
                        SourceCallBack.callBackBtn(
                            this@AudioPlayActivity,
                            SourceCallBack.CLICK_CUSTOM_BUTTON,
                            source,
                            book,
                            AudioPlay.durChapter,
                            BookType.audio
                        )
                    }
                }
            }))
        }
        add(ToolAction(getString(R.string.change_origin), onClick = {
            AudioPlay.book?.let {
                showDialogFragment(SourceCompareSheetDialog.newInstance(it))
            }
        }))
        if (loginVisibleState) {
            add(ToolAction(getString(R.string.login), onClick = {
                startActivity<SourceLoginActivity> {
                    putExtra("bookType", BookType.audio)
                }
            }))
        }
        add(ToolAction(getString(R.string.audio_play_wake_lock), onClick = {
            AppConfig.audioPlayUseWakeLock = !AppConfig.audioPlayUseWakeLock
        }))
        add(ToolAction(getString(R.string.copy_play_url), onClick = {
            AudioPlay.book?.let {
                val url = AudioPlay.durPlayUrl.ifBlank {
                    AudioPlay.durChapter?.resourceUrl.orEmpty()
                }
                SourceCallBack.callBackBtn(
                    this@AudioPlayActivity,
                    SourceCallBack.CLICK_COPY_PLAY_URL,
                    AudioPlay.bookSource,
                    it,
                    AudioPlay.durChapter,
                    BookType.audio,
                    url
                ) {
                    sendToClip(url)
                }
            }
        }))
        add(ToolAction(getString(R.string.audio_cache_select_folder), onClick = { selectAudioCacheFolder() }))
        add(ToolAction(getString(R.string.audio_cache_range), onClick = { showAudioCacheRange() }))
        add(ToolAction(getString(R.string.audio_cache_clear_current_chapter), onClick = { clearCurrentAudioCache() }))
        add(ToolAction(getString(R.string.edit_book_source), onClick = {
            AudioPlay.bookSource?.let {
                sourceEditResult.launch {
                    putExtra("sourceUrl", it.bookSourceUrl)
                }
            }
        }))
        add(ToolAction(getString(R.string.skip_book_credits), onClick = {
            AudioPlay.book?.let {
                showDialogFragment(AudioSkipCredits.newInstance(it))
            }
        }))
        add(ToolAction(getString(R.string.log), onClick = { showDialogFragment<AppLogDialog>() }))
    }

    private fun selectAudioCacheFolder(onSelected: (() -> Unit)? = null) {
        pendingAudioCacheAction = onSelected
        audioCacheDirSelect.launch {
            title = getString(R.string.audio_cache_select_folder)
            mode = HandleFileContract.DIR_SYS
        }
    }

    private fun ensureAudioCacheFolder(action: () -> Unit) {
        val treeUri = AppConfig.audioCacheTreeUri
        lifecycleScope.launch {
            val available = withContext(IO) {
                runCatching { AudioCacheManager.isCacheDirAvailable(treeUri) }
                    .getOrDefault(false)
            }
            if (available) {
                action()
            } else {
                toastOnUi(
                    if (treeUri.isNullOrBlank()) R.string.audio_cache_folder_not_set
                    else R.string.audio_cache_folder_invalid
                )
                selectAudioCacheFolder(action)
            }
        }
    }

    private fun showAudioCacheRange() {
        val book = AudioPlay.book ?: return
        val chapterCount = AudioPlay.simulatedChapterSize.takeIf { it > 0 }
            ?: book.simulatedTotalChapterNum()
        if (chapterCount <= 0) return
        alert(titleResource = R.string.audio_cache_range) {
            val dialogBinding = DialogDownloadChoiceBinding.inflate(layoutInflater).apply {
                editStart.setText((AudioPlay.durChapterIndex + 1).toString())
                editEnd.setText(chapterCount.toString())
            }
            customView { dialogBinding.root }
            okButton {
                val start = dialogBinding.editStart.text?.toString()?.trim()?.toIntOrNull()
                val end = dialogBinding.editEnd.text?.toString()?.trim()?.toIntOrNull()
                val range = AudioCachePolicy.normalizeRange(
                    start = start?.minus(1) ?: -1,
                    endInclusive = end?.minus(1) ?: -1,
                    chapterCount = chapterCount,
                )
                if (range == null) {
                    toastOnUi(R.string.error_scope_input)
                    return@okButton
                }
                ensureAudioCacheFolder {
                    AudioCacheService.start(
                        this@AudioPlayActivity,
                        book.bookUrl,
                        range.first,
                        range.last,
                    )
                    toastOnUi(R.string.audio_cache_start_range)
                }
            }
            cancelButton()
        }
    }

    private fun clearCurrentAudioCache() {
        val book = AudioPlay.book ?: return
        val chapter = AudioPlay.durChapter ?: return
        ensureAudioCacheFolder {
            val treeUri = AppConfig.audioCacheTreeUri
            lifecycleScope.launch {
                val removed = withContext(IO) {
                    runCatching {
                        AudioCacheManager.removeCachedChapter(
                            treeUri,
                            book.bookUrl,
                            chapter,
                        )
                    }.getOrDefault(false)
                }
                if (removed) {
                    postEvent(
                        EventBus.AUDIO_CACHE_CHANGED,
                        AudioCacheStateChanged(
                            bookUrl = book.bookUrl,
                            key = AudioCacheKey.from(chapter),
                            cached = false,
                            treeUri = treeUri,
                        )
                    )
                    toastOnUi(R.string.audio_cache_current_chapter_cleared)
                } else {
                    toastOnUi(R.string.audio_cache_current_chapter_not_found)
                }
            }
        }
    }

    private fun updatePlayModeIcon() {
        playModeIconResState = playMode.iconRes
    }

    private fun upCover(path: String?) {
        coverPathState = path
    }

    /**
     * 歌词下发入口（AudioPlay.CallBack）。来源裁定：缓存音频旁同名 .lrc 优先，书源 LRC 兜底；
     * 仅元数据 / 无时间轴行时按无歌词处理，画面落占位而不是空视图。
     */
    override fun upLyric(lyric: String?) {
        val sourceLrc = AudioLyricResolver.normalize(lyric)
        if (oldLyric == sourceLrc) return
        oldLyric = sourceLrc
        lyricPresentState = false
        if (sourceLrc == null) {
            lyricView?.gone()
            return
        }
        lifecycleScope.launch {
            val resolved = withContext(Default) {
                val localLrc = runCatching {
                    AudioLyricLocalSource.readSiblingLrc(AudioPlay.durMediaUrl)
                }.getOrNull()
                AudioLyricResolver.resolve(localLrc, sourceLrc)
            }
            if (oldLyric != sourceLrc) return@launch
            // Sources may return only LRC metadata when no subtitles are available.
            var lyricEntries = withContext(Default) {
                LyricUtil.parseLrc(arrayOf(resolved.text, null))
            }
            // 本地同名 .lrc 若只有元数据 / 无时间轴行，回退再试书源 LRC，不把有效源歌词 let 掉。
            if (lyricEntries.isNullOrEmpty()) {
                lyricEntries = withContext(Default) {
                    LyricUtil.parseLrc(arrayOf(sourceLrc, null))
                }
            }
            if (lyricEntries.isNullOrEmpty()) {
                lyricView?.gone()
                return@launch
            }
            lyricPresentState = true
            feedLyricToView(sourceLrc, lyricEntries)
        }
    }

    /** 歌词视图就绪回调：视图晚于歌词到达时补喂当前歌词并对齐当前播放进度。 */
    private fun onLyricViewAttached(view: LyricViewX) {
        lyricView = view
        val retained = oldLyric ?: return
        lifecycleScope.launch {
            val lyricEntries = withContext(Default) {
                LyricUtil.parseLrc(arrayOf(retained, null))
            }
            if (oldLyric != retained || lyricEntries.isNullOrEmpty()) return@launch
            feedLyricToView(retained, lyricEntries)
        }
    }

    private fun feedLyricToView(
        sourceLrc: String,
        lyricEntries: List<LyricEntry>,
    ) {
        val view = lyricView ?: return
        if (!lyricOn) {
            lyricOn = true
            view.apply {
                setLabel("")
                setNormalTextSize(50F)
                setCurrentTextSize(60F)
                // 旧 View 页运行期读不到 CompositionLocal：时间轴着色回落默认皮肤 accent 静态档。
                setTimelineTextColor(Color(SkinRegistry.default.palette.accent).toArgb())
                setDraggable(true, object : OnPlayClickListener {
                    override fun onPlayClick(time: Long): Boolean {
                        AudioPlay.adjustProgress(time.toInt())
                        playButton(false)
                        return true
                    }
                })
            }
        }
        // Keep lyrics out of the draw pass until ConstraintLayout has assigned their width.
        view.invisible()
        fun loadLyricWhenWide(target: android.view.View) {
            if (oldLyric != sourceLrc) return
            // LyricViewX subtracts 16dp padding on both sides before building StaticLayout.
            if (target.width <= 32.dpToPx()) {
                target.doOnNextLayout(::loadLyricWhenWide)
            } else {
                view.loadLyric(lyricEntries)
                view.visible()
                upLyricP(AudioPlay.durChapterPos)
            }
        }
        view.doOnLayout(::loadLyricWhenWide)
    }

    override fun upLyricP(position: Int) {
        lyricView?.updateTime(position.toLong(), false)
    }

    private fun playButton(noLyr: Boolean = true) {
        val status = AudioPlay.status
        when (status) {
            Status.PLAY if noLyr -> {
                AudioPlay.pause(this)
            }
            Status.PAUSE -> {
                AudioPlay.resume(this)
            }
            else -> {
                AudioPlay.loadOrUpPlayUrl()
            }
        }
    }

    override val oldBook: Book?
        get() = AudioPlay.book

    override fun changeTo(
        source: BookSource,
        book: Book,
        toc: List<BookChapter>,
        onSuccess: () -> Unit,
    ) {
        if (book.isAudio) {
            viewModel.changeTo(source, book, toc, onSuccess)
        } else {
            AudioPlay.stop()
            lifecycleScope.launch {
                withContext(IO) {
                    AudioPlay.book?.migrateTo(book, toc)
                    book.removeType(BookType.updateError)
                    replaceBookAfterSourceChange(AudioPlay.book, book, toc)
                }
                onSuccess()
                startActivityForBook(book)
                finish()
            }
        }
    }

    override fun finish() {
        val book = AudioPlay.book ?: return super.finish()
        if (AudioPlay.inBookshelf) {
            callBackBookEnd()
            return super.finish()
        }
        if (!AppConfig.showAddToShelfAlert) {
            callBackBookEnd()
            viewModel.removeFromBookshelf { super.finish() }
        } else {
            alert(title = getString(R.string.add_to_bookshelf)) {
                setMessage(getString(R.string.check_add_bookshelf, book.name))
                okButton {
                    AudioPlay.book?.removeType(BookType.notShelf)
                    AudioPlay.book?.save()
                    SourceCallBack.callBackBook(SourceCallBack.ADD_BOOK_SHELF, AudioPlay.bookSource, AudioPlay.book)
                    AudioPlay.inBookshelf = true
                    setResult(RESULT_OK)
                }
                noButton {
                    callBackBookEnd()
                    viewModel.removeFromBookshelf { super.finish() }
                }
            }
        }
    }

    private fun callBackBookEnd() {
        SourceCallBack.callBackBook(SourceCallBack.END_READ, AudioPlay.bookSource, AudioPlay.book, AudioPlay.durChapter)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (AudioPlay.status != Status.PLAY) {
            AudioPlay.stop()
        }
        AudioPlay.unregister(this)
    }

    @SuppressLint("SetTextI18n")
    override fun observeLiveBus() {
        observeEvent<Boolean>(EventBus.MEDIA_BUTTON) {
            if (it) {
                playButton()
            }
        }
        observeEventSticky<Int>(EventBus.AUDIO_STATE) {
            AudioPlay.status = it
            if (it == Status.PLAY) {
                playIconResState = R.drawable.ic_pause_24dp
            } else {
                playIconResState = R.drawable.ic_play_24dp
            }
        }
        observeEventSticky<String>(EventBus.AUDIO_SUB_TITLE) {
            subtitleState = it
            val chapterSize = AudioPlay.simulatedChapterSize
            if (chapterSize > 0) {
                chapterIndexState = getString(
                    R.string.audio_chapter_progress,
                    AudioPlay.durChapterIndex + 1,
                    chapterSize,
                )
            } else {
                chapterIndexState = null
            }
            prevEnabledState = AudioPlay.durChapterIndex > 0
            nextEnabledState =
                AudioPlay.durChapterIndex < AudioPlay.simulatedChapterSize - 1
        }
        observeEventSticky<Int>(EventBus.AUDIO_SIZE) {
            maxProgressState = it
            allTimeState = it.toDurationTime()
        }
        observeEventSticky<Int>(EventBus.AUDIO_PROGRESS) {
            if (!adjustProgress) progressState = it
            durTimeState = it.toDurationTime()
        }
        observeEventSticky<Int>(EventBus.AUDIO_BUFFER_PROGRESS) {
            bufferState = it
        }
        observeEventSticky<Float>(EventBus.AUDIO_SPEED) {
            if (it == 1f) {
                speedLabelState = null
            } else {
                speedLabelState = String.format(Locale.ROOT, "%.1fX", it)
            }
        }
        observeEventSticky<Int>(EventBus.AUDIO_DS) { upTimerText() }
        observeEventSticky<Int>(EventBus.AUDIO_CHAPTER_STOP) { upTimerText() }
        observeEventSticky<AudioPlay.PlayMode>(EventBus.PLAY_MODE_CHANGED) {
            playMode = it
            updatePlayModeIcon()
        }
    }

    private fun upTimerText() {
        val chapter = AudioPlayService.chapterToStop
        val minute = AudioPlayService.timeMinute
        when {
            chapter > 0 -> timerLabelState = getString(R.string.audio_stop_chapters, chapter)
            minute > 0 -> timerLabelState = getString(R.string.timer_m, minute)
            else -> timerLabelState = null
        }
    }

    override fun onSleepTimerMinute(minute: Int) {
        AudioPlay.setTimer(minute)
    }

    override fun onSleepTimerChapter(count: Int) {
        AudioPlay.setChapterStop(count)
    }

    override fun upLoading(loading: Boolean) {
        runOnUiThread {
            loadingState = loading
        }
    }

    private fun showSpeedControl() {
        speedControlPopup.showAtLocation(window.decorView, Gravity.TOP, 0, 100.dpToPx())
    }
}
