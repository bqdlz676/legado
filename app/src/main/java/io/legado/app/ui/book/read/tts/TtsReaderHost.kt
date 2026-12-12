package io.legado.app.ui.book.read.tts

import android.app.Activity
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.audio.TtsBoundary
import io.legado.app.audio.TtsBoundaryMessage
import io.legado.app.audio.TtsEngineBridge
import io.legado.app.audio.TtsIssue
import io.legado.app.audio.TtsPlaybackController
import io.legado.app.audio.TtsSegment
import io.legado.app.ui.components.EasternTokens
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

    private var engineInitStarted = false
    private var released = false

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
        }
    }

    /** 挂载 Compose 覆盖层到阅读页窗口；重复调用安全（宿主由 Activity 单次持有）。 */
    fun attach() {
        val host = ComposeView(activity).apply {
            setContent { ReaderTtsOverlay() }
        }
        activity.window.addContentView(
            host,
            android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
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
        controller.release()
        bridge.shutdown()
        onSegmentHighlight = null
    }

    // —— 内部动作 ——

    private fun ensureEngine() {
        if (engineInitStarted || released) return
        engineInitStarted = true
        bridge.init(locale = Locale.CHINESE, listener = object : TtsEngineBridge.Listener {
            override fun onReady() {
                engineReady = true
                engineDead = false
            }

            override fun onIssue(issueType: TtsIssue, detail: String) {
                issue = TtsBoundary.describe(issueType, detail)
                // 任一引擎 / 语言边界未解除前动作收口，避免空念；横幅指引用户去系统设置补齐。
                engineDead = true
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

    private fun panelState(): TtsPanelUiState = TtsPanelUiState(
        playing = playing,
        currentIndex = currentIndex,
        segmentCount = segmentCount,
        speed = speed,
        remainingMs = remainingMs,
        issue = issue,
        segmentPreview = currentSegment?.text,
        actionsEnabled = engineReady && !engineDead,
    )

    private fun panelActions() = TtsPanelActions(
        onPlayPause = { playPause() },
        onPrev = { controller.prev() },
        onNext = { controller.next() },
        onSpeedIncrease = { adjustSpeed(0.1f) },
        onSpeedDecrease = { adjustSpeed(-0.1f) },
    )

    // —— 覆盖层视觉（绢帛磨砂 + 暖金描边，与面板同口径，自绘不跨目录取组件）——

    @Composable
    private fun ReaderTtsOverlay() {
        BackHandler(enabled = panelOpen) { closePanel() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            if (panelOpen) {
                // 遮罩只收点关闭，不挡正文手势以外的区域；覆盖层不重排正文。
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Transparent)
                        .clickable { closePanel() },
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    TtsControlPanel(state = panelState(), actions = panelActions())
                }
            } else {
                ChromeTogglePill(Modifier.align(Alignment.BottomEnd))
            }
        }
    }

    /** 折叠态 chrome 入口：暖金描边小丸，点按开合面板；不挤占正文排版。 */
    @Composable
    private fun ChromeTogglePill(modifier: Modifier = Modifier) {
        Box(
            modifier
                .padding(16.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(PaperFrost)
                .border(1.dp, GoldStroke, RoundedCornerShape(14.dp))
                .clickable { openPanel() }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "朗读",
                style = TextStyle(color = Ink, fontSize = 14.sp, fontWeight = FontWeight.Medium),
            )
        }
    }

    private companion object {
        // 契约色转发 EasternTokens，宿主不抄裸色值；透明遮罩仍用 Color.Transparent。
        private val Ink = EasternTokens.ink
        private val GoldStroke = EasternTokens.goldStroke
        private val PaperFrost = EasternTokens.paperFrost
    }
}
