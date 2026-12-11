package io.legado.app.ui.map.replay

// F-73 冻结：本模块无具体规格，暂停扩写与新派单；须先出 ≥2 份候选规格→独立选型→再重做（审计 表四#6，U11 回放，待 D17 壳吸收后定去留）

import android.content.ComponentCallbacks2
import android.content.res.Configuration

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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
import io.legado.app.ui.map.sandbox.DemTerrainCache
import io.legado.app.ui.map.sandbox.DemTerrainLoader
import io.legado.app.ui.map.sandbox.TerrainElevation

/**
 * 3D 战役回放自绘壳（ui/map/replay 独占，切片-07）。
 *
 * 不包裹 MaterialTheme：顶栏 / 仪表盘 / 信息卡颜色全部从 [ReplayTokens] 的 12 色 token
 * 转换；绢帛军图三档地貌色取 [ReplaySurface] 派生值。推演时钟、出生编排、交战效果
 * 都在 [ReplayDirector] 纯 JVM 层，本壳只按帧节拍重读状态并自绘叠加层。
 */
@Composable
fun ReplayScreenHost(
    director: ReplayDirector? = null,
    elevation: TerrainElevation? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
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
        if (complete) {
            if (!lastComplete) {
                // 结束帧先按胜方分流战后轨（POST_WIN / POST_LOSE），再由定格通知进 FINALE 收尾轨。
                // 胜方解析在导演层收口（预设 → 运行态 → 事件 → 兜底）；解析不出 null 时不喂 victory，
                // 走控制器既有未绑阵营降级告警，不静默 no-op。
                d.resolveVictorSideId()?.let { victor ->
                    BgmController.checkPhase(
                        TurnResult(
                            turn = d.turn.toInt().coerceAtLeast(0),
                            moves = emptyList(),
                            encounters = emptyList(),
                            highlights = emptyList(),
                            events = emptyList(),
                            notes = emptyList(),
                            victory = VictoryResult(victor, "preset", "战役结束：胜方 $victor"),
                        ),
                    )
                }
                BgmController.finale()
            }
        } else {
            val moves = if (d.playing && d.turn > 0.0) listOf(dummyMove) else emptyList()
            val encounters = if (d.clashes.isNotEmpty()) listOf(dummyCombat) else emptyList()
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
        lastComplete = complete
    }

    val campaign = activeDirector.campaign
    val nowMs = System.currentTimeMillis()
    val birthStage = activeDirector.birthStage(nowMs)

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures {
                    // 播放中点画面任意位置 → 暂停；其余碰屏刷新栏位空闲计时。
                    if (activeDirector.playing) activeDirector.pause()
                    activeDirector.interact()
                }
            },
    ) {
        // 绢帛暗底；出生阶段 GRID/RISE 由渲染 pass 叠经纬网与地形隆起。
        // 读取 [tick] 作为帧节拍，导演状态变更后驱动本层重读。
        Canvas(Modifier.fillMaxSize()) {
            val shimmer = 0.98f + 0.02f * ((tick and 1).toFloat())
            drawRect(Color(ReplaySurface.silkBase).copy(alpha = shimmer))
        }

        // 地形降级标志：DEM 缺失 / 解码失败回落平面时右上角一行小字提示；不阻断推演。
        if (activeDirector.terrainDegraded) {
            BasicText(
                text = "平面地形",
                style = TextStyle(
                    color = Color(ReplayTokens.textTertiary),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp),
            )
        }

        // BGM 三态喇叭：右上角第二行，避开 Activity 顶栏右侧的回合进度文字；不随空闲计时隐藏。
        BgmSpeakerButton(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 16.dp),
        )

        // 顶栏：无背景，战役名 16sp / 年代 12sp；3 秒无操作自动淡出。
        if (activeDirector.topBarVisible && birthStage == BirthStage.READY) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText(
                    text = "←",
                    style = TextStyle(
                        color = Color(ReplayTokens.headerInk),
                        fontSize = 16.sp,
                    ),
                    modifier = Modifier.padding(end = 12.dp),
                )
                BasicText(
                    text = campaign.title,
                    style = TextStyle(
                        color = Color(ReplayTokens.headerInk),
                        fontSize = ReplayConfig.TITLE_SP.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                Spacer(Modifier.width(8.dp))
                BasicText(
                    text = campaign.era,
                    style = TextStyle(
                        color = Color(ReplayTokens.headerInk),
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
                    color = Color(ReplayTokens.textAccent),
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 16.dp, top = 56.dp),
            )
        }

        // 底部战斗仪表盘：回合进度蚕丝金线 + 阶段铜点 + 播放控制。
        if (!activeDirector.theaterMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp),
            ) {
                if (activeDirector.bottomBarExpanded) {
                    DashboardRow(activeDirector)
                } else {
                    // 收起态：只剩一条 4dp 高金线，点金线展开。
                    Canvas(
                        Modifier
                            .fillMaxWidth()
                            .height(ReplayConfig.COLLAPSED_BAR_DP.dp)
                            .pointerInput(Unit) {
                                detectTapGestures { activeDirector.interact() }
                            },
                    ) {
                        drawLine(
                            color = Color(ReplayTokens.brandGold),
                            start = Offset(0f, size.height / 2),
                            end = Offset(size.width, size.height / 2),
                            strokeWidth = 1f,
                        )
                    }
                }
            }
        }

        // 悬浮信息卡：3 秒自动消失。
        activeDirector.infoCard?.let { card ->
            BasicText(
                text = "${card.title}｜${card.body}",
                style = TextStyle(
                    color = Color(ReplayTokens.bgSurface),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(16.dp),
            )
        }
    }
}

