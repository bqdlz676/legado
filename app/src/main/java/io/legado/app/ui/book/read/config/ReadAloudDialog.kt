package io.legado.app.ui.book.read.config

import android.content.DialogInterface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import io.legado.app.R
import io.legado.app.base.BaseDialogFragment
import io.legado.app.constant.EventBus
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.components.InkBottomSheet
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.widget.dialog.SleepTimerDialog
import io.legado.app.utils.observeEvent
import io.legado.app.utils.showDialogFragment

/**
 * 阅读页朗读控制面板（旧 `dialog_read_aloud.xml` / `DialogReadAloudBinding` 链已替换为 Compose
 * [ReadAloudPanel]，外壳走 [InkBottomSheet] 磨砂毛玻璃 + 暖金描边 + spring 进出）。
 *
 * 对外口径逐字保留：[CallBack] 四个回调归宿不变；引擎切换仍拉起 [SpeakEngineDialog]；
 * 定时仍走 [SleepTimerDialog]；语速 / 跟随系统 / 定时落点实时写回 `AppConfig` 既有键并调
 * `ReadAloud.upTtsSpeechRate` / `ReadAloud.setTimer` 即时生效；目录 / 主菜单 / 后台 / 设置
 * 四入口原样接通。组合层不持 VM / DAO / 位图。
 */
