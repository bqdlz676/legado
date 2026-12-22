package io.legado.app.ui.book.read.tts

import android.app.Activity
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import io.legado.app.audio.TtsBoundary
import io.legado.app.audio.TtsBoundaryMessage
import io.legado.app.audio.TtsEngineBridge
import io.legado.app.audio.TtsIssue
import io.legado.app.audio.TtsPlaybackController
import io.legado.app.audio.TtsSegment
import io.legado.app.audio.drive.DriveModeController
import io.legado.app.audio.focus.FocusPhase
import io.legado.app.audio.focus.FocusScenario
import io.legado.app.audio.focus.FocusSessionController
import io.legado.app.audio.preview.SystemTtsPreviewSpeaker
import io.legado.app.audio.preview.TtsPreviewBridge
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.frostGlass
import io.legado.app.ui2.skin.compose.LocalSkin
import kotlinx.coroutines.delay
import java.util.Locale

/**
 * 阅读页朗读宿主装配（X80）：把 X74 的引擎桥 [TtsEngineBridge] 与进度控制器
 * [TtsPlaybackController] 挂进阅读页 chrome，面板 [TtsControlPanel] 以 Compose 覆盖层
 * 形式挂载，开合不重排正文阅读区。
 *
 * 〔职责边界〕
 *  - 宿主只做装配：持有桥与控制器、把控制器回调映射成面板快照、把面板动作槽接到控制器；
 *    断句 / 合成 / 进度估算仍归 X74 桥件，本层不重复实现。
 *  - 覆盖层与既有 [io.legado.app.ui.book.read.ink.ReaderSheetOverlay] 同口径：
 *    `window.addContentView` 全尺寸承载，不进入正文 View 层级，开合不滚动正文。
 *
 * 〔生命周期〕
 *  - [attach] 由阅读页在创建后调用；[release] 由阅读页 onDestroy 调用：先
 *    [TtsPlaybackController.release] 解绑进度监听并停队列，再 [TtsEngineBridge.shutdown]
 *    幂等释放引擎句柄，防止引擎泄漏；重复 release 安全。
 *  - 引擎惰性初始化：首次打开面板 / 首次播放时 [ensureEngine]，避免未用朗读也占引擎句柄。
 *
 * 〔正文口径〕[bindChapter] 接收阅读页给到的当前章真实正文；句段起止下标由控制器经
 * [TtsSegment] 原样回传，宿主不做二次换算；[onSegmentHighlight] 把当前句段（含真实
 * charStart / charEnd）上抛给阅读页高亮面。
 */
class TtsReaderHost(private val activity: Activity) {

    /** 当前句段高亮回执；参数为 null 表示无句段（换章 / 清空），阅读页据此清高亮。 */
    var onSegmentHighlight: ((TtsSegment?) -> Unit)? = null

    private val bridge = TtsEngineBridge(activity)
    private val controller = TtsPlaybackController(bridge)

    /** 试听一句桥：发声经系统 TTS 适配器注入，不改当前阅读位置。 */
    private val previewBridge = TtsPreviewBridge(SystemTtsPreviewSpeaker(bridge))

    /** 驾驶模式状态控制器：进度快照 / 遮罩文案 / 大按钮动作转发到内核。 */
    private val driveController = DriveModeController()

    /** 专注闭环控制器：计时 / 结算 / 摘要快照转发到内核。 */
    private val focusController = FocusSessionController()

    // —— 面板快照状态（Compose 状态，主线程读写）——
    private var panelOpen by mutableStateOf(false)
    private var issue by mutableStateOf<TtsBoundaryMessage?>(null)
    private var engineReady by mutableStateOf(false)
    private var engineDead by mutableStateOf(false)
    private var playing by mutableStateOf(false)
    private var currentSegment by mutableStateOf<TtsSegment?>(null)
    private var currentIndex by mutableStateOf(-1)
    private var segmentCount by mutableStateOf(0)
    private var remainingMs by mutableStateOf(0L)
    private var speed by mutableStateOf(1.0f)
    private var focusPickerOpen by mutableStateOf(false)
    private var driveExitConfirm by mutableStateOf(false)

