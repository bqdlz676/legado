package io.legado.app.ui.map.crossing.shell

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.audio.SfxMode
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.audio.sfx.SfxRingerMode
import io.legado.app.help.audio.bgm.BgmController
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentPalette
import io.legado.app.service.AudioPlayService
import io.legado.app.ui.map.crossing.engine.BgmShellWire
import io.legado.app.ui.map.crossing.engine.CampaignBrief
import io.legado.app.ui.map.crossing.engine.CampaignController
import io.legado.app.ui.map.crossing.engine.DiplomacySystem
import io.legado.app.ui.map.crossing.engine.CrossingBudgetReporter
import io.legado.app.ui.map.crossing.engine.FeedbackCues
import io.legado.app.ui.map.crossing.engine.GuidanceEvent
import io.legado.app.ui.map.crossing.engine.GuidanceMachine
import io.legado.app.ui.map.crossing.engine.GuidanceStep
import io.legado.app.ui.map.crossing.engine.HapticCues
import io.legado.app.ui.map.crossing.engine.HapticDispatcher
import io.legado.app.ui.map.crossing.engine.HapticEvent
import io.legado.app.ui.map.crossing.engine.HapticGate
import io.legado.app.ui.map.crossing.engine.HapticKind
import io.legado.app.ui.map.crossing.engine.RiskPreviewCardView
import io.legado.app.ui.map.crossing.engine.buildRiskPreviewCard
import io.legado.app.ui.map.crossing.model.BranchCompareAssembly
import io.legado.app.ui.map.crossing.model.BranchSnapshot
import io.legado.app.ui.map.crossing.model.CompareEntry
import io.legado.app.ui.map.crossing.model.CompareSession
import io.legado.app.ui.map.crossing.model.CorpsDiff
import io.legado.app.ui.map.crossing.model.CorpsView
import io.legado.app.ui.map.crossing.model.EventEntry
import io.legado.app.ui.map.crossing.model.FactionRole
import io.legado.app.ui.map.crossing.model.Geo
import io.legado.app.ui.map.crossing.model.Intent
import io.legado.app.ui.map.crossing.model.SnapshotDiff
import io.legado.app.ui.map.crossing.model.TerrainKind
import io.legado.app.ui.map.crossing.model.TurnSnapshot
import io.legado.app.ui.map.MapSilkWeave
import io.legado.app.ui.map.crossing.terrain.GeoProjection
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.graphics.Paint
import android.view.HapticFeedbackConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * 四渡赤水推演自绘壳（§1.5 绢帛军图：底图 + 渡口金柱 + 行军线路 + 棋子）。
 *
 * 本层不包裹 MaterialTheme、不取 Material colorScheme；所有颜色走 [CrossingTokens] 的
 * 12 色 token。引擎 [CampaignController] 是纯 JVM 对象，壳层只持有快照与节拍，不在模型里
 * 塞 Compose 类型。降级时显示明示标识与说明文字，不留空白态。
 */