class ReadAloudDialog : BaseDialogFragment(R.layout.dialog_read_aloud),
    SpeakEngineDialog.CallBack,
    SleepTimerDialog.CallBack {

    private val callBack: CallBack? get() = activity as? CallBack

    /** 播放态：旧 BaseReadAloudService.pause 取反（true=正在朗读）。 */
    private var playing by mutableStateOf(!BaseReadAloudService.pause)

    /** 当前引擎展示名（旧 tv_engine_name）。 */
    private var engineName by mutableStateOf("")

    /** 定时滑杆现值（分钟，0..180）。 */
    private var timerMinutes by mutableStateOf(0)

    /** 定时标签口径：章节停优先，其次分钟，最后未设置。 */
    private var chapterToStop by mutableStateOf(BaseReadAloudService.chapterToStop)
    private var timeMinute by mutableStateOf(BaseReadAloudService.timeMinute)

    /** 语速档位 0..45（旧 seek_tts_speechRate）。 */
    private var speechRate by mutableStateOf(AppConfig.ttsSpeechRate)

    /** 跟随系统语速（旧 cb_tts_follow_sys → AppConfig.ttsFlowSys）。 */
    private var followSystem by mutableStateOf(AppConfig.ttsFlowSys)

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

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        (activity as ReadBookActivity).bottomDialog--
    }

    override fun onCreateView(
        inflater: android.view.LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        engineName = ReadAloud.getEngineName(requireContext())
        timerMinutes = when {
            BaseReadAloudService.timeMinute > 0 -> BaseReadAloudService.timeMinute
            BaseReadAloudService.chapterToStop > 0 -> 0
            else -> AppConfig.ttsTimer
        }
        return ComposeView(requireContext()).apply {
            setContent {
                InkBottomSheet(
                    visible = true,
                    onDismiss = { dismissAllowingStateLoss() },
                    state = ComponentVisualState.DEFAULT,
                    title = "",
                ) {
                    ReadAloudPanel(
                        state = ReadAloudState(
                            playing = playing,
                            engineName = engineName,
                            timerMinutes = timerMinutes,
                            timerLabel = timerLabel(),
                            speechRate = speechRate,
                            speechRateLabel = speechRateLabel(),
                            followSystem = followSystem,
                        ),
                        labels = ReadAloudLabels(
                            playingTitle = getString(R.string.read_aloud_t),
                            pausedTitle = getString(R.string.read_aloud_pause),
                            engineTitle = getString(R.string.speak_engine),
                            timerTitle = getString(R.string.set_timer),
                            timerOpenLabel = getString(R.string.sleep_timer_title),
                            speedTitle = getString(R.string.read_aloud_speed),
                            followSystem = getString(R.string.flow_sys),
                            reduceLabel = getString(R.string.tts_speech_reduce),
                            addLabel = getString(R.string.tts_speech_add),
                            prevChapter = getString(R.string.previous_chapter),
                            prevSentence = getString(R.string.prev_sentence),
                            playLabel = getString(R.string.audio_play),
                            pauseLabel = getString(R.string.pause),
                            stopLabel = getString(R.string.stop),
                            nextSentence = getString(R.string.next_sentence),
                            nextChapter = getString(R.string.next_chapter),
                            catalog = getString(R.string.chapter_list),
                            mainMenu = getString(R.string.main_menu),
                            backstage = getString(R.string.to_backstage),
                            setting = getString(R.string.setting),
                        ),
                        actions = ReadAloudActions(
                            onPickEngine = {
                                SpeakEngineDialog().show(childFragmentManager, "speakEngineDialog")
                            },
                            onPrevChapter = {
                                if (ReadAloud.followReadAloudPosition) {
                                    ReadAloud.prevChapter(requireContext())
                                } else {
                                    ReadBook.moveToPrevChapter(upContent = true, toLast = false)
                                }
                            },
                            onPrevSentence = { ReadAloud.prevParagraph(requireContext()) },
                            onPlayPause = { callBack?.onClickReadAloud() },
                            onStop = {
                                ReadAloud.stop(requireContext())
                                dismissAllowingStateLoss()
                            },
                            onNextSentence = { ReadAloud.nextParagraph(requireContext()) },
                            onNextChapter = {
                                if (ReadAloud.followReadAloudPosition) {
                                    ReadAloud.nextChapter(requireContext())
                                } else {
                                    ReadBook.moveToNextChapter(upContent = true)
                                }
                            },
                            onTimerChange = { minute ->
                                val clamped = minute.coerceIn(0, 180)
                                AppConfig.ttsTimer = clamped
                                timerMinutes = clamped
                                ReadAloud.setTimer(requireContext(), clamped)
                            },
                            onTimerLabelClick = {
                                showDialogFragment(
                                    SleepTimerDialog.newInstance(
                                        BaseReadAloudService.timeMinute,
                                        BaseReadAloudService.chapterToStop,
                                    )
                                )
                            },
                            onFollowSystemChange = { checked ->
                                followSystem = checked
                                AppConfig.ttsFlowSys = checked
                                upTtsSpeechRate()
                            },
                            onSpeechRateChange = { rate ->
                                speechRate = rate.coerceIn(0, 45)
                                AppConfig.ttsSpeechRate = speechRate
                                upTtsSpeechRate()
                            },
                            onSpeechReduce = {
                                if (speechRate > 0) {
                                    speechRate -= 1
                                    AppConfig.ttsSpeechRate = speechRate
                                    upTtsSpeechRate()
                                }
                            },
                            onSpeechAdd = {
                                if (speechRate < 45) {
                                    speechRate += 1
                                    AppConfig.ttsSpeechRate = speechRate
                                    upTtsSpeechRate()
                                }
                            },
                            onOpenCatalog = { callBack?.openChapterList() },
                            onOpenMainMenu = {
                                callBack?.showMenuBar()
                                dismissAllowingStateLoss()
                            },
                            onOpenBackstage = { callBack?.finish() },
                            onOpenSetting = {
                                ReadAloudConfigDialog().show(childFragmentManager, "readAloudConfigDialog")
                            },
                            onDismiss = { dismissAllowingStateLoss() },
                        ),
                    )
                }
            }
        }
    }

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        val bottomDialog = (activity as ReadBookActivity).bottomDialog++
        if (bottomDialog > 0) {
            dismiss()
        }
    }

    /** 语速落点即时生效：刷新引擎语速；朗读中先暂停再续读，与旧 upTtsSpeechRate 同口径。 */
    private fun upTtsSpeechRate() {
        ReadAloud.upTtsSpeechRate(requireContext())
        if (!BaseReadAloudService.pause) {
            ReadAloud.pause(requireContext())
            ReadAloud.resume(requireContext())
        }
    }

    /** 定时标签：章节停 > 0 报章节数，否则分钟数，都为零报未设置。 */
    private fun timerLabel(): String = when {
        chapterToStop > 0 -> getString(R.string.sleep_timer_chapters, chapterToStop)
        timeMinute > 0 -> getString(R.string.timer_m, timeMinute)
        else -> getString(R.string.set_timer)
    }

    /** 语速回显：(档位 + 5) / 10f，与旧 tv_tts_speed_value 同换算。 */
    private fun speechRateLabel(): String = ((speechRate + 5) / 10f).toString()

    override fun upSpeakEngineSummary() {
        engineName = ReadAloud.getEngineName(requireContext())
    }

    override fun onSleepTimerMinute(minute: Int) {
        timeMinute = minute
        chapterToStop = 0
        ReadAloud.setTimer(requireContext(), minute)
    }

    override fun onSleepTimerChapter(count: Int) {
        chapterToStop = count
        ReadAloud.setChapterStop(requireContext(), count)
    }

    override fun observeLiveBus() {
        observeEvent<Int>(EventBus.ALOUD_STATE) {
            playing = !BaseReadAloudService.pause
        }
        observeEvent<Int>(EventBus.READ_ALOUD_DS) {
            timeMinute = it
            chapterToStop = 0
            timerMinutes = it
        }
        observeEvent<Int>(EventBus.READ_ALOUD_CHAPTER_STOP) {
            if (it > 0) {
                chapterToStop = it
                timerMinutes = 0
            }
        }
    }

    interface CallBack {
        fun showMenuBar()
        fun openChapterList()
        fun onClickReadAloud()
        fun backToSpeakingPosition()
        fun finish()
    }
}