    /** 专注场景目录：阅读 / 写作 / 沉思 / 自习；目录可在后续槽位接偏好记忆。 */
    private val focusScenarios = listOf(
        FocusScenario("read", "阅读"),
        FocusScenario("write", "写作"),
        FocusScenario("think", "沉思"),
        FocusScenario("study", "自习"),
    )

    private var engineInitStarted = false
    private var released = false
    // attach 挂进窗口的 Compose 覆盖层；release 时按引用从父视图移除，避免窗口层级残留。
    private var hostView: ComposeView? = null

    init {
        controller.onCurrentSegment = { segment ->
            currentSegment = segment
            currentIndex = segment.index
            segmentCount = controller.segmentCount
            onSegmentHighlight?.invoke(segment)
        }
        controller.onRemainingEstimate = { remainingMs = it }
        controller.onPlaybackStateChange = { playing = it }
        controller.onIssue = { issueType, detail ->
            issue = TtsBoundary.describe(issueType, detail)
            engineDead = true
            controller.markListenUnavailable()
        }
    }

    /** 挂载 Compose 覆盖层到阅读页窗口；重复调用安全（宿主由 Activity 单次持有）。 */
    fun attach() {
        val host = ComposeView(activity).apply {
            setContent { ReaderTtsOverlay() }
        }
        hostView = host
        // 全屏承载覆盖层：宽高均 MATCH_PARENT，参数走显式 import 的 ViewGroup，不写全限定名。
        activity.window.addContentView(
            host,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    /**
     * 灌入当前章真实正文。空正文时句段为空，面板走「暂无朗读内容」兜底；非空则断句并
     * 重置游标。重灌前控制器自行停掉旧 utterance（代数闸递增），不残留旧句朗读。
     */
    fun bindChapter(content: String) {
        if (released) return
        controller.bind(content)
        segmentCount = controller.segmentCount
        currentIndex = controller.currentIndexSnapshot
        currentSegment = controller.currentSegment()
        remainingMs = controller.estimateRemainingMs()
        playing = controller.isPlaying
        // 正文为空不制造引擎类边界横幅；引擎侧已有边界提示保留。
        if (content.isBlank()) {
            issue = issue?.takeIf { it.issue != TtsIssue.INIT_FAILED }
        }
        onSegmentHighlight?.invoke(currentSegment)
    }

    fun togglePanel() { if (panelOpen) closePanel() else openPanel() }

    fun openPanel() {
        panelOpen = true
        ensureEngine()
    }

    fun closePanel() { panelOpen = false }

    /** 释放控制器监听与引擎句柄；Activity 销毁时调用，幂等。 */
    fun release() {
        if (released) return
        released = true
        previewBridge.stopPreview()
        controller.release()
        bridge.shutdown()
        onSegmentHighlight = null
        // 覆盖层由 addContentView 挂进窗口，必须随 release 从父视图移除，否则窗口层级残留 ComposeView。
        hostView?.let { view -> (view.parent as? ViewGroup)?.removeView(view) }
        hostView = null
    }

    // —— 内部动作 ——

    private fun ensureEngine() {
        if (engineInitStarted || released) return
        engineInitStarted = true
        bridge.init(locale = Locale.CHINESE, listener = object : TtsEngineBridge.Listener {
            override fun onReady() {
                engineReady = true
                engineDead = false
                controller.reportEngineAvailability(hasEngine = true, voicePackOk = true, initOk = true)
            }

            override fun onIssue(issue: TtsIssue, detail: String) {
                this@TtsReaderHost.issue = TtsBoundary.describe(issue, detail)
                // 任一引擎 / 语言边界未解除前动作收口，避免空念；横幅指引用户去系统设置补齐。
                engineDead = true
                controller.markListenUnavailable()
            }
        })
    }

    private fun playPause() {
        if (released || engineDead) return
        ensureEngine()
        if (!engineReady) return
        if (playing) controller.pause() else controller.play()
    }

    private fun adjustSpeed(delta: Float) {
        val next = (speed + delta).coerceIn(0.5f, 2.0f)
        speed = next
        controller.setSpeed(next)
    }

    private fun panelState(): TtsPanelUiState {
        val driveSnap = driveController.snapshot()
        val focusSnap = focusController.snapshot()
        return TtsPanelUiState(
            playing = playing,
            currentIndex = currentIndex,
            segmentCount = segmentCount,
            speed = speed,
            remainingMs = remainingMs,
            issue = issue,
            segmentPreview = currentSegment?.text,
            actionsEnabled = engineReady && !engineDead,
            listenLabel = controller.listenState.label,
            trackOverflowHint = controller.activeTrackSet?.overflowHint,
            driveMaskedTitle = if (driveSnap.active) driveSnap.maskedTitle else null,
            focusSummary = if (focusSnap.phase == FocusPhase.SELECTING) null else focusSnap.summary,
            focusScenarios = focusScenarios,
            focusPickerOpen = focusPickerOpen,
            focusRunning = focusSnap.phase == FocusPhase.RUNNING,
            driveExitConfirm = driveExitConfirm,
            previewEnabled = engineReady && !engineDead,
        )
    }

    private fun panelActions() = TtsPanelActions(
        onPlayPause = { playPause() },
        onPrev = { controller.prev() },
        onNext = { controller.next() },
        onSpeedIncrease = { adjustSpeed(0.1f) },
        onSpeedDecrease = { adjustSpeed(-0.1f) },
        onPreview = { previewCurrentSentence() },
        onDriveToggle = { toggleDrive() },
        onFocusEnd = { endFocus() },
        onFocusPick = { scenario -> focusController.choose(scenario) },
        onFocusPickerToggle = { focusPickerOpen = !focusPickerOpen },
        onFocusStart = { startFocus() },
        onDriveExitConfirm = { confirmDriveExit() },
        onDriveExitCancel = { cancelDriveExit() },
    )

    /** 试听一句：快照当前位置后试播当前句；失败由内核静默跳过，不改阅读位置。 */
    private fun previewCurrentSentence() {
        if (released || engineDead) return
        val segment = currentSegment ?: return
        previewBridge.capturePosition(currentIndex)
        if (previewBridge.prepare(segment.text, speed, null)) {
            previewBridge.speakPreview()
        }
    }

    /** 驾驶模式进出切换；进入直接落内核，退出先弹确认卡片，确认 / 取消见下方两个动作。 */
    private fun toggleDrive() {
        if (released) return
        val snap = driveController.snapshot()
        if (snap.active) {
            driveExitConfirm = true
        } else {
            // 进度快照取 0：本面板不持有播放进度毫秒；内核进入时保存、退出确认后原样回传，不丢进度。
            driveController.enter(0L)
        }
    }

    /** 确认驾驶退出：请求退出后原样恢复进入前进度，解除遮罩。 */
    private fun confirmDriveExit() {
        driveController.exitRequest()
        driveController.exitConfirm()
        driveExitConfirm = false
    }

    /** 取消驾驶退出：留在驾驶态，进度与遮罩不变。 */
    private fun cancelDriveExit() {
        driveController.exitCancel()
        driveExitConfirm = false
    }

    /** 开始专注计时：选场完成后落控制器默认时长；未选场景由内核拒绝，面板不收口。 */
    private fun startFocus() {
        if (released) return
        if (focusController.start(DEFAULT_FOCUS_MINUTES)) {
            focusPickerOpen = false
        }
    }

    /** 专注结束确认：运行中请求结束并结算；未开始 / 取消继续由内核态收口。 */
    private fun endFocus() {
        if (released) return
        if (focusController.focusSession.phase == FocusPhase.RUNNING) {
            focusController.requestEnd()
            focusController.end(confirmed = true)
        }
    }

    // —— 覆盖层视觉（绢帛磨砂 + 暖金描边，与面板同口径，自绘不跨目录取组件）——

    @Composable
    private fun ReaderTtsOverlay() {
        val driveSnap = driveController.snapshot()
        val focusRunning = focusController.snapshot().phase == FocusPhase.RUNNING
        // 专注节拍：运行中每秒推一拍给内核；内核不读系统钟，节拍由壳层驱动。
        LaunchedEffect(focusRunning) {
            if (focusRunning) {
                while (true) {
                    delay(1_000)
                    focusController.tick(1)
                }
            }
        }
        BackHandler(enabled = panelOpen && !driveSnap.active) { closePanel() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            if (driveSnap.active) {
                TtsDriveOverlay(
                    snapshot = driveSnap,
                    confirmVisible = driveExitConfirm,
                    onTogglePlay = { driveController.togglePlay() },
                    onSeekBack15 = { driveController.seekBack15() },
                    onSeekForward30 = { driveController.seekForward30() },
                    onCycleSpeed = { driveController.cycleSpeed() },
                    onExitRequest = { driveExitConfirm = true },
                    onExitConfirm = { confirmDriveExit() },
                    onExitCancel = { cancelDriveExit() },
                )
            } else if (panelOpen) {
                // 遮罩只收点关闭，不挡正文手势以外的区域；覆盖层不重排正文。透明遮罩仍取 Color.Transparent 常量。
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Transparent)
                        .clickable { closePanel() },
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        // 横向 16dp / 纵向 12dp 取组件间距档 spaceXl / spaceLg，数值与原直写一致。
                        .padding(horizontal = ComponentTokens.spaceXl, vertical = ComponentTokens.spaceLg),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    // 动作回调集只随控制器实例稳定，remember 后不在每次重组新建 lambda。
                    val actions = remember(controller) { panelActions() }
                    // 面板快照按入参字段变化 remember 派生：任一字段不变则复用上次对象，
                    // 避免每次重组都新建一份数据类；键覆盖快照全部来源字段（含句段文本与动作总闸）。
                    val state = remember(
                        playing, currentIndex, segmentCount, speed, remainingMs, issue,
                        currentSegment?.text, engineReady, engineDead,
                        focusPickerOpen, driveExitConfirm,
                    ) { panelState() }
                    TtsControlPanel(state = state, actions = actions)
                }
            } else {
                ChromeTogglePill(Modifier.align(Alignment.BottomEnd))
            }
        }
    }

