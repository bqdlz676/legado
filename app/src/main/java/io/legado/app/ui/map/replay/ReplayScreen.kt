package io.legado.app.ui.map.replay

// F-73 冻结：本模块无具体规格，暂停扩写与新派单；须先出 ≥2 份候选规格→独立选型→再重做（审计 表四#6，U11 回放，待 D17 壳吸收后定去留）

import android.content.ComponentCallbacks2
import android.content.res.Configuration

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.help.audio.bgm.BgmController
import io.legado.app.help.audio.bgm.BgmSwitch
import io.legado.app.help.sim.CombatResolver
import io.legado.app.help.sim.MoveRecord
import io.legado.app.help.sim.TurnResult
import io.legado.app.help.sim.VictoryResult
import io.legado.app.service.AudioPlayService
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.map.SimControl
import io.legado.app.ui.map.SimControlIcons
import io.legado.app.ui.map.sandbox.DemTerrainCache
import io.legado.app.ui.map.sandbox.DemTerrainLoader
import io.legado.app.ui.map.sandbox.TerrainElevation
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 3D 战役回放自绘壳（ui/map/replay 独占，切片-07）。
 *
 * 不包裹 MaterialTheme：顶栏 / 仪表盘 / 信息卡颜色全部从 [LocalSkin.current] 色板取色，
 * 间距 / 圆角收口到 [ComponentTokens]；推演时钟、出生编排、交战效果都在 [ReplayDirector]
 * 纯 JVM 层，本壳只按帧节拍重读状态并自绘叠加层。
 *
 * 视觉口径（对齐 MyProfile / Chrono 换肤样板）：
 *  - 绢帛底取色板 paperBase；正文墨取 textPrimary / textSecondary / textTertiary，
 *    暖金饰件取 gold1，深金描线取 gold3，朱砂告警取 warn；
 *  - 进场复用 [rememberSpringEnter] / [springEnter] spring 落定；可点件按压走
 *    [InkMotion.pressSpring] 微缩放 + 金辉泛色，`indication = null` 不挂 Material ripple。
 */
