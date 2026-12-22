package io.legado.app.ui.map.replay

// F-73 冻结：本模块无具体规格，暂停扩写与新派单；须先出 ≥2 份候选规格→独立选型→再重做（审计 表四#6，U11 回放，待 D17 壳吸收后定去留）

import android.content.ComponentCallbacks2
import android.content.res.Configuration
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.legado.app.R
import io.legado.app.audio.InkSoundPool
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.help.audio.bgm.BgmController
import io.legado.app.help.sim.CombatResolver
import io.legado.app.help.sim.MoveRecord
import io.legado.app.help.sim.TurnResult
import io.legado.app.help.sim.VictoryResult
import io.legado.app.service.AudioPlayService
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.map.sandbox.DemTerrainCache
import io.legado.app.ui.map.sandbox.DemTerrainLoader
import io.legado.app.ui.map.sandbox.sandboxOverlayCard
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
 *    InkMotion.pressSpring 微缩放 + 金辉泛色，`indication = null` 不挂 Material ripple。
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
    val resolvedElevation: TerrainElevation =
        injectedElevation ?: cachedElevation ?: TerrainElevation.Flat
    val activeDirector = director ?: remember(resolvedElevation) {
        ReplayDirector(SeedReplay.changping, elevation = resolvedElevation)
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
    // 首次进入手势说明：停留一个信息卡周期后自隐；只提示一次，不常驻挡画面。
    var showGestureHint by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(ReplayConfig.INFO_CARD_TTL_MS)
        showGestureHint = false
    }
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

            @Suppress("DEPRECATION")
            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Suppress("DEPRECATION")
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
    val backDesc = stringResource(R.string.back)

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
        // 浮层文字走共用磨砂卡底，压在地形 / 棋子上时不与背景打架。
        if (activeDirector.terrainDegraded) {
            BasicText(
                text = stringResource(R.string.replay_flat_terrain),
                style = TextStyle(
                    color = ComponentTokens.textTertiaryReadable,
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(ComponentTokens.spaceXl)
                    .sandboxOverlayCard(),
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
                Image(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = backDesc,
                    colorFilter = ColorFilter.tint(Color(palette.textPrimary).copy(alpha = 0.7f)),
                    modifier = Modifier
                        .semantics { contentDescription = backDesc }
                        .padding(end = ComponentTokens.spaceLg)
                        .size(20.dp),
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
                Spacer(Modifier.width(ComponentTokens.spaceSm))
                // F-73 冻结期：种子推演为演示占位，标题旁挂小签，不与正式战绩混淆。
                BasicText(
                    text = stringResource(R.string.replay_demo_placeholder),
                    style = TextStyle(
                        color = Color(palette.warn),
                        fontSize = ComponentTokens.fontSize11,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }

        // 告警台账：取最新一条压在顶栏下方展示；台账由导演层截断保最新 N 条，壳层只读不写。
        // 每帧 tick 驱动重组，新告警出现即刷新；台账为空时本行不占布局。
        activeDirector.warnings.lastOrNull()?.let { latestWarning ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = ComponentTokens.spaceXl,
                        top = ComponentTokens.space2Xl + ComponentTokens.spaceXl)
                    .sandboxOverlayCard(),
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_ink_warn),
                    contentDescription = stringResource(R.string.shared_warn_desc),
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(ComponentTokens.spaceSm))
                BasicText(
                    text = latestWarning,
                    style = TextStyle(
                        color = Color(palette.warn),
                        fontSize = ComponentTokens.fontSize11,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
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

        // 首次进入手势说明：点按画面暂停 / 唤回控制条；数秒后自隐，不挂常驻遮挡。
        if (showGestureHint) {
            BasicText(
                text = stringResource(R.string.replay_gesture_hint),
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = ComponentTokens.space2Xl)
                    .sandboxOverlayCard(),
            )
        }

        // 悬浮信息卡：3 秒自动消失；磨砂口径与沙盘信息卡共用 [sandboxOverlayCard]。
        activeDirector.infoCard?.let { card ->
            BasicText(
                text = "${card.title}｜${card.body}",
                style = TextStyle(
                    color = Color(palette.paperRaised),
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = InkFonts.composeFamily,
                ),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(ComponentTokens.spaceXl)
                    .sandboxOverlayCard(),
            )
        }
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