@Composable
private fun DashboardRow(director: ReplayDirector) {
    val campaign = director.campaign
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(
                text = "回合 ${director.turn.toInt()}/${campaign.rounds}",
                style = TextStyle(
                    color = Color(ReplayTokens.brandGold),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            Spacer(Modifier.width(12.dp))
            ProgressLine(director.progress().toFloat())
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 播放 / 暂停 / 单步：自绘文字按钮，不用 Material 图标与 ripple。
            PlayPauseButton(director)
            Spacer(Modifier.width(16.dp))
            PhaseCopperDots(director)
        }
    }
}

@Composable
private fun ProgressLine(progress: Float) {
    Canvas(Modifier.fillMaxWidth().height(2.dp)) {
        drawLine(
            color = Color(ReplayTokens.brandCopper),
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = 1f,
        )
        // 朱砂圆点浮在线上方 2dp，不嵌在线上。
        drawCircle(
            color = Color(ReplayTokens.textAccent),
            radius = 4f,
            center = Offset(
                size.width * progress.coerceIn(0f, 1f),
                size.height / 2 - ReplayConfig.PROGRESS_DOT_LIFT_DP.dp.toPx(),
            ),
        )
    }
}

@Composable
private fun PlayPauseButton(director: ReplayDirector) {
    val label = when {
        director.playing -> "⏸"
        else -> "▶"
    }
    BasicText(
        text = label,
        style = TextStyle(
            color = Color(ReplayTokens.brandGold),
            fontSize = 16.sp,
        ),
        modifier = Modifier.pointerInput(Unit) {
            detectTapGestures(
                onTap = {
                    if (director.playing) director.pause() else director.play()
                },
            )
        },
    )
    // 暂停态单步前进。
    if (!director.playing) {
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = "▸▸",
            style = TextStyle(
                color = Color(ReplayTokens.textTertiary),
                fontSize = 14.sp,
            ),
            modifier = Modifier.pointerInput(Unit) {
                detectTapGestures { director.stepForward() }
            },
        )
    }
}

@Composable
private fun PhaseCopperDots(director: ReplayDirector) {
    val current = director.currentPhase()
    Row {
        director.campaign.phases.forEach { phase ->
            val active = phase == current
            Spacer(Modifier.width(8.dp))
            Canvas(Modifier.size(8.dp)) {
                drawCircle(
                    Color(if (active) ReplayTokens.brandGold else ReplayTokens.brandCopper),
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
    Row(
        modifier = modifier
            .semantics {
                contentDescription = "$stateLabel；点击切换 BGM 档位（开 / 低音量 / 关）"
            }
            .pointerInput(Unit) {
                detectTapGestures {
                    switch = BgmController.cycleSwitch()
                }
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(
            text = stateLabel,
            style = TextStyle(
                color = Color(ReplayTokens.textTertiary),
                fontSize = 11.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
        Spacer(Modifier.width(6.dp))
        BasicText(
            text = icon,
            style = TextStyle(color = Color(ReplayTokens.brandGold), fontSize = 16.sp),
        )
    }
}