@Composable
fun CrossingCampaignShell(
    controller: CampaignController = remember { CampaignController.demo() },
    modifier: Modifier = Modifier,
) {
    var host by remember { mutableStateOf(controller) }
    var snapshot by remember { mutableStateOf(host.snapshot()) }
    var autoPlay by remember { mutableStateOf(false) }
    var overrides by remember { mutableStateOf<Map<String, Intent>>(emptyMap()) }
    // B10 接线：当前线逐回合不可变快照留档（对比装配只消费这份历史，不回写活控制器）；
    // archived 为手动分支存档；compareSession 非空时双栏对比面板覆盖在军图之上。
    var history by remember { mutableStateOf(listOf(host.snapshot())) }
    // GOTY-33 接线：本回合两帧 diff 产出的反馈提示（只读留档，供下方提示条与下游演出/音效消费）。
    // 仅由两处推进点覆写，不参与结算与播放判定；重置战局时一并清空，避免旧 cue 残留到新局。
    var feedbackCues by remember { mutableStateOf<List<FeedbackCues.FeedbackCue>>(emptyList()) }
    var archived by remember { mutableStateOf<List<BranchSnapshot>>(emptyList()) }
    var compareSession by remember { mutableStateOf<CompareSession?>(null) }
    // P1-6 棋子点选详情卡：独立于名册长按意图面板（paletteFor）的第二套选中态，互不覆盖；
    // 只存部队 id，展示态由纯函数 buildCorpsDetail 按情报掩码分支投影，不回写控制器。
    var detailFor by remember { mutableStateOf<String?>(null) }
    // P3-16 新局引导：状态机会话级持有，不做持久化、不开新存储；事件只在回调 / 推进点挂载，
    // 转移口径全部归 GuidanceMachine，壳层不另判步骤、不伪造观测。换战役 / 重置双路径复位。
    var guidance by remember { mutableStateOf(GuidanceMachine()) }
    // P1-7 战后结算：终局（status != ONGOING）时结算弹层自动升起；关闭只记收回态、本次终局内
    // 不再自动复弹，可由控制栏「战后结算」重开；重置 / 换战役时清回初态。只读状态，不回写控制器。
    var settlementDismissed by remember { mutableStateOf(false) }
    // GOTY-26 开场简报：首帧（首次 host.step 之前）对静态定义取只读投影；弹层存续期间门控
    // 自动推演（手动下一步不受门控），关闭弹层后门控解除。重置战局时重新取简报并再开弹层。
    var brief by remember { mutableStateOf(CampaignBrief.brief(host.definition)) }
    var briefOpen by remember { mutableStateOf(true) }
    // P2-10 选仗目录：壳层枚举战役资产清单；点选经 Repository 装配独立控制器替换宿主。
    // 目录不缓存控制器，每次 load 重新装配；枚举与读取走注入的资产口（生产 DataAssets）。
    var campaignEntries by remember { mutableStateOf(emptyList<CampaignEntryView>()) }
    var pickerOpen by remember { mutableStateOf(false) }
    // GOTY-46 军令面板：火攻 / 外交 / 侦察命令入口覆盖层；显隐态只留壳层，回执文案在面板内 remember。
    var commandOpen by remember { mutableStateOf(false) }
    val context = LocalContext.current
    // 卡13 壳层触感挂载：会话级闸门随 host 重建（选仗装配 / 重置换新控制器时终局去重标记随之复位）；
    // 分发走 View 级 performHapticFeedback（免 VIBRATE 权限），档位常数映射见 hapticFeedbackConstant。
    val hapticGate = remember(host) { HapticGate() }
    val hostView = LocalView.current
    val hapticDispatcher = remember(hostView) {
        HapticDispatcher { kind -> hostView.performHapticFeedback(hapticFeedbackConstant(kind)) }
    }
    // P1-5 BGM 接线：交战帧数 / 终局边沿 / 后台停轨标记 / 用户音乐沿 / 恢复令牌。
    // 口径镜像 replay 域既有挂法（ReplayScreen.kt:135-145），壳层不另造播放状态。
    var lastClashCount by remember { mutableStateOf(0) }
    var lastFinished by remember { mutableStateOf(false) }
    var bgStopped by remember { mutableStateOf(false) }
    var wasUserMusic by remember { mutableStateOf(false) }
    var restoreToken by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    // 进入壳层绑定己方阵营；宿主被目录装配 / 重置替换时按新控制器重绑。首帧喂入当前快照，
    // 后续新快照在两处推进点交控制器裁决；阶段分流委托 PaceClassifier 既有口径，壳层不反推。
    LaunchedEffect(host) {
        BgmController.bindPlayerSide(BgmShellWire.sideToBind(host.ownSideId))
        BgmController.checkSnapshotPhase(host.snapshot(), host.ownSideId)
    }

    // 切后台停轨：TRIM_MEMORY_UI_HIDDEN 是官方「UI 已不可见」时机；只停轨不置 OFF，
    // 阶段记忆留给控制器，回前台原位补一次。回前台 / 用户音乐上下沿在下方 SideEffect 收口。
    DisposableEffect(context) {
        val callbacks = object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                    BgmController.pauseForBackground()
                    bgStopped = true
                }
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            override fun onLowMemory() = Unit
        }
        context.applicationContext.registerComponentCallbacks(callbacks)
        onDispose { context.applicationContext.unregisterComponentCallbacks(callbacks) }
    }

    SideEffect {
        // 回前台首帧：后台停过才按阶段记忆补一次原位恢复；用户音乐在播时不叠播。
        if (BgmShellWire.shouldResumeAfterBackground(bgStopped) &&
            BgmShellWire.canPlayBgm(AudioPlayService.isPlaying)
        ) {
            bgStopped = false
            BgmController.resumeFromBackground()
        }
        // 用户音乐上下沿：起播让位、停播接管；只记布尔沿，不另存播放状态。
        val userMusic = AudioPlayService.isPlaying
        when (BgmShellWire.musicEdge(userMusic, wasUserMusic)) {
            BgmShellWire.MusicEdge.YIELD -> BgmController.yieldToUserMusic()
            BgmShellWire.MusicEdge.RESTORE -> BgmController.resumeFromBackground()
            BgmShellWire.MusicEdge.STEADY -> Unit
        }
        wasUserMusic = userMusic

        // 交战帧 duck：新遭遇战条目出现即下压；音效尾后按令牌恢复，避免短间隔交战提前解除 duck。
        val clashes = BgmShellWire.clashCount(snapshot.events)
        if (clashes > lastClashCount) {
            BgmController.duckBgm()
            val token = restoreToken + 1
            restoreToken = token
            scope.launch {
                delay(BgmController.CLASH_SFX_TAIL_MS.toLong())
                if (restoreToken == token) BgmController.restoreBgm()
            }
        }
        lastClashCount = clashes

        // 终局定格：进入终局的单边沿显式通知一次；控制器内幂等，重复调用不重播。
        val finished = BgmShellWire.isFinished(snapshot)
        if (BgmShellWire.shouldFinishNow(lastFinished, finished)) {
            BgmController.finale()
            // 卡13 终局触感：与 BGM finale 同一边沿；闸门 finaleAlreadyEmitted 二次兜底去重。
            hapticGate.evaluate(
                HapticEvent.FINALE,
                SfxPlaybackEntry.currentMode(),
                SfxPlaybackEntry.ringerMode(),
            )?.let(hapticDispatcher::dispatch)
        }
        lastFinished = finished
    }

    // 自动推演：单一协程逐回合驱动（不为每步另起 sleep，避免长局 N 个协程堆积）。
    // 节拍由纯函数 [beatDelayMs] 按事件档位 + 回合进度计算；状态先推进，弹簧动画跟随新状态，
    // 不挂「动画播完再下一步」的栅栏——快速连点/快进时弹簧直接改追新目标，不会错位。
    LaunchedEffect(autoPlay, host, briefOpen) {
        while (autoAdvanceAllowed(briefOpen, autoPlay)) {
            val prev = history.lastOrNull()
            val next = host.step(overrides)
            val advanceObservation = GuidanceWire.observation(next, overrides.isNotEmpty())
            // 推进前 history 末份即 prev；cue 只做两帧只读 diff，不改快照与结算口径。
            feedbackCues = feedbackCuesForAdvance(history, next)
            snapshot = next
            overrides = emptyMap()
            history = history + next
            // P3-16 推进事件：观测取新快照与本回合下令口径；既有 cue 覆写 / BGM 喂入 / 触感链不互删。
            guidance = guidance.advance(GuidanceEvent.ROUND_ADVANCED, advanceObservation)
            // P1-5 阶段喂入：新快照交控制器裁决（分流委托分类器既有口径，壳层不反推胜败）。
            BgmController.checkSnapshotPhase(next, host.ownSideId)
            // P2-12 推演反馈音：cue 逐条映射既有键，null 静音；闸门 / 去抖沿用既有播放链。
            playAdvanceCues(prev, feedbackCues, next)
            // 卡13 触感挂载：与音效同源 cue 链（交战重触 / 溃散轻触），闸门读三态与铃态后经 View 级分发。
            emitCueHaptics(
                cues = feedbackCues,
                gate = hapticGate,
                mode = SfxPlaybackEntry.currentMode(),
                ringer = SfxPlaybackEntry.ringerMode(),
                dispatch = hapticDispatcher::dispatch,
            )
            if (snapshot.status != io.legado.app.ui.map.crossing.model.BattleStatus.ONGOING) {
                autoPlay = false
                break
            }
            delay(beatDelayMs(snapshot.events, snapshot.turn))
        }
    }

    // P2-10 选仗目录：首次打开面板时枚举清单；目录不缓存控制器，点选另行装配。
    // 枚举 / 读 JSON 切到 IO 线程，避免主线程同步扫资产阻塞首帧；装配完回主线程落状态。
    LaunchedEffect(pickerOpen) {
        if (pickerOpen && campaignEntries.isEmpty()) {
            campaignEntries = withContext(Dispatchers.IO) {
                mapCampaignEntries(CampaignShellAssets.catalog().entries())
            }
        }
    }

    // 入口可用性纯判定：存档 / 对比按钮的启用口径只读本结构，壳层不另写一套。
    val entry = CompareEntry.decide(
        archivedCount = archived.size,
        currentAlive = snapshot.corps.isNotEmpty(),
    )
    // GOTY-26 简报视图：标题 / 年代等缺项经投影置 null，顶栏与弹层共用这份展示态。
    // 映射是纯函数，按 brief 缓存，避免每次重组重算一遍侧别表。
    val briefView = remember(brief) { mapBriefToView(brief) }
    // P3-19 预算标记位：随 snapshot 刷新派生；未超限（含空 / 退化快照）为 null，HUD 静默不出行。
    // 派生结果按快照缓存：上报投影与 marker 装配不依赖手势 / 配色，避免每次重组重算一遍。
    val budgetMarker = remember(snapshot) {
        BudgetMarkerWire.marker(CrossingBudgetReporter.report(snapshot))
    }

    // P2-10 点选装配：每次 load 重新装配独立实例，不缓存控制器；坏件 / 空 armies 由
    // 装配兜底链回落降级战场，异常不抛到 UI。
    val onPickCampaign: (String) -> Unit = { key ->
        val next = CampaignShellAssets.repository().load(key, ownSideId = null)
        host = next
        snapshot = next.snapshot()
        overrides = emptyMap()
        autoPlay = false
        history = listOf(next.snapshot())
        feedbackCues = emptyList()
        lastClashCount = 0
        lastFinished = false
        compareSession = null
        detailFor = null
        settlementDismissed = false
        brief = CampaignBrief.brief(next.definition)
        briefOpen = true
        pickerOpen = false
        commandOpen = false
        // P3-16 换战役复位：旧引导步不残留到新局。
        guidance = guidance.reset()
    }

    // GOTY-46 军令面板回调：命令裁决交控制器只读入口，回执文案由 CommandPanelWire 投影；
    // 每次命令后只刷新快照，不推进回合、不写 history / overrides / feedbackCues / 结算态。
    val onFireCommand: (String) -> String = { targetId ->
        val outcome = host.issueFireAttack(targetId)
        snapshot = host.snapshot()
        CommandPanelWire.fireOutcomeText(outcome)
    }
    val onDiplomacyCommand: (String, Boolean) -> String = { sideId, allied ->
        val command = if (allied) {
            DiplomacySystem.DiplomacyCommand.BreakAlliance(host.ownSideId, sideId)
        } else {
            DiplomacySystem.DiplomacyCommand.FormAlliance(host.ownSideId, sideId)
        }
        val outcome = host.issueDiplomacyCommand(command)
        snapshot = host.snapshot()
        CommandPanelWire.diplomacyOutcomeText(outcome)
    }
    val scoutCostPreview: (String, Int) -> String = { scoutId, intensity ->
        CommandPanelWire.costText(host.scoutCostFor(scoutId, intensity), intensity)
    }
    val probePreview: (String, String) -> String = { scoutId, enemyId ->
        CommandPanelWire.contactText(
            contact = host.probeEnemy(scoutId, enemyId),
            radiusCells = host.scoutVisionRadiusCellsFor(scoutId),
        )
    }
    val visionPreview: (String) -> String = { scoutId ->
        val cells = host.scoutVisionRadiusCellsFor(scoutId)
        if (cells == null) "视野信息缺失" else "侦察视野 $cells 格"
    }

    // P3-16 选子 / 详情卡打开回调：先写 detailFor 选中态；id 非空才发引导事件，
    // 观测取当前快照与本军意图是否已定；事件口径归状态机，乱序 / 重复由机器幂等收口。
    val onCorpsPicked: (String?) -> Unit = { id ->
        detailFor = id
        if (id != null) {
            val intentSet = overrides[id] != null ||
                snapshot.corps.firstOrNull { it.id == id }?.intent != null
            val observation = GuidanceWire.observation(snapshot, intentSet)
            guidance = guidance.advance(GuidanceEvent.PIECE_SELECTED, observation)
            guidance = guidance.advance(GuidanceEvent.DETAIL_CARD_OPENED, observation)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        // 回合切换过渡：Crossfade 以透明度跟随回合状态做淡入淡出（动画跟随状态，幂等）。
        // 旧快照在弹簧期间短暂保留，新快照落位后即替换；不等待动画结束再推进，故不会出现
        // 「动画未结束就进入下一回合」的错位。弹簧角色见 [SpringRole.TURN_CROSSFADE]。
        Crossfade(
            targetState = snapshot.turn,
            animationSpec = springFor(SpringRole.TURN_CROSSFADE),
            label = "turn-crossfade",
        ) { _ ->
            MapCanvas(
                host = host,
                snapshot = snapshot,
                onPickCorps = onCorpsPicked,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // 空数据兜底：军队为空时居中写明提示，画布不留白。
        if (snapshot.corps.isEmpty()) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    text = "暂无可用推演军队",
                    style = TextStyle(
                        color = Color(CrossingTokens.textPrimary),
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                Spacer(Modifier.height(6.dp))
                BasicText(
                    text = host.warnings.firstOrNull() ?: "战役数据缺失，已按兜底战场渲染",
                    style = TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 11.sp,
                    ),
                )
            }
        }

        // 全域盲区兜底：军队在册但全部未观测 → 画布不留白，给一条可读提示条。
        if (snapshot.corps.isNotEmpty() && snapshot.corps.all { !it.observed }) {
            BasicText(
                text = "全域盲区：当面之敌均未侦察到，方位不明",
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp),
            )
        }

        // 顶栏：标题 / 年代 / 回合 / 降级标识。
        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = briefView.title ?: "推演战场",
                    style = TextStyle(
                        color = Color(CrossingTokens.textPrimary),
                        fontSize = 20.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                Spacer(Modifier.width(10.dp))
                BasicText(
                    text = briefBlank(briefView.era),
                    style = TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                if (host.degraded) {
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        text = "演示降级",
                        style = TextStyle(
                            color = Color(CrossingTokens.textAccent),
                            fontSize = 11.sp,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = "回合 ${snapshot.turn} / ${host.definition.duration}",
                style = TextStyle(
                    color = Color(CrossingTokens.brandGold),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            // P3-19 预算超限只读标记：独立成行的极小号文本，不挂毛玻璃条、不加动画循环；
            // 标记为 null（未超限）时整行不出现，不占位、不显示安抚句。
            if (budgetMarker != null) {
                Spacer(Modifier.height(2.dp))
                BasicText(
                    text = budgetMarker.line,
                    style = TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 10.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }

        // P3-16 引导浮层：HUD 只读层，仅在状态机 showPrompt 时挂；不阻塞主操作，与 FeedbackCueStrip
        // 并列不互遮。简报 / 选仗目录 / 详情卡 / 结算弹层在本层之后声明，自动盖在浮层之上。
        if (guidance.showPrompt) {
            GuidanceHud(
                step = guidance.step,
                onConfirm = {
                    guidance = guidance.advance(
                        GuidanceEvent.CONTACT_OBSERVED,
                        GuidanceWire.observation(snapshot, overrides.isNotEmpty()),
                    )
                },
                onDismiss = { guidance = guidance.advance(GuidanceEvent.DISMISS) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 92.dp),
            )
        }

        // 底部毛玻璃面板：事件条 + 军队意图 + 操作按钮。
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            EventLog(snapshot.events)
            FeedbackCueStrip(feedbackCues)
            Spacer(Modifier.height(8.dp))
            CorpsRoster(
                host = host,
                snapshot = snapshot,
                overrides = overrides,
                weatherCondition = host.definition.weather?.condition,
                projection = host.projection,
                onPickIntent = { id, intent ->
                    overrides = overrides + (id to intent)
                    // P3-16 下令事件：意图已定，观测透传当前快照。
                    guidance = guidance.advance(
                        GuidanceEvent.ORDER_ISSUED,
                        GuidanceWire.observation(snapshot, intentSet = true),
                    )
                },
            )
            Spacer(Modifier.height(8.dp))
            ControlRow(
                autoPlay = autoPlay,
                finished = snapshot.status != io.legado.app.ui.map.crossing.model.BattleStatus.ONGOING,
                canSave = entry.canSave,
                canCompare = entry.canCompare,
                archivedCount = archived.size,
                onOpenSettlement = { settlementDismissed = false },
                onOpenPicker = { pickerOpen = true },
                onOpenCommands = { autoPlay = false; commandOpen = true },
                onPickCampaign = onPickCampaign,
                onNext = {
                    val prev = history.lastOrNull()
                    val next = host.step(overrides)
                    val advanceObservation = GuidanceWire.observation(next, overrides.isNotEmpty())
                    feedbackCues = feedbackCuesForAdvance(history, next)
                    snapshot = next
                    overrides = emptyMap()
                    history = history + next
                    // P3-16 推进事件：观测取新快照与本回合下令口径；既有 cue 覆写 / BGM 喂入 / 触感链不互删。
                    guidance = guidance.advance(GuidanceEvent.ROUND_ADVANCED, advanceObservation)
                    // P1-5 阶段喂入：新快照交控制器裁决（分流委托分类器既有口径，壳层不反推胜败）。
                    BgmController.checkSnapshotPhase(next, host.ownSideId)
                    // P2-12 推演反馈音：cue 逐条映射既有键，null 静音；闸门 / 去抖沿用既有播放链。
                    playAdvanceCues(prev, feedbackCues, next)
                    // 卡13 触感挂载：同源 cue 链，与自动推进点同口径。
                    emitCueHaptics(
                        cues = feedbackCues,
                        gate = hapticGate,
                        mode = SfxPlaybackEntry.currentMode(),
                        ringer = SfxPlaybackEntry.ringerMode(),
                        dispatch = hapticDispatcher::dispatch,
                    )
                },
                onToggleAuto = { autoPlay = !autoPlay },
                onReset = {
                    // 重置按当前战役定义重新装配：沿用选仗目录同一仓库通路（CampaignShellAssets.repository），
                    // 不再写死内置演示，避免选仗后重置退回演示战役；资产缺失 / 解析失败由仓库兜底链回落降级战场。
                    val campaignKey = host.definition.id
                    val next = CampaignShellAssets.repository().load(campaignKey, ownSideId = null)
                    host = next
                    snapshot = next.snapshot()
                    overrides = emptyMap()
                    autoPlay = false
                    history = listOf(next.snapshot())
                    feedbackCues = emptyList()
                    lastClashCount = 0
                    lastFinished = false
                    compareSession = null
                    detailFor = null
                    settlementDismissed = false
                    brief = CampaignBrief.brief(next.definition)
                    briefOpen = true
                    commandOpen = false
                    // P3-16 重置复位：引导从头再来，跳过标记一并清回。
                    guidance = guidance.reset()
                },
                onSaveBranch = {
                    archived = archived + host.saveBranch()
                    // 卡13 存档成功触感：saveBranch 为内存深拷贝无失败分支，按成功回执口径评估。
                    hapticGate.evaluate(
                        HapticEvent.SAVE_OK,
                        SfxPlaybackEntry.currentMode(),
                        SfxPlaybackEntry.ringerMode(),
                        saveSucceeded = true,
                    )?.let(hapticDispatcher::dispatch)
                },
                onCompare = {
                    // 打开对比即暂停自动推演：对照线是装配时刻的冻结快照，后台继续推进会让
                    // 活控制器与对照线漂移；关闭面板后用户可再手动续推。
                    autoPlay = false
                    val replay = archived.lastOrNull()?.let { replayBranchLine(it) }
                    compareSession = BranchCompareAssembly.prepare(
                        current = history,
                        archived = replay?.first,
                        warningsLeft = host.warnings,
                        warningsRight = replay?.second,
                    )
                },
            )
        }

        // B10 对比面板覆盖层：会话非空时双栏并看；关闭只清会话态，不回写活控制器与存档列表。
        compareSession?.let { session ->
            BranchCompareShell(
                session = session,
                onClose = { compareSession = null },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // GOTY-26 开场简报弹层：首帧入场展示双方兵力 / 胜利条件 / 地形天候；关闭前不进入自动推演。
        if (briefOpen) {
            BriefOverlay(
                brief = brief,
                onClose = { briefOpen = false },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // P2-10 选仗目录覆盖层：清单条目点选后装配新战役替换宿主；关闭只清面板态。
        if (pickerOpen) {
            CampaignPickerOverlay(
                entries = campaignEntries,
                onPick = onPickCampaign,
                onClose = { pickerOpen = false },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // GOTY-46 军令面板覆盖层：火攻 / 缔盟背盟 / 侦察探测；候选集只读投影自当前快照与静态定义。
        if (commandOpen) {
            CommandPanelOverlay(
                fireTargets = CommandPanelWire.fireTargets(
                    snapshot = snapshot,
                    ownSideId = host.ownSideId,
                    sides = host.definition.sides,
                ),
                diplomacyOptions = CommandPanelWire.diplomacyOptions(
                    sides = host.definition.sides,
                    ownSideId = host.ownSideId,
                    alliedSideIds = host.diplomacyAlliesView,
                ),
                scoutCorps = CommandPanelWire.scoutCorps(
                    snapshot = snapshot,
                    ownSideId = host.ownSideId,
                ),
                probeTargets = CommandPanelWire.probeTargets(
                    snapshot = snapshot,
                    ownSideId = host.ownSideId,
                    sides = host.definition.sides,
                ),
                onFire = onFireCommand,
                onDiplomacy = onDiplomacyCommand,
                scoutCostFor = scoutCostPreview,
                probeFor = probePreview,
                visionFor = visionPreview,
                onClose = { commandOpen = false },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // P1-6 棋子详情卡：点选棋子弹出；选中态独立于名册长按意图面板（paletteFor），两套互不覆盖。
        detailFor?.let { id ->
            snapshot.corps.firstOrNull { it.id == id }?.let { selected ->
                CorpsDetailCard(
                    corps = selected,
                    onDismiss = { detailFor = null },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp),
                )
            }
        }

        // P1-7 战后结算弹层：终局态升起，读 history 快照链 + 控制器只读进度投影；关闭只收回本层。
        if (snapshot.status != io.legado.app.ui.map.crossing.model.BattleStatus.ONGOING && !settlementDismissed) {
            SettlementOverlay(
                snapshots = history,
                ownSideId = host.ownSideId,
                projection = host.victoryProgressNow(),
                onClose = { settlementDismissed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

// ── B10 分支并列对比：双快照并排回放 + 逐回合差异标注 ──────────

/** 对比栏渲染态（纯 JVM 判定，供单测锁定；Composable 只按此态分支渲染）。 */
internal enum class CompareRender { PLACEHOLDER, EMPTY_NOTE, ROWS }

/** 快照 → 栏内渲染态：null 占位卡 / 空军队空注 / 否则逐军行。纯函数，不读 Compose 状态。 */
internal fun compareRenderMode(snapshot: TurnSnapshot?): CompareRender = when {
    snapshot == null -> CompareRender.PLACEHOLDER
    snapshot.corps.isEmpty() -> CompareRender.EMPTY_NOTE
    else -> CompareRender.ROWS
}

/**
 * GOTY-33 推进点接线：以历史线末份快照为 prev、新快照为 current，算本回合反馈提示。
 * 纯函数，不读 Compose 状态、不改入参；历史为空（首帧 / 重置后首步）时 prev 为 null，
 * [FeedbackCues.cues] 回落空列表不抛。两处推进点（自动 / 手动下一步）共用本口径。
 */
internal fun feedbackCuesForAdvance(
    history: List<TurnSnapshot>,
    current: TurnSnapshot?,
): List<FeedbackCues.FeedbackCue> = FeedbackCues.cues(history.lastOrNull(), current)

/**
 * P2-12 推进点播放：cue 列表 + 终局边沿逐条映射可播键；null 键不触发。
 * 三态 / 铃声态 / 音量 / 连点去抖全部在既有 SfxPlaybackEntry → InkSoundPool 链内裁决，
 * 本函数不另写闸门、不手写时间窗；缺资产由播放层静默 no-op。
 *
 * 终局音只在「进行中 → 终局」那一边沿触发一次：终局后再点下一步控制器回吐同一快照，
 * 由 prev 已终局的状态挡住重复重播，与 BGM finale 边沿口径对齐。
 *
 * @param prev 上一回合快照（history 末份）；首帧 / 重置后首步为 null。
 * @param cues 本回合反馈提示（[feedbackCuesForAdvance] 产出）。
 * @param next 新快照。
 */
internal fun playAdvanceCues(
    prev: TurnSnapshot?,
    cues: List<FeedbackCues.FeedbackCue>,
    next: TurnSnapshot?,
) {
    CuePlaybackPlan.keys(cues).forEach { SfxPlaybackEntry.trigger(it) }
    val prevTerminal = prev != null && prev.status != io.legado.app.ui.map.crossing.model.BattleStatus.ONGOING
    val nextTerminal = next != null && next.status != io.legado.app.ui.map.crossing.model.BattleStatus.ONGOING
    if (!prevTerminal && nextTerminal) {
        CuePlaybackPlan.terminalKey(next)?.let { SfxPlaybackEntry.trigger(it) }
    }
}

/**
 * 卡13 触感分发桥（纯 JVM）：cue 逐条经 [HapticCues.eventForCue] 适配事件，命中则交 [HapticGate]
 * 按当前三态 / 铃态裁决，非 null 档位经 [dispatch] 回调落 View 级触感；贴不上的 cue 静默跳过。
 * 闸门拦截 / 终局单次全部在 [HapticGate]，本函数不另写闸门、不触 Android API。
 *
 * @param cues 本回合反馈提示（[feedbackCuesForAdvance] 产出）。
 * @param gate 会话级触感闸门（壳层 remember(host) 持有，换局即重建）。
 * @param mode 当前三态（[SfxPlaybackEntry.currentMode]）。
 * @param ringer 当前系统铃声态（[SfxPlaybackEntry.ringerMode]）。
 * @param dispatch 档位分发回调（壳层接 View.performHapticFeedback）。
 */
internal fun emitCueHaptics(
    cues: List<FeedbackCues.FeedbackCue>,
    gate: HapticGate,
    mode: SfxMode,
    ringer: SfxRingerMode,
    dispatch: (HapticKind) -> Unit,
) {
    cues.forEach { cue ->
        val event = HapticCues.eventForCue(cue) ?: return@forEach
        gate.evaluate(event, mode, ringer)?.let(dispatch)
    }
}

/**
 * 触感档位 → 系统触感常数：四档互斥，重触走长按、轻触走滴答、存档走虚拟键确认、终局走上下文收束。
 * 常数选择属真机复测项（规格未定）；全为 API 23 及以下既有常数，minSdk 26 无版本门槛、免 VIBRATE 权限。
 */
private fun hapticFeedbackConstant(kind: HapticKind): Int = when (kind) {
    HapticKind.COMBAT_HEAVY -> HapticFeedbackConstants.LONG_PRESS
    HapticKind.LOSS_ROUT -> HapticFeedbackConstants.CLOCK_TICK
    HapticKind.SAVE_OK -> HapticFeedbackConstants.VIRTUAL_KEY
    HapticKind.FINALE -> HapticFeedbackConstants.CONTEXT_CLICK
}

// ── GOTY-26 开场简报：投影展示态映射 + 自动推演门控（纯 JVM，表驱动单测覆盖） ──

/** 简报侧别展示态：兵力 / 军数取自 [CampaignBrief.SideBrief]；name 为 null 表示阵营名缺失。 */
internal data class BriefSideView(
    val sideId: String,
    val name: String?,
    val strength: Double,
    val armyCount: Int,
)

/** 简报弹层展示态：缺项一律置 null，弹层按 [BRIEF_PLACEHOLDER] 留白，不编假文案。 */
internal data class BriefView(
    val title: String?,
    val era: String?,
    val context: String?,
    val sides: List<BriefSideView>,
    val victoryText: String?,
    val maxTurns: Int?,
    val focusLabel: String?,
    val weatherLabel: String?,
    val ridgeCount: Int,
    val riverCount: Int,
    val missing: List<String>,
)

/** 缺项统一占位灰字：标题 / 年代 / 天候等空白槽位只出「—」，不补默认数字或文案。 */
internal const val BRIEF_PLACEHOLDER = "—"

/** 投影结果 → 弹层展示态纯映射：只读入参、不回写；同一份结果两次映射逐字相等。 */
internal fun mapBriefToView(brief: CampaignBrief.CampaignBriefResult): BriefView = BriefView(
    title = brief.title,
    era = brief.era,
    context = brief.context,
    sides = brief.sides.map { side ->
        BriefSideView(
            sideId = side.sideId,
            name = side.name,
            strength = side.initialStrength,
            armyCount = side.armyCount,
        )
    },
    victoryText = brief.victory?.text,
    maxTurns = brief.maxTurns,
    focusLabel = brief.terrain.focusLabel,
    weatherLabel = brief.terrain.weatherLabel,
    ridgeCount = brief.terrain.ridgeCount,
    riverCount = brief.terrain.riverCount,
    missing = brief.missing,
)

/** 空标量 → 占位灰字：null / 空白串统一回落 [BRIEF_PLACEHOLDER]，不留空白槽。 */
internal fun briefBlank(value: String?): String =
    value?.takeIf { it.isNotBlank() } ?: BRIEF_PLACEHOLDER

/**
 * 自动推演门控：弹层存续期间不进入自动推演；关闭后门控解除，按 [autoPlay] 原口径。
 * 手动下一步不受本门控约束（规格仅约束自动推进）。
 */
internal fun autoAdvanceAllowed(briefOpen: Boolean, autoPlay: Boolean): Boolean =
    !briefOpen && autoPlay

/**
 * 回合下标钳制纯函数：线长异步由 0 变非 0 时下标不得越界；maxTurns=0 时回落到 0，
 * 区间不反转（下限 [coerceAtLeast] 0）。壳层步进与读取共用本函数，口径只此一处。
 */
internal fun compareClampedIndex(raw: Int, maxTurns: Int): Int =
    raw.coerceIn(0, (maxTurns - 1).coerceAtLeast(0))

/**
 * 把存档分支重放成快照线：在一次性新建的控制器上恢复存档再跑到底，
 * 不触碰活控制器（对比会话与主屏状态隔离的关键）。返回快照线 + 该线载入告警台账。
 */
private fun replayBranchLine(branch: BranchSnapshot): Pair<List<TurnSnapshot>, List<String>> {
    val ctl = CampaignController.demo()
    ctl.restoreBranch(branch)
    val line = mutableListOf(ctl.snapshot())
    line += ctl.runToEnd()
    return line to ctl.warnings
}

/**
 * 分支并列对比壳：按装配态 [CompareSession] 穷举渲染（§五「开一个分支跑到底，跟原历史线对比」）。
 *
 * 纯展示子组件：不持有引擎状态、不回写控制器；双栏共用同一回合下标，任一栏步进两栏同步。
 * 三态空态（无存档 / 存档失效 / 两线一致）各自出可读卡片，不留白屏、不崩。
 */
@Composable
fun BranchCompareShell(
    session: CompareSession,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(Color(CrossingTokens.bgPage).copy(alpha = 0.96f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "分支并列对比",
                style = TextStyle(
                    color = Color(CrossingTokens.textPrimary),
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            ShellButton("退出对比", enabled = true, onClick = onClose)
        }

        when (session) {
            is CompareSession.NeedArchive -> CompareSessionCard(
                title = "仅存当前一线，尚无分支存档可对照",
                body = "推演途中先「存档分支」，再与历史线并看；已存 ${session.archivedCount} 条，本线 ${session.currentTurns} 回合",
            )
            is CompareSession.Invalidated -> CompareSessionCard(
                title = session.reason,
                body = "该分支已不可用，可重置战局后另存新档",
            )
            is CompareSession.Ready -> ReadyCompareBody(session)
        }
    }
}

@Composable
private fun ReadyCompareBody(session: CompareSession.Ready) {
    val safeLeft = session.left
    val safeRight = session.right
    val maxTurns = maxOf(safeLeft.size, safeRight.size)
    var rawIndex by remember { mutableStateOf(0) }
    val turnIndex = compareClampedIndex(rawIndex, maxTurns)

    val leftSnap = safeLeft.getOrNull(turnIndex)
    val rightSnap = safeRight.getOrNull(turnIndex)
    val diff = remember(turnIndex, safeLeft, safeRight) {
        SnapshotDiff.diff(leftSnap, rightSnap, session.warningsLeft, session.warningsRight)
    }

    if (session.identical) {
        BasicText(
            text = "两线推演一致，未见分歧",
            style = TextStyle(
                color = Color(CrossingTokens.brandGold),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CompareColumn(
            title = "本线",
            snapshot = leftSnap,
            warnings = session.warningsLeft,
            status = diff.statusLeft,
            winner = diff.winnerLeft,
            diffMap = diff.corps.associateBy { it.corpsId },
            turnIndex = turnIndex,
            maxTurns = maxTurns,
            onStep = { delta -> rawIndex = compareClampedIndex(rawIndex + delta, maxTurns) },
            modifier = Modifier.weight(1f),
        )
        CompareColumn(
            title = "分支线",
            snapshot = rightSnap,
            warnings = session.warningsRight,
            status = diff.statusRight,
            winner = diff.winnerRight,
            diffMap = diff.corps.associateBy { it.corpsId },
            turnIndex = turnIndex,
            maxTurns = maxTurns,
            onStep = { delta -> rawIndex = compareClampedIndex(rawIndex + delta, maxTurns) },
            modifier = Modifier.weight(1f),
        )
    }

    // P3-15 史实对照注记：史载基线线仓内暂无数据源，调用处传 null；基线缺失时只显示克制提示，
    // 不把「无史载」写成「史载一致」。既有「本线 × 分支线」双栏对比口径不动，注记只挂在其旁。
    val contrastNotes = remember(session.left) {
        ContrastNotesWire.assemble(player = session.left, baseline = null)
    }
    if (contrastNotes.notes.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.6f))
                .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = "史实对照注记",
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            contrastNotes.notes.forEach { line ->
                BasicText(
                    text = "· $line",
                    style = TextStyle(
                        color = Color(CrossingTokens.textTertiary),
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
    }
}

@Composable
private fun CompareSessionCard(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.6f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(CrossingTokens.textSecondary),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = body,
            style = TextStyle(color = Color(CrossingTokens.textTertiary), fontSize = 11.sp),
        )
    }
}

@Composable
private fun CompareColumn(
    title: String,
    snapshot: TurnSnapshot?,
    warnings: List<String>?,
    status: io.legado.app.ui.map.crossing.model.BattleStatus?,
    winner: String?,
    diffMap: Map<String, CorpsDiff>,
    turnIndex: Int,
    maxTurns: Int,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = title,
                style = TextStyle(
                    color = Color(CrossingTokens.textPrimary),
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.width(8.dp))
            BasicText(
                text = if (snapshot != null) "回合 ${snapshot.turn}" else "— / ${maxTurns.coerceAtLeast(1)}",
                style = TextStyle(color = Color(CrossingTokens.brandGold), fontSize = 12.sp),
            )
            Spacer(Modifier.weight(1f))
            ShellButton("上一回合", enabled = turnIndex > 0, onClick = { onStep(-1) })
            Spacer(Modifier.width(6.dp))
            ShellButton("下一回合", enabled = maxTurns > 0 && turnIndex < maxTurns - 1, onClick = { onStep(1) })
        }

        // 告警行：台账为 null（旧档 / 降级装配未收集）显式写「未知」，不留空、不臆造空告警。
        BasicText(
            text = warnings?.let { "告警：" + (if (it.isEmpty()) "无" else it.take(2).joinToString("、")) } ?: "告警：未知",
            style = TextStyle(color = Color(CrossingTokens.textTertiary), fontSize = 11.sp),
        )
        // 战况行：档位 / 胜负归属随快照下发；缺侧占位时不臆造胜负。
        BasicText(
            text = "战况 ${status?.label() ?: "未知"}｜胜负 ${winner ?: "未定"}",
            style = TextStyle(color = Color(CrossingTokens.textTertiary), fontSize = 11.sp),
        )

        when (compareRenderMode(snapshot)) {
            CompareRender.PLACEHOLDER -> ComparePlaceholderCard()
            CompareRender.EMPTY_NOTE -> CompareEmptyNote()
            CompareRender.ROWS -> snapshot?.let { snap ->
                snap.corps.take(6).forEach { view ->
                    CompareCorpsRow(view, diffMap[view.id])
                }
            }
        }

        // 事件行：本侧最近两条；空事件明示「事件：无」，不留白。
        val sideEvents = snapshot?.events.orEmpty().takeLast(2)
        if (sideEvents.isEmpty()) {
            BasicText(
                text = "事件：无",
                style = TextStyle(color = Color(CrossingTokens.textTertiary), fontSize = 11.sp),
            )
        } else {
            sideEvents.forEach { entry ->
                BasicText(
                    text = "· ${entry.text}",
                    style = TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
    }
}

/** 空侧占位卡：绢帛茶玻面 + 细分隔线圆角，文案明示「该分支未推进」，不崩不白屏。 */
@Composable
private fun ComparePlaceholderCard(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.6f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = "该分支未推进",
            style = TextStyle(
                color = Color(CrossingTokens.textSecondary),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = "本回合无快照，等待该线推演后再对照",
            style = TextStyle(color = Color(CrossingTokens.textTertiary), fontSize = 11.sp),
        )
    }
}

@Composable
private fun CompareEmptyNote() {
    BasicText(
        text = "本回合无可视军队",
        style = TextStyle(
            color = Color(CrossingTokens.textTertiary),
            fontSize = 12.sp,
            fontFamily = InkFonts.composeFamily,
        ),
    )
}

@Composable
private fun CompareCorpsRow(view: CorpsView, diff: CorpsDiff?) {
    val highlighted = diff?.different == true
    // 差异高亮走 spring 淡入（禁固定 delay 硬切）：alpha 随弹簧逼近目标值，快速连点不跳帧。
    val highlightAlpha by animateFloatAsState(
        targetValue = if (highlighted) 1f else 0f,
        animationSpec = springFor(SpringRole.REVEAL_HIGHLIGHT),
        label = "compare-row-highlight",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = Color(CrossingTokens.brandGold).copy(alpha = 0.35f + 0.65f * highlightAlpha),
                shape = RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = view.name,
            style = TextStyle(
                color = pieceColor(view.role),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.width(64.dp),
        )
        BasicText(
            text = "兵力 ${view.strength.round1()}｜${view.morale.label()}",
            style = TextStyle(color = Color(CrossingTokens.textSecondary), fontSize = 11.sp),
            modifier = Modifier.weight(1f),
        )
        if (highlighted) {
            diff?.let { d ->
                BasicText(
                    text = d.fields.joinToString("·") { it.label },
                    style = TextStyle(color = Color(CrossingTokens.brandGold), fontSize = 11.sp),
                    modifier = Modifier.alpha(highlightAlpha),
                )
            }
        }
    }
}

// ── 军图绘制 ─────────────────────────────────────────────────

@Composable
private fun MapCanvas(
    host: CampaignController,
    snapshot: TurnSnapshot,
    onPickCorps: (String?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val projection = host.projection
    val map = host.map
    val raster = host.raster

    // 地形类别在战役期内静态：按宿主缓存每格 kind，帧内只查表，不再逐格 kindAt 重复纯算。
    val terrainKinds = remember(host) {
        Array(raster.height) { row ->
            Array(raster.width) { col ->
                map.kindAt(io.legado.app.ui.map.crossing.model.Cell(col, row))
            }
        }
    }
    // 盲区文案 Paint 复用：字族 / 对齐固定复用；字号 / 颜色每帧按当前密度与透明度刷新。
    val blindPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = InkFonts.viewTypeface
            textAlign = Paint.Align.CENTER
        }
    }

    // 盲区显隐弹簧：任一部队进入 / 离开盲区状态时，透明度随 REVEAL_HIGHLIGHT 弹簧逼近目标值；
    // 禁固定 delay 硬切（与对比行高亮同一口径，弹簧角色取自既有 SpringRole 表，不另设数值）。
    val blindPresent = snapshot.corps.any { isBlindCorps(it) }
    val blindAlpha by animateFloatAsState(
        targetValue = if (blindPresent) 1f else 0f,
        animationSpec = springFor(SpringRole.REVEAL_HIGHLIGHT),
        label = "blind-zone-reveal",
    )

    Canvas(
        modifier = modifier.pointerInput(projection, snapshot) {
            detectTapGestures { pos ->
                // 像素 → 格 → geo 反投影；命中判定在纯函数层走米制距离，不做像素比较。
                val geo = offsetToGeo(pos.x, pos.y, minOf(size.width, size.height).toFloat(), projection)
                val pick = geo?.let {
                    pickCorps(it, snapshot.corps, projection, PICK_RADIUS_CELLS * projection.cellSizeMeters)
                }
                onPickCorps(pick?.corps?.id)
            }
        },
    ) {
        val n = projection.gridN
        val step = size.minDimension / n

        // 绢帛底：程序化经纬 + 定点噪点 + 轻微色差（MapSilkWeave，不叠大图）。
        // MapSilkWeave 内函数是 DrawScope 成员扩展：分发接收者 MapSilkWeave 须为隐式接收者，
        // 用 with 提供；扩展接收者即外层 Canvas 的 DrawScope（this@DrawScope）。
        with(MapSilkWeave) {
            drawLightSilkBase()
        }

        // 地形高程栅格：按地形类别落 token 浅色层，不引入地貌数据色。
        for (row in 0 until raster.height) {
            for (col in 0 until raster.width) {
                val kind = terrainKinds[row][col]
                val shade = terrainShade(kind)
                drawRect(
                    color = shade,
                    topLeft = Offset(col * step, row * step),
                    size = androidx.compose.ui.geometry.Size(step, step),
                )
                // 墨线山脊：山地 / 丘陵格叠 V 形墨笔描边，与纯色块铺底区分开。
                if (kind == TerrainKind.MOUNTAIN || kind == TerrainKind.HILL) {
                    with(MapSilkWeave) {
                        drawInkRidge(
                            topLeft = Offset(col * step, row * step),
                            step = step,
                            heavy = kind == TerrainKind.MOUNTAIN,
                        )
                    }
                }
            }
        }

        // 河道：石青细带。
        val riverColor = Color(CrossingTokens.stoneBlue).copy(alpha = 0.32f)
        map.riverCells().forEach { cell ->
            drawRect(
                color = riverColor,
                topLeft = Offset(cell.col * step, cell.row * step),
                size = androidx.compose.ui.geometry.Size(step, step),
            )
        }

        // 渡口金柱：暖金竖柱 + 外圈辉光。
        map.fordCells.forEach { cell ->
            val cx = (cell.col + 0.5f) * step
            val cy = (cell.row + 0.5f) * step
            drawCircle(Color(CrossingTokens.colorGlow), radius = step * 0.9f, center = Offset(cx, cy))
            drawLine(
                color = Color(CrossingTokens.brandGold),
                start = Offset(cx, cy - step * 0.5f),
                end = Offset(cx, cy + step * 0.5f),
                strokeWidth = step * 0.16f,
            )
        }

        // 行军线路：己方暖金、盟友古铜、敌方灰青。未观测敌军路线引擎已清空；这里再拦一道，
        // 防御性跳过 NaN 路点，避免盲区路线被投影到左上角格。
        snapshot.corps.filter { it.alive && it.observed }.forEach { corps ->
            if (corps.route.size >= 2) {
                val color = routeColor(corps.role)
                val pts = corps.route.mapNotNull { routeGeo ->
                    if (routeGeo.lat.isNaN() || routeGeo.lng.isNaN()) null
                    else geoToOffset(routeGeo, projection, size)
                }
                for (i in 1 until pts.size) {
                    drawLine(
                        color = color.copy(alpha = 0.7f),
                        start = pts[i - 1],
                        end = pts[i],
                        strokeWidth = 1.6f,
                    )
                }
            }
        }

        // 棋子：势力底色块 + 角色色圆子；溃散 / 投降压暗。盲区单位不绘子，改绘盲区圈 + 文案。
        snapshot.corps.forEach { corps ->
            if (isBlindCorps(corps)) {
                drawBlindZone(
                    corps = corps,
                    host = host,
                    projection = projection,
                    step = step,
                    alpha = blindAlpha,
                    paint = blindPaint,
                )
                return@forEach
            }
            val pos = geoToOffset(Geo(corps.lat, corps.lng), projection, size)
            val fillAlpha = when (corps.role) {
                FactionRole.OWN -> CrossingTokens.OWN_FILL_ALPHA
                FactionRole.ENEMY -> CrossingTokens.ENEMY_FILL_ALPHA
                FactionRole.ALLY -> CrossingTokens.ALLY_FILL_ALPHA
                FactionRole.NEUTRAL -> CrossingTokens.NEUTRAL_FILL_ALPHA
            }
            val pieceColor = pieceColor(corps.role)
            drawCircle(pieceColor.copy(alpha = fillAlpha), radius = step * 0.72f, center = pos)
            val dim = !corps.alive || corps.surrendered
            drawCircle(
                color = pieceColor.copy(alpha = if (dim) 0.35f else 1.0f),
                radius = step * 0.30f,
                center = pos,
            )
            drawCircle(
                color = Color(CrossingTokens.colorGlow),
                radius = step * 0.30f + 2f,
                center = pos,
                style = Stroke(width = 1f),
            )
        }

    }
}

// ── B9 情报盲区：门控判定 / 盲区圈 / 文案 ──────────────────────

/** 盲区判定：未观测，或主坐标为 NaN 占位（从未侦察）。NaN 进投影会被 toInt 钳到左上角格，必须先拦。 */
private fun isBlindCorps(corps: CorpsView): Boolean =
    !corps.observed || corps.lat.isNaN() || corps.lng.isNaN()

/** 盲区圆心：优先取上次已知上报坐标；无旧报告（从未侦察）返回 null，只出文案不画圈。 */
private fun blindCenter(corps: CorpsView, projection: GeoProjection, size: Size): Offset? {
    val lat = corps.reportLat
    val lng = corps.reportLng
    if (lat == null || lng == null || lat.isNaN() || lng.isNaN()) return null
    return geoToOffset(Geo(lat, lng), projection, size)
}

/** 盲区文案缺省占位：引擎未下发 blindZoneLabel 时的中文兜底，不留空白。 */
private const val DEFAULT_BLIND_ZONE_LABEL = "情报空白区：方位不明"

/** 画布盲区文案最大字数：原生 Canvas 不换行，超长截断避免压出圈外。 */
private const val BLIND_LABEL_MAX_CHARS = 12

/**
 * 盲区绘制：暖金虚线圈（半径 = 记录级模糊半径）+ 毛玻璃弱化填充 + 盲区文案。
 * 半径 null / ≤0 时只出文案；负数夹紧为 0（见 [drawBlindZone] 内注释）。
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBlindZone(
    corps: CorpsView,
    host: CampaignController,
    projection: GeoProjection,
    step: Float,
    alpha: Float,
    paint: Paint,
) {
    val center = blindCenter(corps, projection, size)
    // 半径：模型字段优先，缺省回读引擎内部出口；都拿不到按 0 处理（只文案）。
    val rawRadius = corps.reportRadiusCells ?: host.reportRadiusCells(corps.id) ?: 0
    // 负数夹紧为 0：半径语义是非负格数；负值多为旧档 / 异常下发，画负半径会反向缩到圆心，
    // 不如退化为纯文案提示，避免在画布上画出无意义的反向圈。
    val radiusCells = rawRadius.coerceAtLeast(0)
    val label = corps.blindZoneLabel
        ?: host.blindZoneLabel(corps.id)
        ?: DEFAULT_BLIND_ZONE_LABEL

    if (center != null && radiusCells > 0) {
        val radius = radiusCells * step
        // 毛玻璃弱化填充：绢帛面低透明度压一层，不遮挡底图地形与河线。
        drawCircle(
            color = Color(CrossingTokens.bgSurface).copy(alpha = 0.25f * alpha),
            radius = radius,
            center = center,
        )
        // 暖金虚线环：周长均分 16 段，奇偶留缺口；显隐统一由 blindAlpha 弹簧驱动。
        val dashCount = 16
        val gold = Color(CrossingTokens.brandGold).copy(alpha = 0.55f * alpha)
        for (i in 0 until dashCount) {
            if (i % 2 != 0) continue
            drawArc(
                color = gold,
                startAngle = i * 360f / dashCount,
                sweepAngle = 360f / dashCount * 0.8f,
                useCenter = false,
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
                style = Stroke(width = 1.4f),
            )
        }
    }

    if (center != null) {
        // 复用壳层 Paint：字族 / 对齐已装配；字号随当前密度、颜色透明度随帧刷新。
        paint.textSize = 11.sp.toPx()
        paint.color = Color(CrossingTokens.textSecondary).copy(alpha = 0.85f * alpha).toArgb()
        val text = label.take(BLIND_LABEL_MAX_CHARS)
        val labelY = center.y + (if (radiusCells > 0) radiusCells * step else 0f) + 14.sp.toPx()
        drawContext.canvas.nativeCanvas.drawText(text, center.x, labelY, paint)
    }
}

// ── 底部面板 ────────────────────────────────────────────────

/**
 * P1-6 棋子详情卡：observed 全字段 / 未观测仅盲区占位两套分支；无障碍描述与可见文案同口径。
 * 纯展示子组件：不持有引擎状态、不回写控制器；关闭只清 detailFor 选中态，不动长按意图面板。
 */
@Composable
private fun CorpsDetailCard(
    corps: CorpsView,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val detail = buildCorpsDetail(corps)
    Column(
        modifier = modifier
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.94f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(12.dp)
            .semantics { contentDescription = detail.semantics },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = detail.name,
                style = TextStyle(
                    color = pieceColor(corps.role),
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                text = "关闭",
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.pointerInput(corps.id) {
                    detectTapGestures { onDismiss() }
                },
            )
        }
        detail.lines.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = line.label,
                    style = TextStyle(
                        color = Color(CrossingTokens.brandGold),
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    modifier = Modifier.width(56.dp),
                )
                BasicText(
                    text = line.value,
                    style = TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
    }
}

/**
 * P2-9 风险预演只读卡：只读展示预演结论（档位 / 接触预判 / 疲劳走向 / 士气风险 / 日行预算 /
 * 敌我观测计数 / 旗标）；不持有引擎状态、不回写控制器。关闭只清 paletteFor 长按选中态，
 * 不动 detailFor 点选详情态。无障碍描述与可见文案同口径（[RiskPreviewCardView.semantics]）。
 */
@Composable
private fun RiskPreviewCard(
    card: RiskPreviewCardView,
    corpsId: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.94f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(12.dp)
            .semantics { contentDescription = card.semantics },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = card.tierLabel,
                style = TextStyle(
                    color = Color(CrossingTokens.brandGold),
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                text = "关闭",
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier.pointerInput(corpsId) {
                    detectTapGestures { onDismiss() }
                },
            )
        }
        card.lines.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = line.label,
                    style = TextStyle(
                        color = Color(CrossingTokens.brandGold),
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    modifier = Modifier.width(72.dp),
                )
                BasicText(
                    text = line.value,
                    style = TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
        if (card.flagLabels.isNotEmpty()) {
            BasicText(
                text = "旗标：${card.flagLabels.joinToString("、")}",
                style = TextStyle(
                    color = Color(CrossingTokens.textAccent),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

@Composable
private fun EventLog(events: List<EventEntry>) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        events.takeLast(3).forEach { entry ->
            BasicText(
                text = "· ${entry.text}",
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/**
 * 反馈提示只读条（GOTY-33）：只复述两帧快照间可核对的事实（兵力 / 士气 / 存亡 / 暴露转折），
 * 不拼说教句、不反推未观测事实；空列表不占位，取末三条与事件条同档视觉层级。
 */
@Composable
private fun FeedbackCueStrip(cues: List<FeedbackCues.FeedbackCue>) {
    if (cues.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        cues.takeLast(3).forEach { cue ->
            BasicText(
                text = "· ${cue.corpsName}｜${cue.kind.cueLabel()}",
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/**
 * 引导提示浮层（P3-16）：短句只读 + 观察步确认 / 跳过入口；样式复用既有 token 与字族，
 * 不新增颜色 token、不进主画布帧预算。按钮显隐口径归 [GuidanceWire]，壳层不另造步骤枚举。
 */
@Composable
private fun GuidanceHud(
    step: GuidanceStep,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .background(Color(CrossingTokens.bgOverlay).copy(alpha = 0.92f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(
            text = GuidanceWire.promptFor(step),
            style = TextStyle(
                color = Color(CrossingTokens.textPrimary),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        if (GuidanceWire.showConfirm(step)) {
            ShellButton("已观察", enabled = true, onClick = onConfirm)
        }
        if (GuidanceWire.showDismiss(step)) {
            ShellButton("跳过引导", enabled = true, onClick = onDismiss)
        }
    }
}

@Composable
private fun CorpsRoster(
    host: CampaignController,
    snapshot: TurnSnapshot,
    overrides: Map<String, Intent>,
    weatherCondition: String?,
    projection: GeoProjection,
    onPickIntent: (String, Intent) -> Unit,
) {
    // 空/缺失兜底：军队列表为空或全部溃散 → 明示「该回合无可选意图」，不崩不空白。
    val aliveCorps = snapshot.corps.filter { it.alive }
    if (aliveCorps.isEmpty()) {
        BasicText(
            text = "该回合无可选意图",
            style = TextStyle(
                color = Color(CrossingTokens.textTertiary),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.semantics {
                contentDescription = "该回合无可选意图：军队列表为空或均已溃散"
            },
        )
        return
    }

    // 长按选中态随战役宿主键复位：换仗 / 重置换新控制器后旧 corpsId 不残留到新册。
    var paletteFor by remember(host) { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        aliveCorps.take(6).forEach { corps ->
            CorpsRow(
                corps = corps,
                override = overrides[corps.id],
                onPickIntent = onPickIntent,
                onLongPress = { paletteFor = corps.id },
            )
        }

        // P2-9 风险预演只读卡：挂长按面板通道（与 paletteFor 同一选中军），只读投影——
        // 不写快照、不触 host.step、不改意图；与点选详情卡（detailFor）是第三套独立选中态，
        // 互不覆盖。预演卡在面板层级之上并列陈列，意图面板紧随其后。
        paletteFor?.let { corpsId ->
            val selectedCorps = aliveCorps.firstOrNull { it.id == corpsId }
                ?: snapshot.corps.firstOrNull { it.id == corpsId }
            // 风险预演只算一次：选中军 + 其余在册军交同一纯函数，卡片与摘要共用这份结论；
            // 快照 / 天候 / 投影任一变化才重算，面板内不再双重预估。
            val riskPreview = remember(selectedCorps, snapshot, weatherCondition, projection) {
                RiskPreviewWire.assessSelection(
                    selected = selectedCorps,
                    all = snapshot.corps,
                    weatherCondition = weatherCondition,
                    projection = projection,
                )
            }
            val riskCard = selectedCorps?.let { buildRiskPreviewCard(riskPreview) }
            riskCard?.let { card ->
                RiskPreviewCard(card = card, corpsId = corpsId, onDismiss = { paletteFor = null })
            }

            // 长按展开的意图面板：12 意图命中区全列，点选直改，不再走点按循环。
            val selected = overrides[corpsId]
                ?: aliveCorps.firstOrNull { it.id == corpsId }?.intent
            BasicText(
                text = RiskPreviewWire.summarize(riskPreview),
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 10.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .semantics {
                        contentDescription = "风险预演：${RiskPreviewWire.summarize(riskPreview)}"
                    },
            )
            IntentPalette(
                selected = selected,
                onPick = { intent ->
                    onPickIntent(corpsId, intent)
                    paletteFor = null
                },
                onDismiss = { paletteFor = null },
            )
        }
    }
}

/**
 * 单支军队名册行：拖拽预览向量为行内局部状态，手指拖动只触发本行重组；
 * 抬手 / 取消时把最终意图交回调上浮，不在名册壳层状态挂每帧写入。
 */
@Composable
private fun CorpsRow(
    corps: CorpsView,
    override: Intent?,
    onPickIntent: (String, Intent) -> Unit,
    onLongPress: () -> Unit,
) {
    // 行内拖拽预览向量：仅本行读取，避免拖动帧上抬整支名册壳层重组；按部队 id 键复位，
    // 换仗 / 册内换军后旧向量不残留到新条目。
    var dragVector by remember(corps.id) { mutableStateOf<Offset?>(null) }
    // 数据层口径：未观测敌军 intent 已掩码为 null（见 CampaignController.toView）；
    // 壳层不另建一套视野 / 情报判断，只按 `observed` 单一分支渲染未探明态或真实意图。
    val current = override ?: corps.intent
    val spec = IntentGestureMap.entries[current]
    val dialPreview = dragVector?.let { dialIntent(it.x, it.y) }
    // 意图改写高亮走 spring（复用对比行 reveal 口径）；禁固定 delay 硬切，连拖不跳帧。
    val intentAlpha by animateFloatAsState(
        targetValue = if (override != null) 1f else 0f,
        animationSpec = springFor(SpringRole.INTENT_OVERRIDE),
        label = "intent-override-alpha",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = buildString {
                    append("${corps.name}，")
                    if (!corps.observed) {
                        // 未探明态：数据层已不下发意图，无障碍描述同样只读盲区占位文案。
                        append(corps.blindZoneLabel ?: DEFAULT_BLIND_ZONE_LABEL)
                    } else {
                        append("当前意图${current?.label() ?: "未知"}。")
                        if (corps.routeDegraded) append("本回合侧翼路线被迫降级绕行。")
                        if (spec != null) append("上下左右拖拽调整方向，长按展开意图面板。")
                    }
                }
            }
            // 长按通道：静止按住展开意图面板（不改写意图）。
            .pointerInput(corps.id) {
                detectTapGestures(
                    onLongPress = { onLongPress() },
                )
            }
            // 拖拽通道：累积向量，抬手时交纯函数按八向罗盘归位。
            .pointerInput(corps.id) {
                detectDragGestures(
                    onDragStart = { dragVector = Offset.Zero },
                    onDragEnd = {
                        dragVector?.let { v ->
                            when (val r = resolveGesture(GestureInput(v.x, v.y, 0L, 1))) {
                                is GestureResult.Pick -> onPickIntent(corps.id, r.intent)
                                else -> Unit
                            }
                        }
                        dragVector = null
                    },
                    onDragCancel = { dragVector = null },
                    onDrag = { change, amount ->
                        change.consume()
                        // 预览向量钳到 maxDragPx：超长拖不放大预览，判定仍只看角度。
                        val next = (dragVector ?: Offset.Zero) + amount
                        val cap = DefaultGestureThresholds.maxDragPx
                        dragVector = Offset(
                            next.x.coerceIn(-cap, cap),
                            next.y.coerceIn(-cap, cap),
                        )
                    },
                )
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = corps.name,
            style = TextStyle(
                color = pieceColor(corps.role),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.width(72.dp),
        )
        BasicText(
            text = "兵力 ${corps.strength.round1()}｜${corps.morale.label()}",
            style = TextStyle(
                color = Color(CrossingTokens.textSecondary),
                fontSize = 11.sp,
            ),
            modifier = Modifier.weight(1f),
        )
        if (!corps.observed) {
            // 单一展示分支：数据层已把未观测敌军的 intent / 目标点掩码为 null，此处只渲染
            // 未探明占位文案；不再在壳层二次推断敌方意图，避免两层遮罩互相打架。
            BasicText(
                text = corps.blindZoneLabel ?: DEFAULT_BLIND_ZONE_LABEL,
                style = TextStyle(
                    color = Color(CrossingTokens.textTertiary),
                    fontSize = 10.sp,
                ),
            )
        } else {
            BasicText(
                text = (dialPreview ?: current)?.label() ?: "未知",
                style = TextStyle(
                    color = Color(CrossingTokens.brandGold),
                    fontSize = 11.sp,
                ),
                modifier = Modifier.alpha(0.55f + 0.45f * intentAlpha),
            )
            // B8R4：侧翼路线被迫降级（加价绕行 / 折线兜底）时挂朱砂小标识，与战役级
            // 「演示降级」（host.degraded，载入兜底）作用域不同：本条只标单支军队本回合路线。
            if (corps.routeDegraded) {
                BasicText(
                    text = "降级·绕行",
                    style = TextStyle(
                        color = Color(CrossingTokens.textAccent),
                        fontSize = 10.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
    }
}

/**
 * 意图面板：12 枚命中区两排陈列；每枚带一句话无障碍语义，点选经纯函数校验区码后落定。
 */
@Composable
private fun IntentPalette(
    selected: Intent?,
    onPick: (Intent) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.6f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IntentGestureMap.entries.keys.chunked(6).forEach { rowIntents ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowIntents.forEach { intent ->
                    val spec = IntentGestureMap.entries.getValue(intent)
                    val active = intent == selected
                    val chipAlpha by animateFloatAsState(
                        targetValue = if (active) 1f else 0f,
                        animationSpec = springFor(SpringRole.PALETTE_CHIP),
                        label = "intent-chip-alpha",
                    )
                    BasicText(
                        text = intent.label(),
                        style = TextStyle(
                            color = if (active) {
                                Color(CrossingTokens.brandGold)
                            } else {
                                Color(CrossingTokens.textSecondary)
                            },
                            fontSize = 11.sp,
                        ),
                        modifier = Modifier
                            .semantics { contentDescription = spec.semantics }
                            .background(
                                Color(CrossingTokens.brandGold).copy(alpha = 0.10f + 0.25f * chipAlpha),
                                RoundedCornerShape(6.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .pointerInput(intent) {
                                detectTapGestures {
                                    val zone = IntentGestureMap.zoneLabel(intent)
                                    when (val r = resolveGesture(GestureInput(0f, 0f, 0L, 1, zone))) {
                                        is GestureResult.Pick -> onPick(r.intent)
                                        GestureResult.Ignored -> onDismiss()
                                        GestureResult.OpenPalette -> Unit
                                    }
                                }
                            },
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlRow(
    autoPlay: Boolean,
    finished: Boolean,
    canSave: Boolean,
    canCompare: Boolean,
    archivedCount: Int,
    onOpenSettlement: () -> Unit,
    onOpenPicker: () -> Unit,
    onOpenCommands: () -> Unit,
    onPickCampaign: (String) -> Unit,
    onNext: () -> Unit,
    onToggleAuto: () -> Unit,
    onReset: () -> Unit,
    onSaveBranch: () -> Unit,
    onCompare: () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // 终局后「下一步」位改挂「战后结算」重开入口：复用同一槽位，不增按钮不挤窄屏。
        if (finished) {
            ShellButton("战后结算", enabled = true, onClick = onOpenSettlement)
        } else {
            ShellButton("下一步", enabled = true, onClick = onNext)
        }
        ShellButton(if (autoPlay) "暂停推演" else "自动推演", enabled = !finished, onClick = onToggleAuto)
        ShellButton("选仗", enabled = true, onClick = onOpenPicker)
        ShellButton("军令", enabled = !finished, onClick = onOpenCommands)
        ShellButton("重置", enabled = true, onClick = onReset)
        ShellButton(
            text = if (archivedCount > 0) "存档分支（$archivedCount）" else "存档分支",
            enabled = canSave,
            onClick = onSaveBranch,
        )
        ShellButton("分支对比", enabled = canCompare, onClick = onCompare)
    }
}

@Composable
internal fun ShellButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    val color = when {
        !enabled -> Color(CrossingTokens.textTertiary)
        else -> Color(CrossingTokens.brandGold)
    }
    BasicText(
        text = text,
        style = TextStyle(color = color, fontSize = 13.sp, fontFamily = InkFonts.composeFamily),
        modifier = Modifier
            .pointerInput(text) { detectTapGestures(if (enabled) ({ onClick() }) else ({})) }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/**
 * P2-10 选仗目录覆盖层：清单条目点选后交装配口重建控制器。纯展示子组件：
 * 不持有引擎状态、不回写控制器；空目录给可读兜底提示，不留白屏。
 */
@Composable
private fun CampaignPickerOverlay(
    entries: List<CampaignEntryView>,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(CrossingTokens.bgPage).copy(alpha = 0.96f))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "选择战役",
                style = TextStyle(
                    color = Color(CrossingTokens.textPrimary),
                    fontSize = 16.sp,
                    fontFamily = InkFonts.composeTitleFamily,
                ),
            )
            Spacer(Modifier.weight(1f))
            ShellButton("返回", enabled = true, onClick = onClose)
        }
        if (entries.isEmpty()) {
            BasicText(
                text = "暂无可用战役，已按兜底战场渲染",
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            return
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            entries.forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .pointerInput(entry.key) { detectTapGestures { onPick(entry.key) } },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = entry.title,
                        style = TextStyle(
                            color = Color(CrossingTokens.textPrimary),
                            fontSize = 15.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                    Spacer(Modifier.width(10.dp))
                    BasicText(
                        text = entry.era,
                        style = TextStyle(
                            color = Color(CrossingTokens.textSecondary),
                            fontSize = 11.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                    Spacer(Modifier.weight(1f))
                    BasicText(
                        text = entry.opponents,
                        style = TextStyle(
                            color = Color(CrossingTokens.textSecondary),
                            fontSize = 11.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * GOTY-26 开场简报弹层：首帧入场展示双方兵力 / 胜利条件 / 地形天候。
 * 缺项经投影置 null，按 [BRIEF_PLACEHOLDER] 留白；不编兵力、胜利条件或天候文案。
 * 纯展示子组件：不持有引擎状态、不回写控制器；关闭只回写弹层显隐。
 */
@Composable
private fun BriefOverlay(
    brief: CampaignBrief.CampaignBriefResult,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = mapBriefToView(brief)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(CrossingTokens.bgPage).copy(alpha = 0.86f))
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.92f))
                .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = briefBlank(view.title),
                    style = TextStyle(
                        color = Color(CrossingTokens.textPrimary),
                        fontSize = 18.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                Spacer(Modifier.weight(1f))
                BasicText(
                    text = briefBlank(view.era),
                    style = TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
            BasicText(
                text = briefBlank(view.context),
                style = TextStyle(
                    color = Color(CrossingTokens.textSecondary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )

            // 双方兵力：名称缺失按 sideId 兜底（引擎口径）；兵力 / 军数不编默认值。
            view.sides.forEach { side ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(
                        text = side.name ?: side.sideId,
                        style = TextStyle(
                            color = Color(CrossingTokens.textPrimary),
                            fontSize = 13.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                        modifier = Modifier.width(96.dp),
                    )
                    BasicText(
                        text = "兵力 ${side.strength.round1()}｜${side.armyCount} 支",
                        style = TextStyle(
                            color = Color(CrossingTokens.textSecondary),
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            BriefRow(label = "胜利条件", value = view.victoryText)
            BriefRow(
                label = "地形天候",
                value = listOfNotNull(view.focusLabel, view.weatherLabel)
                    .ifEmpty { listOf("山脊 ${view.ridgeCount}｜河流 ${view.riverCount}") }
                    .joinToString("；"),
            )

            Spacer(Modifier.height(2.dp))
            ShellButton("开始推演", enabled = true, onClick = onClose)
        }
    }
}

/** 简报弹层一行：左标签暖金，右文案缺项回落占位灰字。 */
@Composable
private fun BriefRow(label: String, value: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(CrossingTokens.brandGold),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.width(72.dp),
        )
        BasicText(
            text = briefBlank(value),
            style = TextStyle(
                color = Color(CrossingTokens.textSecondary),
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

// ── 取色与小工具 ────────────────────────────────────────────

private fun terrainShade(kind: TerrainKind): Color = when (kind) {
    TerrainKind.WATER -> Color(CrossingTokens.stoneBlue).copy(alpha = 0.18f)
    TerrainKind.PLAIN -> Color(CrossingTokens.bgSurface).copy(alpha = 0.55f)
    TerrainKind.HILL -> Color(CrossingTokens.brandCopper).copy(alpha = 0.10f)
    TerrainKind.MOUNTAIN -> Color(CrossingTokens.brandCopper).copy(alpha = 0.22f)
    TerrainKind.SNOW -> Color(CrossingTokens.textTertiary).copy(alpha = 0.18f)
}

private fun pieceColor(role: FactionRole): Color = when (role) {
    FactionRole.OWN -> Color(CrossingTokens.brandGold)
    FactionRole.ENEMY -> Color(CrossingTokens.stoneBlue)
    FactionRole.ALLY -> Color(CrossingTokens.brandCopper)
    FactionRole.NEUTRAL -> Color(CrossingTokens.textTertiary)
}

private fun routeColor(role: FactionRole): Color = when (role) {
    // 己方行军主线走朱砂（军图「朱砂标注路径」口径；绢帛纸白底对比 4.72 达标）；
    // 棋子营寨仍留暖金，路线与营寨靠色相分层，不挤在同一色里。
    FactionRole.OWN -> Color(CrossingTokens.textAccent)
    FactionRole.ENEMY -> Color(CrossingTokens.stoneBlue)
    FactionRole.ALLY -> Color(CrossingTokens.brandCopper)
    FactionRole.NEUTRAL -> Color(CrossingTokens.textTertiary)
}

private fun geoToOffset(geo: Geo, projection: GeoProjection, size: androidx.compose.ui.geometry.Size): Offset {
    // NaN 哨兵：盲区占位坐标禁止进投影——toInt 会把 NaN 钳到 cell(0,0) 左上角。
    // 调用方须先用 isBlindCorps / reportLat 判 NaN；此处再兜一层，返回离屏哨兵，不画到角落。
    if (geo.lat.isNaN() || geo.lng.isNaN()) return Offset(-10_000f, -10_000f)
    val cell = projection.toCell(geo)
    val n = projection.gridN
    val step = size.minDimension / n
    return Offset((cell.col + 0.5f) * step, (cell.row + 0.5f) * step)
}

// ── B11 意图手势映射与识别（纯 JVM 层，表驱动单测覆盖） ──────────

/** 手势通道：方向拖拽罗盘 / 长按静置 / 面板命中区直选。 */
enum class IntentGestureChannel { DRAG_DIAL, LONG_PRESS, TAP_ZONE }

/**
 * 单条意图的手势契约。
 * @property hitZone 主命中区描述（罗盘方位 / 长按行 / 面板条目）
 * @property chipLabel 面板短标签，同时作为命中区码供纯函数校验
 * @property rationale 为什么用这个手势（选型理由，写给接手人看）
 * @property semantics 无障碍一句话语义（动作 + 方向，不是符号缩写）
 */
internal data class IntentGestureSpec(
    val channel: IntentGestureChannel,
    val hitZone: String,
    val chipLabel: String,
    val rationale: String,
    val semantics: String,
)

/**
 * 12 意图 → 手势/命中区 集中映射表。
 * 为什么集中一处：新增意图只改这张表；交互文案、无障碍描述、单测都从这里取，
 * 避免手势口径散落在多个 Composable 里各写一套。
 */
internal object IntentGestureMap {
    val entries: Map<Intent, IntentGestureSpec> = mapOf(
        Intent.ADVANCE to IntentGestureSpec(
            channel = IntentGestureChannel.DRAG_DIAL,
            hitZone = "罗盘·上",
            chipLabel = "进军",
            rationale = "进军是向前压上，方向语义为正北，向上拖拽最符合军事方位直觉。",
            semantics = "令该军向北正面进军",
        ),
        Intent.RAPID to IntentGestureSpec(
            channel = IntentGestureChannel.DRAG_DIAL,
            hitZone = "罗盘·右上",
            chipLabel = "急行军",
            rationale = "急行军强调斜向全速穿插，归入东北象限，与正面进军区分开。",
            semantics = "令该军向东北方向快速急行军",
        ),
        Intent.SUPPORT to IntentGestureSpec(
            channel = IntentGestureChannel.DRAG_DIAL,
            hitZone = "罗盘·右",
            chipLabel = "支援",
            rationale = "支援是横向靠拢友军，纯水平位移，归入正东。",
            semantics = "令该军向东侧友军靠拢支援",
        ),
        Intent.ROUT to IntentGestureSpec(
            channel = IntentGestureChannel.DRAG_DIAL,
            hitZone = "罗盘·右下",
            chipLabel = "溃逃",
            rationale = "溃逃是脱离接触向下脱出，归入东南象限；与正南撤退的区别在于斜向离散。",
            semantics = "令该军向东南方向脱离战场溃逃",
        ),
        Intent.RETREAT to IntentGestureSpec(
            channel = IntentGestureChannel.DRAG_DIAL,
            hitZone = "罗盘·下",
            chipLabel = "撤退",
            rationale = "撤退是向后收兵，方向语义为正南，向下拖拽。",
            semantics = "令该军向南撤回后方",
        ),
        Intent.BREAKOUT to IntentGestureSpec(
            channel = IntentGestureChannel.DRAG_DIAL,
            hitZone = "罗盘·左下",
            chipLabel = "突围",
            rationale = "突围是斜向撕开包围，归入西南象限，朝敌最弱方向脱出。",
            semantics = "令该军向西南方向突围",
        ),
        Intent.FLANK to IntentGestureSpec(
            channel = IntentGestureChannel.DRAG_DIAL,
            hitZone = "罗盘·左",
            chipLabel = "包抄",
            rationale = "包抄是横向迂回至敌侧后，纯水平位移，归入正西。",
            semantics = "令该军向西翼迂回包抄",
        ),
        Intent.SEIZE to IntentGestureSpec(
            channel = IntentGestureChannel.DRAG_DIAL,
            hitZone = "罗盘·左上",
            chipLabel = "夺隘",
            rationale = "夺隘是斜向上抢占制高点关隘，归入西北象限。",
            semantics = "令该军向西北方向抢占关隘",
        ),
        Intent.HOLD to IntentGestureSpec(
            channel = IntentGestureChannel.LONG_PRESS,
            hitZone = "长按棋子行",
            chipLabel = "据守",
            rationale = "据守是原地不动，手指按住静止的动作语义与据守一一对应，无需方向。",
            semantics = "令该军原地据守防御",
        ),
        Intent.AMBUSH to IntentGestureSpec(
            channel = IntentGestureChannel.TAP_ZONE,
            hitZone = "意图面板·设伏",
            chipLabel = "设伏",
            rationale = "设伏依赖关隘等特定地形条件，不是纯方向动作，放面板命中区由用户确认。",
            semantics = "令该军潜伏关隘设伏",
        ),
        Intent.FIGHT to IntentGestureSpec(
            channel = IntentGestureChannel.TAP_ZONE,
            hitZone = "意图面板·应战",
            chipLabel = "应战",
            rationale = "应战是被动接战、无位移方向，罗盘拖拽会误导方位，面板直选最直接。",
            semantics = "令该军就地迎战相邻敌军",
        ),
        Intent.CONTINUE to IntentGestureSpec(
            channel = IntentGestureChannel.TAP_ZONE,
            hitZone = "意图面板·续进",
            chipLabel = "续进",
            rationale = "续进是维持原路线，本身不产生新方向，归入面板命中区。",
            semantics = "令该军沿原路继续推进",
        ),
    )

    /** 面板命中区码 → 意图；未知区码返回 null，由解析器判为忽略。 */
    private val zoneIntents: Map<String, Intent> =
        // associate 是 Iterable 扩展，Map 本身不可迭代；先取 entries 视图（Set<Entry>）再关联，
        // 键为面板短标签 chipLabel，值为对应意图，供命中区码反查。
        entries.entries.associate { (intent, spec) -> spec.chipLabel to intent }

    fun zoneIntent(zone: String): Intent? = zoneIntents[zone]

    fun zoneLabel(intent: Intent): String = entries.getValue(intent).chipLabel
}

/**
 * 手势冲突阈值（集中一处；调手感只改这里，禁止散落在 Composable 里写死）。
 * 优先级：双指忽略 > 面板命中区直选 > 长按静置 > 方向拖拽 > 误触忽略。
 */
internal data class GestureThresholds(
    /** 位移低于此像素视为误触/点按，不产生拖拽意图。 */
    val minDragPx: Float,
    /** 拖拽超过此像素不归零，仍按最近八向归位（超长拖不另设越界意图）。 */
    val maxDragPx: Float,
    /** 静止按住达到此毫秒数 → 长按通道，展开意图面板。 */
    val longPressMs: Long,
    /** 长按判定后位移超过此半径 → 长按作废，转入拖拽通道。 */
    val longPressCancelPx: Float,
)

internal val DefaultGestureThresholds = GestureThresholds(
    minDragPx = 24f,
    maxDragPx = 160f,
    longPressMs = 350L,
    longPressCancelPx = 18f,
)

/** 一次手势的原始采样（屏幕像素；dx 右正、dy 下正；elapsedMs 为按住时长）。 */
internal data class GestureInput(
    val dx: Float,
    val dy: Float,
    val elapsedMs: Long,
    val pointerCount: Int,
    /** 面板命中区码；非空时走 TAP_ZONE 通道，不再解析向量。 */
    val paletteZone: String? = null,
)

internal sealed interface GestureResult {
    /** 选定意图。 */
    data class Pick(val intent: Intent) : GestureResult
    /** 长按静置：展开意图面板，本次不改写意图。 */
    object OpenPalette : GestureResult
    /** 误触 / 越界 / 双指：忽略，意图保持不变。 */
    object Ignored : GestureResult
}

/** 手势向量 → 意图 的纯函数入口；无 Compose 依赖，可直接表驱动单测。 */
internal fun resolveGesture(
    input: GestureInput,
    thresholds: GestureThresholds = DefaultGestureThresholds,
): GestureResult {
    // 双指手势预留给地图缩放/平移：面板单指交互不抢占。
    if (input.pointerCount > 1) return GestureResult.Ignored
    // 面板命中区直选：唯一不经过手势向量的通道；未知区码按忽略处理。
    input.paletteZone?.let { zone ->
        val intent = IntentGestureMap.zoneIntent(zone) ?: return GestureResult.Ignored
        return GestureResult.Pick(intent)
    }
    val distance = hypot(input.dx, input.dy)
    // 先判长按（静止且够久）；位移一旦超出取消半径即作废长按，避免按住后微调被误判成长按。
    if (input.elapsedMs >= thresholds.longPressMs && distance <= thresholds.longPressCancelPx) {
        return GestureResult.OpenPalette
    }
    if (distance < thresholds.minDragPx) return GestureResult.Ignored
    return dialIntent(input.dx, input.dy, thresholds)?.let { GestureResult.Pick(it) }
        ?: GestureResult.Ignored
}

/** 八向罗盘：按角度归最近象限；距离过短返回 null（误触），过长仍归最近象限。 */
internal fun dialIntent(
    dx: Float,
    dy: Float,
    thresholds: GestureThresholds = DefaultGestureThresholds,
): Intent? {
    val distance = hypot(dx, dy)
    if (distance < thresholds.minDragPx) return null
    // 超长拖（distance > maxDragPx）：不归零、不产生越界意图，仍按角度归最近八向。
    val angle = compassAngleDeg(dx, dy)
    return DIAL_OCTANTS.minByOrNull { circularAngleDiff(it.centerDeg, angle) }?.intent
}

/** 屏幕向量 → 罗盘角度：0°=正上，顺时针 90°=正右，180°=正下，270°=正左。 */
internal fun compassAngleDeg(dx: Float, dy: Float): Float {
    val raw = Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat()
    return ((raw % 360f) + 360f) % 360f
}

private fun circularAngleDiff(a: Float, b: Float): Float {
    val d = ((a - b) % 360f + 360f) % 360f
    return if (d > 180f) 360f - d else d
}

private data class DialOctant(val centerDeg: Float, val intent: Intent)

private val DIAL_OCTANTS = listOf(
    DialOctant(0f, Intent.ADVANCE),
    DialOctant(45f, Intent.RAPID),
    DialOctant(90f, Intent.SUPPORT),
    DialOctant(135f, Intent.ROUT),
    DialOctant(180f, Intent.RETREAT),
    DialOctant(225f, Intent.BREAKOUT),
    DialOctant(270f, Intent.FLANK),
    DialOctant(315f, Intent.SEIZE),
)

private fun Intent.label(): String = when (this) {
    Intent.FIGHT -> "应战"
    Intent.ROUT -> "溃逃"
    Intent.BREAKOUT -> "突围"
    Intent.AMBUSH -> "设伏"
    Intent.RETREAT -> "撤退"
    Intent.SUPPORT -> "支援"
    Intent.ADVANCE -> "进军"
    Intent.FLANK -> "包抄"
    Intent.SEIZE -> "夺隘"
    Intent.RAPID -> "急行军"
    Intent.CONTINUE -> "续进"
    Intent.HOLD -> "据守"
}

/** 反馈提示类别中文短标：仅用于只读条复述事实，不映射颜色 / 音色。 */
private fun FeedbackCues.CueKind.cueLabel(): String = when (this) {
    FeedbackCues.CueKind.STRENGTH_LOSS -> "兵力损失"
    FeedbackCues.CueKind.MORALE_DROP -> "士气下降"
    FeedbackCues.CueKind.ROUTED -> "溃散"
    FeedbackCues.CueKind.SURRENDERED -> "投降"
    FeedbackCues.CueKind.CORPS_LOST_IN_ORDER -> "缺编"
    FeedbackCues.CueKind.CORPS_APPEARED -> "归建"
    FeedbackCues.CueKind.CONTACT_EXPOSED -> "暴露接敌"
}

private fun io.legado.app.ui.map.crossing.model.Morale.label(): String = when (this) {
    io.legado.app.ui.map.crossing.model.Morale.HIGH -> "高昂"
    io.legado.app.ui.map.crossing.model.Morale.STEADY -> "平稳"
    io.legado.app.ui.map.crossing.model.Morale.WAVERING -> "动摇"
    io.legado.app.ui.map.crossing.model.Morale.BROKEN -> "溃散"
}

private fun io.legado.app.ui.map.crossing.model.BattleStatus.label(): String = when (this) {
    io.legado.app.ui.map.crossing.model.BattleStatus.ONGOING -> "进行中"
    io.legado.app.ui.map.crossing.model.BattleStatus.VICTORY -> "胜"
    io.legado.app.ui.map.crossing.model.BattleStatus.DEFEAT -> "败"
    io.legado.app.ui.map.crossing.model.BattleStatus.DRAW -> "平"
}

private fun Double.round1(): Double = (this * 10).toInt() / 10.0

// ── B14 推演节拍：纯 JVM 计算，表驱动单测覆盖 ──────────────────

/**
 * 节拍档位。一回合内多类事件并存时按 [BeatKind.COMBAT] > [BeatKind.EVENT] >
 * [BeatKind.MARCH] > [BeatKind.QUIET] 取最高档（战斗信息密度最高，节拍最长）。
 */
internal enum class BeatKind { COMBAT, EVENT, MARCH, QUIET }

/**
 * 各档基础节拍（毫秒）。取值依据与适用条件：
 * - COMBAT 620：遭遇/溃散/投降需要让用户看清伤亡与士气变化，信息密度最高，节拍最长；
 * - EVENT 540：脚本事件（士气/补给/兵力变动）有文案阅读需求，居中一档；
 * - MARCH 460：纯位移/转向回合信息密度低，短一档即可；
 * - QUIET 320：无事件回合快速掠过，不拖节奏。
 * 适用条件：手机竖屏单壳手动/自动推演；快进与暂停由 autoPlay 开关控制，不改本节拍表。
 */
internal val BEAT_BASE_MS: Map<BeatKind, Long> = mapOf(
    BeatKind.COMBAT to 620L,
    BeatKind.EVENT to 540L,
    BeatKind.MARCH to 460L,
    BeatKind.QUIET to 320L,
)

/** 长局压缩起点：回合 ≥ 此值进入压缩档（长平/赤水 60 回合场景），避免长局逐个长 delay 堆积。 */
internal const val LONG_CAMPAIGN_TURN: Int = 50

/** 长局节拍地板（毫秒）：再长也不低于此值，每步仍可辨识，不做瞬切。 */
internal const val BATCH_BEAT_FLOOR_MS: Long = 180L

/** 超过起点后每回合的压缩斜率（0~1）：50 回合后节拍按比例向地板收拢，固定帧率节奏不堆积。 */
internal const val LONG_CAMPAIGN_COMPRESS: Double = 0.012

/** 战斗关键词：命中即按战斗档节拍（遭遇/伤亡/溃散/失守等结算）。 */
private val COMBAT_KEYWORDS = listOf(
    "遭遇", "伏击", "折损", "伤亡", "溃散", "投降", "被俘", "覆没",
    "失守", "殉国", "破城", "崩溃", "火攻", "兵败", "解散", "脱离水阵",
)

/** 脚本事件关键词：事件「」前缀或士气/补给/兵力变动类结算。 */
private val EVENT_KEYWORDS = listOf("事件「", "士气变为", "补给断绝", "兵力变动", "未生效")

/** 行军/转向关键词：位移、改变意图、目标点更新。 */
private val MARCH_KEYWORDS = listOf("转入", "包抄", "追击", "渡河", "目标点更新", "意图调整", "设伏")

/** 事件文案 → 节拍档位纯函数；空事件列表返回 [BeatKind.QUIET]。节拍只读条目文案，归属字段不参与档位。 */
internal fun classifyBeat(events: List<EventEntry>): BeatKind {
    if (events.isEmpty()) return BeatKind.QUIET
    val joined = events.joinToString(" ") { it.text }
    if (COMBAT_KEYWORDS.any { joined.contains(it) }) return BeatKind.COMBAT
    if (EVENT_KEYWORDS.any { joined.contains(it) }) return BeatKind.EVENT
    if (MARCH_KEYWORDS.any { joined.contains(it) }) return BeatKind.MARCH
    return BeatKind.QUIET
}

/**
 * 回合节拍纯函数：先按事件档位取基础节拍；长局（turn ≥ [LONG_CAMPAIGN_TURN]）按斜率向
 * [BATCH_BEAT_FLOOR_MS] 压缩。回合 0（首回合）与短局不压缩；战役总回合上限在引擎层截断，
 * 节拍函数不重复接收 duration。
 */
internal fun beatDelayMs(events: List<EventEntry>, turn: Int): Long {
    val base = BEAT_BASE_MS.getValue(classifyBeat(events))
    if (turn <= 0 || turn < LONG_CAMPAIGN_TURN) return base
    val over = turn - LONG_CAMPAIGN_TURN
    val compressed = base * (1.0 - LONG_CAMPAIGN_COMPRESS * over)
    return compressed.toLong().coerceAtLeast(BATCH_BEAT_FLOOR_MS)
}

// ── B14 过渡弹簧：参数集中一处，角色化选型，禁止散落 magic number ──

/**
 * 过渡弹簧角色。阻尼/刚度全部取自 [ComponentPalette] 既有口径；[rationale] 写明该角色
 * 为什么用这组阻尼/刚度，调手感只改本表，Composable 里不再写死数值。
 */
internal enum class SpringRole(
    val dampingRatio: Float,
    val stiffness: Float,
    val rationale: String,
) {
    /** 对比行差异高亮：高阻尼抑制 overshoot，高刚度快速落位，连点步进不晃。 */
    REVEAL_HIGHLIGHT(
        ComponentPalette.REVEAL_SPRING_DAMPING,
        ComponentPalette.REVEAL_SPRING_STIFFNESS,
        "差异高亮：阻尼 0.80 抑制回弹过冲，刚度 360 落位干脆，连点不晃。",
    ),
    /** 意图改写高亮：同 reveal 口径，状态切换要求稳，拖拽松手后不弹动。 */
    INTENT_OVERRIDE(
        ComponentPalette.REVEAL_SPRING_DAMPING,
        ComponentPalette.REVEAL_SPRING_STIFFNESS,
        "意图改写：同高亮口径，稳落位，避免拖拽松手后弹动。",
    ),
    /** 意图面板选中 chip：同 reveal 口径，高频点选要干脆。 */
    PALETTE_CHIP(
        ComponentPalette.REVEAL_SPRING_DAMPING,
        ComponentPalette.REVEAL_SPRING_STIFFNESS,
        "面板选中态：高频点选，干脆落位。",
    ),
    /** 回合切换淡入：气泡 overshoot 口径，跨内容切换允许轻微回弹，保留呼吸感。 */
    TURN_CROSSFADE(
        ComponentPalette.BUBBLE_SPRING_DAMPING,
        ComponentPalette.BUBBLE_SPRING_STIFFNESS,
        "回合淡入：允许轻微 overshoot，内容切换有呼吸感。",
    ),
}

/** 按角色取弹簧规格纯函数；泛型保留给 Float/Offset 等动画目标类型。 */
internal fun <T> springFor(role: SpringRole): SpringSpec<T> =
    spring(dampingRatio = role.dampingRatio, stiffness = role.stiffness)