@Composable
fun ReplayScreenHost(
    director: ReplayDirector? = null,
    elevation: TerrainElevation? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val palette = LocalSkin.current.palette
    // 高程来源优先级：外部显式注入 > 外部导演自带 > 单例缓存订阅（首帧 Flat，后台解码后重组拿真值）。
    // 回放域内不二次解码 PNG；解码失败由加载器回落 Flat。显式传导演 / 注入高程时不触发资产解码。
    val injectedElevation: TerrainElevation? = elevation ?: director?.elevation
    var cachedElevation by remember {
        mutableStateOf<TerrainElevation?>(DemTerrainCache.peek(DemTerrainLoader.ASSET_PATH))
    }
    DisposableEffect(context) {
        if (injectedElevation == null) DemTerrainLoader.load(context)
        val unsubscribe = DemTerrainCache.observe(DemTerrainLoader.ASSET_PATH) { cachedElevation = it }
        onDispose { unsubscribe() }
    }
    val resolvedElevation: TerrainElevation? =
        injectedElevation ?: cachedElevation ?: TerrainElevation.Flat
    val activeDirector = director ?: remember(resolvedElevation) {
        ReplayDirector(SeedReplay.changping, elevation = resolvedElevation!!)
    }

    var tick by remember { mutableStateOf(0L) }
    var lastFrameNanos by remember { mutableStateOf(0L) }

    LaunchedEffect(activeDirector) {
        // 挂接 / 切换导演实例时复位告警台账：外部注入同一导演跨战役复用进入本壳时，
        // 上一场战役残留的告警不得串到下一场。effect 以导演实例为键，仅在首次挂接或
        // 实例替换时复位，帧循环内累计的告警不会被每帧清空。
        activeDirector.clearWarnings()
        withFrameNanos { now ->
            lastFrameNanos = now
        }
        while (true) {
            withFrameNanos { now ->
                val dtMs = (now - lastFrameNanos).coerceAtLeast(0L) / 1_000_000L
                lastFrameNanos = now
                activeDirector.update(dtMs)
                tick++
            }
        }
    }

    // ── D27 交战 / 渡口水波音效 + D26 推演 BGM 阶段喂入 ──
    val scope = rememberCoroutineScope()
    var lastClashCount by remember { mutableStateOf(0) }
    var lastEncounterCount by remember { mutableStateOf(0) }
    var lastComplete by remember { mutableStateOf(false) }
    // BGM 阶段签名上一帧值：签名不变即边沿未触发，不重算 TurnResult、不喂 checkPhase。
    var lastBgmSig by remember { mutableStateOf<BgmPhaseSignature?>(null) }
    // 恢复令牌：连续交战间隔短于「音效尾巴 + 回升」窗时只有最后一次恢复生效，
    // 否则旧协程会把后一次 duck 提前解除（判据「恢复 ≤800ms」看最后一次交战）。
    var restoreToken by remember { mutableStateOf(0) }
    // 切后台信号：TRIM_MEMORY_UI_HIDDEN 是官方「UI 已不可见」时机，此刻停 BGM；
    // 回前台在首帧按控制器阶段记忆补一次，不叠播（D26 判据 6 的回前台半边）。
    var bgStopped by remember { mutableStateOf(false) }
    // 用户音乐上下沿：起播即让位（停轨），停播即原位接管；只记布尔沿，不另存播放状态。
    var wasUserMusic by remember { mutableStateOf(false) }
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
    // 阶段判定只看列表空非空；占位记录不参与数值结算，仅满足 TurnResult 构造。
    val dummyMove = remember {
        MoveRecord("shell", "shell", "shell", "move",
            doubleArrayOf(0.0, 0.0), doubleArrayOf(0.0, 0.0), "shell", "shell")
    }
    val dummyCombat = remember {
        CombatResolver.CombatResult("shell", "shell", "shell", "shell", 0, 0,
            doubleArrayOf(0.0, 0.0))
    }

    LaunchedEffect(activeDirector) {
        // 绑定本方视角：胜负阶段按 OWN 侧胜负切胜 / 败曲。
        activeDirector.campaign.sides.firstOrNull { it.role == SideRole.OWN }?.id
            ?.let { BgmController.bindPlayerSide(it) }
    }

    SideEffect {
        val d = activeDirector
        // 回前台首帧：只有后台停过才补一次，靠阶段记忆原位恢复，不重复起播。
        if (bgStopped) {
            bgStopped = false
            BgmController.resumeFromBackground()
        }
        // 用户音乐上下沿：起播让位、停播接管（优先级 用户音乐 > 推演 BGM > 无音乐）。
        val userMusic = AudioPlayService.isPlaying
        if (!wasUserMusic && userMusic) BgmController.yieldToUserMusic()
        if (wasUserMusic && !userMusic) BgmController.resumeFromBackground()
        wasUserMusic = userMusic
        // 新增交战效果：战鼓 + 铜镲短击；同步把 BGM 压到 duck 档，音效过后恢复。
        if (d.clashes.size > lastClashCount) {
            InkSoundPool.play(SfxAssetKeys.SFX_BATTLE_CLASH)
            BgmController.duckBgm()
            val token = restoreToken + 1
            restoreToken = token
            scope.launch {
                // 等交战音效放完（大鼓 120ms + 余量）再回升，时间窗取控制器常量不写死。
                delay(BgmController.CLASH_SFX_TAIL_MS.toLong())
                if (restoreToken == token) BgmController.restoreBgm()
            }
        }
        lastClashCount = d.clashes.size
        // 新增遭遇环：渡口水浪轻拍，极轻。
        if (d.encounters.size > lastEncounterCount) {
            InkSoundPool.play(SfxAssetKeys.SFX_RIVER_CROSS)
        }
        lastEncounterCount = d.encounters.size

        val complete = d.campaign.isComplete(d.turn)
        // BGM 阶段喂入只走边沿：签名（导演实例 / 结束态 / 回合档 / 行军态 / 交战非空 / 胜方）不变即不结算；
        // 帧内只读导演状态，重复调用由控制器既有「阶段未变不重起同轨」闸门兜住，此处不再每帧构造 TurnResult。
        val victor = if (complete) d.resolveVictorSideId() else null
        val sig = BgmPhaseSignature(
            director = d,
            complete = complete,
            turnInt = d.turn.toInt(),
            movesActive = d.playing && d.turn > 0.0,
            clashesNonEmpty = d.clashes.isNotEmpty(),
            victorSideId = victor,
        )
        if (sig != lastBgmSig) {
            lastBgmSig = sig
            if (complete) {
                if (!lastComplete) {
                    // 结束帧先按胜方分流战后轨（POST_WIN / POST_LOSE），再由定格通知进 FINALE 收尾轨。
                    // 胜方解析在导演层收口（预设 → 运行态 → 事件 → 兜底）；解析不出 null 时不喂 victory，
                    // 走控制器既有未绑阵营降级告警，不静默 no-op。
                    victor?.let { v ->
                        BgmController.checkPhase(
                            TurnResult(
                                turn = d.turn.toInt().coerceAtLeast(0),
                                moves = emptyList(),
                                encounters = emptyList(),
                                highlights = emptyList(),
                                events = emptyList(),
                                notes = emptyList(),
                                victory = VictoryResult(v, "preset", "战役结束：胜方 $v"),
                            ),
                        )
                    }
                    BgmController.finale()
                }
            } else {
                val moves = if (sig.movesActive) listOf(dummyMove) else emptyList()
                val encounters = if (sig.clashesNonEmpty) listOf(dummyCombat) else emptyList()
                BgmController.checkPhase(
                    TurnResult(
                        turn = d.turn.toInt().coerceAtLeast(0),
                        moves = moves,
                        encounters = encounters,
                        highlights = emptyList(),
                        events = emptyList(),
                        notes = emptyList(),
                        victory = null,
                    ),
                )
            }
        }
        lastComplete = complete
    }

    val campaign = activeDirector.campaign
    val nowMs = System.currentTimeMillis()
    val birthStage = activeDirector.birthStage(nowMs)

    // 页面进场 spring：复用仓内既有 rememberSpringEnter 先例（R79 发现页 / 搜索页同口径）。
    val enter = rememberSpringEnter(visible = true)
    // 整屏按压反馈：点画面任意位置暂停 / 刷新空闲计时，泛色走金辉覆盖，不压尺寸、不挂 ripple。
    val hostInteraction = remember { MutableInteractionSource() }
    val hostPressed by hostInteraction.collectIsPressedAsState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .springEnter(enter)
            .clickable(
                interactionSource = hostInteraction,
                indication = null,
            ) {
                // 播放中点画面任意位置 → 暂停；其余碰屏刷新栏位空闲计时。
                if (activeDirector.playing) activeDirector.pause()
                activeDirector.interact()
            },
    ) {
        // 绢帛暗底；出生阶段 GRID/RISE 由渲染 pass 叠经纬网与地形隆起。
        // 读取 [tick] 作为帧节拍，导演状态变更后驱动本层重读。
        Canvas(Modifier.fillMaxSize()) {
            val shimmer = 0.98f + 0.02f * ((tick and 1).toFloat())
            drawRect(Color(palette.paperBase).copy(alpha = shimmer))
        }
        if (hostPressed) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.glowWarm)),
            )
        }

        // 地形降级标志：DEM 缺失 / 解码失败回落平面时右上角一行小字提示；不阻断推演。
        if (activeDirector.terrainDegraded) {
            BasicText(
                text = "平面地形",
                style = TextStyle(
                    color = Color(palette.textTertiary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(ComponentTokens.spaceXl),
            )
        }

        // BGM 三态喇叭：右上角第二行，避开 Activity 顶栏右侧的回合进度文字；不随空闲计时隐藏。
        BgmSpeakerButton(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = ComponentTokens.space2Xl + ComponentTokens.spaceXl,
                    end = ComponentTokens.spaceXl),
        )

        // 顶栏：无背景，战役名 16sp / 年代 12sp；3 秒无操作自动淡出。
        if (activeDirector.topBarVisible && birthStage == BirthStage.READY) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(ComponentTokens.spaceXl),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "←",
                    style = TextStyle(
                        color = Color(palette.textPrimary).copy(alpha = 0.7f),
                        fontSize = 16.sp,
                    ),
                    modifier = Modifier.padding(end = ComponentTokens.spaceLg),
                )
                BasicText(
                    text = campaign.title,
                    style = TextStyle(
                        color = Color(palette.textPrimary),
                        fontSize = ReplayConfig.TITLE_SP.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                Spacer(Modifier.width(ComponentTokens.spaceMd))
                BasicText(
                    text = campaign.era,
                    style = TextStyle(
                        color = Color(palette.textSecondary),
                        fontSize = ReplayConfig.ERA_SP.sp,
                    ),
                )
            }
        }

        // 告警台账：取最新一条压在顶栏下方展示；台账由导演层截断保最新 N 条，壳层只读不写。
        // 每帧 tick 驱动重组，新告警出现即刷新；台账为空时本行不占布局。
        activeDirector.warnings.lastOrNull()?.let { latestWarning ->
            BasicText(
                text = "⚠ $latestWarning",
                style = TextStyle(
                    color = Color(palette.warn),
                    fontSize = 11.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = ComponentTokens.spaceXl,
                        top = ComponentTokens.space2Xl + ComponentTokens.spaceXl),
            )
        }

        // 底部战斗仪表盘：回合进度蚕丝金线 + 阶段铜点 + 播放控制。
        if (!activeDirector.theaterMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(ComponentTokens.spaceXl),
            ) {
                if (activeDirector.bottomBarExpanded) {
                    DashboardRow(activeDirector)
                } else {
                    // 收起态：只剩一条 4dp 高金线，点金线展开。
                    CollapsedBar { activeDirector.interact() }
                }
            }
        }

        // 悬浮信息卡：3 秒自动消失。
        activeDirector.infoCard?.let { card ->
            BasicText(
                text = "${card.title}｜${card.body}",
                style = TextStyle(
                    color = Color(palette.textPrimary),
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(ComponentTokens.spaceXl),
            )
        }
    }
}