    /** 折叠态 chrome 入口：磨砂描边小丸，点按开合面板；不挤占正文排版。 */
    @Composable
    private fun ChromeTogglePill(modifier: Modifier = Modifier) {
        // 当前皮肤色板：发丝描边从皮肤 strokeHairline 槽取，不在屏内另配金色透明度；与朗读面板同口径。
        val palette = LocalSkin.current.palette
        Box(
            modifier
                .padding(ComponentTokens.spaceXl)
                .clip(RoundedCornerShape(ComponentTokens.toastRadius))
                // 磨砂毛玻璃：frostGlass 统一模糊档 + 表面色 0.72 保底 tint，与面板背板同口径。
                .frostGlass(shape = RoundedCornerShape(ComponentTokens.toastRadius))
                .background(ComponentTokens.bgSurface.copy(alpha = 0.72f))
                .border(
                    // 描边宽走组件库 borderWidth（1dp）；暖金细线取皮肤 strokeHairline 槽，不另立描边值。
                    ComponentTokens.borderWidth,
                    Color(palette.strokeHairline),
                    RoundedCornerShape(ComponentTokens.toastRadius),
                )
                .clickable { openPanel() }
                // 横向 16dp 取 spaceXl；纵向 10dp 取 space10（朗读折叠入口专用增补档）。
                .padding(horizontal = ComponentTokens.spaceXl, vertical = ComponentTokens.space10),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "朗读",
                style = TextStyle(
                    // 入口文案取主字档 textPrimary；适用条件：折叠态唯一主入口标签。
                    color = ComponentTokens.textPrimary,
                    fontSize = ComponentTokens.fontSize14,
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }

    private companion object {
        /** 专注默认时长（分钟）；后续槽位接可选时长档位。 */
        const val DEFAULT_FOCUS_MINUTES: Int = 25
    }
}