@Composable
private fun DashboardRow(director: ReplayDirector) {
    val palette = LocalSkin.current.palette
    val campaign = director.campaign
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(Color(palette.paperRaised))
            .padding(ComponentTokens.spaceMd),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicText(
                    text = "回合 ${director.turn.toInt()}/${campaign.rounds}",
                    style = TextStyle(
                        color = Color(palette.gold1),
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                Spacer(Modifier.width(ComponentTokens.spaceLg))
                ProgressLine(director.progress().toFloat())
            }
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 播放 / 暂停 / 单步：自绘文字按钮，不用 Material 图标与 ripple。
                PlayPauseButton(director)
                Spacer(Modifier.width(ComponentTokens.spaceXl))
                PhaseCopperDots(director)
            }
        }
    }
}

@Composable
private fun ProgressLine(progress: Float) {
    val palette = LocalSkin.current.palette
    Canvas(Modifier.fillMaxWidth().height(2.dp)) {
        drawLine(
            color = Color(palette.gold3),
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = 1f,
        )
        // 朱砂圆点浮在线上方 2dp，不嵌在线上。
        drawCircle(
            color = Color(palette.warn),
            radius = 4f,
            center = Offset(
                size.width * progress.coerceIn(0f, 1f),
                size.height / 2 - ReplayConfig.PROGRESS_DOT_LIFT_DP.dp.toPx(),
            ),
        )
    }
}

/** 收起态金线：按压泛金辉覆盖，点击展开；按压不挂 Material ripple。 */
@Composable
private fun CollapsedBar(onTap: () -> Unit) {
    val palette = LocalSkin.current.palette
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Box(
        Modifier
            .fillMaxWidth()
            .height(ReplayConfig.COLLAPSED_BAR_DP.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onTap,
            ),
    ) {
        if (pressed) {
            Box(
                Modifier.matchParentSize()
                    .background(Color(palette.glowWarm)),
            )
        }
        Canvas(Modifier.fillMaxWidth().height(ReplayConfig.COLLAPSED_BAR_DP.dp)) {
            drawLine(
                color = Color(palette.gold1),
                start = Offset(0f, size.height / 2),
                end = Offset(size.width, size.height / 2),
                strokeWidth = 1f,
            )
        }
    }
}

@Composable
private fun PlayPauseButton(director: ReplayDirector) {
    val palette = LocalSkin.current.palette
    val playSource = remember { MutableInteractionSource() }
    val playPressed by playSource.collectIsPressedAsState()
    val playScale by animateFloatAsState(
        targetValue = if (playPressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "replay-play-press",
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        // 播放/暂停首槽：推演控制条图标随运行态取 PLAY/PAUSE；读屏名由 semantics 承担。
        Image(
            painter = painterResource(
                SimControlIcons.iconFor(if (director.playing) SimControl.PAUSE else SimControl.PLAY)
            ),
            colorFilter = ColorFilter.tint(Color(palette.gold1)),
            contentDescription = null,
            modifier = Modifier
                .semantics { contentDescription = if (director.playing) "暂停回放" else "播放回放" }
                .graphicsLayer(scaleX = playScale, scaleY = playScale)
                .clickable(
                    interactionSource = playSource,
                    indication = null,
                ) {
                    if (director.playing) director.pause() else director.play()
                }
                .size(20.dp),
        )
        // 暂停态单步前进：下一回合槽位取 SIM_NEXT 图标。
        if (!director.playing) {
            Spacer(Modifier.width(ComponentTokens.spaceLg))
            val stepSource = remember { MutableInteractionSource() }
            val stepPressed by stepSource.collectIsPressedAsState()
            val stepScale by animateFloatAsState(
                targetValue = if (stepPressed) 0.96f else 1f,
                animationSpec = InkMotion.pressSpring(),
                label = "replay-step-press",
            )
            Image(
                painter = painterResource(SimControlIcons.iconFor(SimControl.NEXT)),
                colorFilter = ColorFilter.tint(Color(palette.textTertiary)),
                contentDescription = null,
                modifier = Modifier
                    .semantics { contentDescription = "下一回合" }
                    .graphicsLayer(scaleX = stepScale, scaleY = stepScale)
                    .clickable(
                        interactionSource = stepSource,
                        indication = null,
                    ) {
                        director.stepForward()
                    }
                    .size(18.dp),
            )
        }
    }
}

@Composable
private fun PhaseCopperDots(director: ReplayDirector) {
    val palette = LocalSkin.current.palette
    val current = director.currentPhase()
    Row {
        director.campaign.phases.forEach { phase ->
            val active = phase == current
            Spacer(Modifier.width(ComponentTokens.spaceMd))
            Canvas(Modifier.size(ComponentTokens.spaceMd)) {
                drawCircle(
                    Color(if (active) palette.gold1 else palette.gold3),
                )
            }
        }
    }
}

/**
 * BGM 三态喇叭（切片-22:70 沙盘页右上角）：ON 全开 / LOW 低音量 / OFF 静音，点一下轮转。
 *
 * 为什么放本壳：BGM 喂入与 duck 都在 ReplayScreenHost 链路，喇叭与阶段轨同层，不另设设置页入口。
 * 档位经 [BgmController.cycleSwitch] 立即落盘（AppConfig.bgmSwitch）；重进页面由持久化 store
 * 读回一致状态。用户音乐在播时显式显示「已让位给你的音乐」，不让用户误以为喇叭故障。
 * 失败时怎样：控制器桩未绑 / 偏好缺失时 [BgmController.currentSwitch] 回退 ON；点击轮转不抛异常到 UI。
 */
@Composable
private fun BgmSpeakerButton(modifier: Modifier = Modifier) {
    val palette = LocalSkin.current.palette
    // 本地镜像档位：点击轮转后立即刷新图标；初始值从控制器（已绑持久化 store）读回。
    var switch by remember { mutableStateOf(BgmController.currentSwitch) }
    // 用户音乐优先闸：落文播放器在播时 BGM 池不启新轨；每帧重组时重读，状态变化即刷新提示。
    val userMusicPlaying = AudioPlayService.isPlaying
    val icon = when (switch) {
        BgmSwitch.ON -> "🔊"
        BgmSwitch.LOW -> "🔈"
        BgmSwitch.OFF -> "🔇"
    }
    val stateLabel = when {
        userMusicPlaying -> "已让位给你的音乐"
        // 素材缺失 / 解码失败的弱提示（切片-22:82）：不假装有声，图标文字同时给出降级原因。
        BgmController.bgmDegraded -> "BGM 素材缺失，仅音效"
        switch == BgmSwitch.ON -> "BGM 开"
        switch == BgmSwitch.LOW -> "BGM 低音量"
        else -> "BGM 关"
    }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "replay-speaker-press",
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .background(
                if (pressed) Color(palette.surfaceOverlay) else Color(palette.paperRaised),
            )
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .semantics {
                contentDescription = "$stateLabel；点击切换 BGM 档位（开 / 低音量 / 关）"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                switch = BgmController.cycleSwitch()
            }
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = stateLabel,
            style = TextStyle(
                color = Color(palette.textTertiary),
                fontSize = 11.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        Spacer(Modifier.width(ComponentTokens.spaceSm))
        BasicText(
            text = icon,
            style = TextStyle(color = Color(palette.gold1), fontSize = 16.sp),
        )
    }
}

/**
 * BGM 阶段喂入边沿签名：只取 [BgmController.checkPhase] 裁决真正消费的判据。
 * 导演实例入签名，切换战役 / 导演后首帧强制重喂一次；其余字段等值即视为同一阶段，不重复结算。
 */
private data class BgmPhaseSignature(
    val director: ReplayDirector,
    val complete: Boolean,
    val turnInt: Int,
    val movesActive: Boolean,
    val clashesNonEmpty: Boolean,
    val victorSideId: String?,
)
