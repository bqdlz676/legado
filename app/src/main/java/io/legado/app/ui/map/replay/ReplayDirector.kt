package io.legado.app.ui.map.replay

import io.legado.app.ui.map.sandbox.TerrainElevation

/**
 * 出生编排阶段（切片-07 第一帧加载：地形出生）。
 *
 * GRID 0-400ms 经纬网格由暗到亮 → RISE 400-800ms 地形隆起 → FOG 800-1000ms
 * 雾气沉谷 → DROP 1000-1200ms 棋子落地带涟漪 → READY 1200ms 标题 / 面板入场。
 */
enum class BirthStage {
    GRID,
    RISE,
    FOG,
    DROP,
    READY,
}

/** 信息卡类别（回放内：棋子 / 箭头 / 阶段 / 战报）。 */
enum class ReplayInfoKind {
    PIECE,
    ARROW,
    PHASE,
    REPORT,
}

/** 悬浮信息卡：3 秒自动消失，不遮地形。 */
data class ReplayInfoCard(
    val kind: ReplayInfoKind,
    val title: String,
    val body: String,
    val shownAtMs: Long,
) {
    fun expired(nowMs: Long): Boolean = nowMs - shownAtMs >= ReplayConfig.INFO_CARD_TTL_MS
}

/**
 * 战役回放导演（纯 JVM，切片-07 全局编排核心）。
 *
 * 统管：出生编排阶段、推演时钟（播放 / 暂停 / 单步 / 跳转）、战役事件派发、
 * 顶栏 / 底栏空闲自动隐藏、剧场模式、信息卡超时、交战与遭遇效果生成。
 *
 * 时钟可注入：单测喂固定毫秒即可推进各阶段断言，不 sleep、不依赖系统时间。
 * 边界兜底：战役无棋子 / 无阶段时对应 pass 跳过，不崩、不空白态。
 */
class ReplayDirector(
    val campaign: Campaign,
    private val clock: () -> Long = { System.currentTimeMillis() },
    /**
     * 地形高度采样器；由壳层注入沙盘同一个 [TerrainElevation] 实例（DEM 解码失败时
     * 注入 [TerrainElevation.Flat]）。回放域内不二次解码 DEM 资产，只取接口高度。
     */
    val elevation: TerrainElevation = TerrainElevation.Flat,
) {

    private val bornAtMs: Long = clock()

    /** 当前棋子状态（事件派发后就地复制替换）。 */
    private var armies: List<ArmyPiece> = campaign.armies

    /**
     * 地形是否降级为平面（Flat 兜底或 DEM 栅格退化）。
     * 仅供壳层显示一行可见标志；降级不阻断时钟推进 / 事件派发 / 交战检测。
     */
    val terrainDegraded: Boolean get() = ReplayGround.isDegraded(elevation)

    private val appliedEvents = mutableSetOf<String>()
    private val routStartMs = mutableMapOf<String, Long>()

    /**
     * 阈值条件被兜底拒绝（阈值缺失 / 非法）的事件去重键：条件事件每帧重判，
     * 告警只登记一次，避免不满足条件的事件每刷一帧就往台账里灌一条。
     */
    private val conditionRejectedKeys = mutableSetOf<String>()

    // ── 推演时钟 ──

    var playing: Boolean = false
        private set

    /** 当前回合（可小数，供箭头 / 棋子连续跟随）。 */
    var turn: Double = 0.0
        private set

    // ── 选中 / 信息卡 ──

    var selectedPieceId: String? = null
        private set

    var infoCard: ReplayInfoCard? = null
        private set

    // ── 栏位显隐 ──

    var topBarVisible: Boolean = true
        private set

    var bottomBarExpanded: Boolean = true
        private set

    private var lastInteractionMs: Long = clock()

    // ── 剧场模式 ──

    var theaterMode: Boolean = false
        private set

    // ── 交战 / 遭遇效果 ──

    val clashes: MutableList<ClashEffect> = mutableListOf()
    val encounters: MutableList<EncounterRing> = mutableListOf()

    /**
     * 派发 / 边界告警台账：未知动作、目标棋子缺失、条件字段非法等不生效项逐条登记，
     * 供壳层观测；与活栈 warnings 口径一致——不生效必须可观测，不许静默空转。
     * 口径更新（GOTY 单 15）：失守 / 被俘 / 全歼 / 暴露四动作已在派发层落地到
     * [ArmyPiece] 状态位，不再走旧 KDoc 所说的「缺字段被拒绝」分支；本台账只登记
     * 真正未生效项（未知动作、目标缺失、阈值 / 坐标 / 意图标签非法等）。
     * 上限 [MAX_WARNINGS]：超出截断最旧条目、保最新 N 条；复位时机为导演实例新建
     * （一场战役一个导演）或壳层重开回放时调用 [clearWarnings]。
     */
    val warnings: MutableList<String> = mutableListOf()

    /** 登记一条告警；超出上限截断最旧条目，保最新 N 条。 */
    fun recordWarning(message: String) {
        warnings.add(message)
        while (warnings.size > MAX_WARNINGS) warnings.removeAt(0)
    }

    /** 清空告警台账；重开一场战役 / 回放复位时调用（导演新建时台账本为空）。 */
    fun clearWarnings() {
        warnings.clear()
    }

    // 上一帧仍相邻的敌我对子。交战只在「由不相邻变为相邻」的沿边触发：
    // 否则一场交战 DONE 被清理后，位置没动的同一对子下一帧会立刻再炸一场，动画永远清不空。
    private val adjacentClashPairs = mutableSetOf<String>()

    /** 交战触发距离阈值（公里）：敌我棋子进入此距离判定相邻交战。 */
    var clashThresholdKm: Double = CLASH_THRESHOLD_KM
        private set

    // ══════════════════════════ 出生编排 ══════════════════════════

    fun birthElapsedMs(nowMs: Long): Long = (nowMs - bornAtMs).coerceAtLeast(0)

    fun birthStage(nowMs: Long): BirthStage {
        val t = birthElapsedMs(nowMs)
        return when {
            t < ReplayConfig.BIRTH_GRID_END_MS -> BirthStage.GRID
            t < ReplayConfig.BIRTH_RISE_END_MS -> BirthStage.RISE
            t < ReplayConfig.BIRTH_FOG_END_MS -> BirthStage.FOG
            t < ReplayConfig.BIRTH_DROP_END_MS -> BirthStage.DROP
            else -> BirthStage.READY
        }
    }

    // ══════════════════════════ 推演时钟 ══════════════════════════

    fun play() { playing = true }

    fun pause() { playing = false }

    /** 暂停态单步前进一回合；播放中调用不生效（切片-06：▸▸ 仅 ⏸ 状态可用）。 */
    fun stepForward() {
        if (playing) return
        turn = (turn + 1.0).coerceAtMost(campaign.rounds.toDouble())
    }

    /** 拖动金线跳转回合；棋子瞬移、箭头跟切。 */
    fun seek(turnValue: Double) {
        turn = turnValue.coerceIn(0.0, campaign.rounds.toDouble())
        // 时间轴瞬移后位置关系重算，旧的相邻沿边状态作废，避免跳回开战前被沿边标志压住。
        adjacentClashPairs.clear()
    }

    /** 点阶段铜点：跳到该 phase 第一回合，地图箭头瞬切。 */
    fun jumpPhase(phase: BattlePhase) {
        turn = phase.turn.coerceIn(0, campaign.rounds).toDouble()
        adjacentClashPairs.clear()
    }

    fun currentPhase(): BattlePhase? = campaign.phaseAt(turn.toInt())

    fun progress(): Double =
        if (campaign.rounds <= 0) 0.0 else (turn / campaign.rounds).coerceIn(0.0, 1.0)

    // ══════════════════════════ 交互与栏位 ══════════════════════════

    /** 用户碰屏：刷新空闲计时，顶栏 / 底栏重新显出；剧场模式下除退出按钮外不响应。 */
    fun interact() {
        if (theaterMode) return
        lastInteractionMs = clock()
        topBarVisible = true
        bottomBarExpanded = true
    }

    fun selectPiece(pieceId: String?) {
        if (theaterMode) return
        selectedPieceId = pieceId
    }

    fun showInfo(kind: ReplayInfoKind, title: String, body: String) {
        infoCard = ReplayInfoCard(kind, title, body, clock())
    }

    fun enterTheater() {
        theaterMode = true
        selectedPieceId = null
        infoCard = null
    }

    fun exitTheater() {
        theaterMode = false
        lastInteractionMs = clock()
    }

    // ══════════════════════════ 主更新循环 ══════════════════════════

    /**
     * 推进一帧。
     * @param dtMs 距上一帧的毫秒间隔；时钟用于事件 / 卡片 / 效果计时
     */
    fun update(dtMs: Long) {
        val now = clock()

        // 推演推进：每回合 1.2s；播完自动暂停。已在末回合时按播放也要立即钳制停稳，
        // 不能因为外层「未播完」条件不成立就跳过收尾，否则 playing 会一直挂在结束态。
        if (playing) {
            if (!campaign.isComplete(turn)) {
                turn += dtMs.toDouble() / ReplayConfig.TURN_DURATION_MS
            }
            if (campaign.isComplete(turn)) {
                turn = campaign.rounds.toDouble()
                playing = false
            }
        }

        dispatchEvents(now)
        detectClashes(now)
        cleanupEffects(now)

        // 信息卡 3 秒超时收回。
        val card = infoCard
        if (card != null && card.expired(now)) infoCard = null

        // 空闲 3 秒：顶栏淡出；底栏收缩成 4dp 金线。剧场模式下保持锁定不显 UI。
        if (!theaterMode && now - lastInteractionMs >= ReplayConfig.TOP_BAR_IDLE_MS) {
            topBarVisible = false
        }
        if (!theaterMode && now - lastInteractionMs >= ReplayConfig.BOTTOM_BAR_IDLE_MS) {
            bottomBarExpanded = false
        }
    }

    // ══════════════════════════ 事件派发 ══════════════════════════

    private fun dispatchEvents(now: Long) {
        val current = turn.toInt()
        campaign.events.forEachIndexed { index, event ->
            val key = "${event.targetId}#$index"
            if (appliedEvents.contains(key)) return@forEachIndexed
            val triggered = event.turn?.let { current >= it } ?: conditionTriggered(key, event)
            if (!triggered) return@forEachIndexed

            // 边界：目标棋子 id 在战役中不存在；记告警不抛异常，事件仍登记为已点燃，不重复结算。
            val target = armies.firstOrNull { it.id == event.targetId }
            if (target == null) {
                recordWarning("事件「${event.reason}」：目标 ${event.targetId} 缺失，动作 ${event.action} 未生效")
                appliedEvents.add(key)
                return@forEachIndexed
            }

            armies = armies.map { piece ->
                if (piece.id != event.targetId) return@map piece
                @Suppress("REDUNDANT_ELSE_IN_WHEN")
                when (event.action) {
                    EventAction.MORALE_CHANGE ->
                        piece.withMorale(Morale.fromLabel(event.value))
                    EventAction.SUPPLY_CUT ->
                        // 断粮口径对齐活栈 / 并行栈：清补给，不降士气；已溃散棋子不重复结算。
                        if (piece.morale == Morale.ROUT) piece else piece.withSupply(0)
                    EventAction.SURRENDER -> {
                        routStartMs[piece.id] = now
                        piece.withMorale(Morale.ROUT)
                    }

                    // ── 本批补接：状态位已在 ArmyPiece 上，渲染层已消费 ──
                    EventAction.SET_INTENT -> {
                        val intent = Intent.fromLabelOrNull(event.value)
                        if (intent == null) {
                            recordWarning(
                                "事件「${event.reason}」：SET_INTENT 意图标签非法" +
                                    "（value=${event.value}），目标 ${piece.id} 未生效",
                            )
                            piece
                        } else {
                            piece.withIntent(intent)
                        }
                    }
                    EventAction.SET_TARGET -> {
                        val targetPoint = parseTargetPoint(event.value)
                        if (targetPoint == null) {
                            recordWarning(
                                "事件「${event.reason}」：SET_TARGET 坐标缺失或格式非法" +
                                    "（value=${event.value}），目标 ${piece.id} 未生效",
                            )
                            piece
                        } else {
                            piece.withTarget(targetPoint.first, targetPoint.second)
                        }
                    }
                    EventAction.STRENGTH_CHANGE -> {
                        val delta = event.value?.toIntOrNull()
                        if (delta == null) {
                            recordWarning(
                                "事件「${event.reason}」：STRENGTH_CHANGE 兵力增减量非法" +
                                    "（value=${event.value}），目标 ${piece.id} 未生效",
                            )
                            piece
                        } else {
                            piece.withStrengthDelta(delta)
                        }
                    }
                    EventAction.AMBUSH -> piece.withIntent(Intent.AMBUSH)
                    EventAction.FLANK -> piece.withIntent(Intent.FLANK)
                    EventAction.RETREAT -> piece.withIntent(Intent.RETREAT)

                    // ── 本批补接：失守 / 被俘 / 全歼 / 暴露，状态位在 ArmyPiece 上落地 ──
                    // 口径来源：审计第五节「单 3：回放模型补位，接通被拒 4 动作」；
                    // 不引新枚举，复用既有 Morale / Intent 与本批补入的状态位。
                    EventAction.DEFEND_FALL ->
                        // 守方城破失守：出局位落 false；已出局不重复结算。失守≠当场覆没，
                        // 残余兵力 / 士气保留，与全歼（兵力清零）区分。
                        if (piece.alive) piece.withAlive(false) else piece
                    EventAction.CAPTURE ->
                        // 被俘收编：标记被俘；被俘未死，alive 仍为 true；已被俘不二次标记。
                        if (piece.surrendered) piece else piece.withSurrendered(true)
                    EventAction.ANNIHILATE ->
                        // 全军覆没：出局 + 兵力清零；已出局或已无兵不重复结算。
                        if (piece.alive || piece.strength > 0) piece.withAnnihilated() else piece
                    EventAction.FEIGNED_RETREAT ->
                        // 佯退诱敌：位置暴露；已暴露不重复标记。
                        if (piece.exposed) piece else piece.withExposed(true)

                    else -> {
                        // 兜底：部分缺失动作（ROUT / FIRE_ATTACK / SIEGE_ENGINE / BREAKTHROUGH /
                        // NAVAL_ROUT / ESCAPE）与枚举后续扩充、数据管道灌入的新动作，一律在此
                        // 显式拒绝 + 告警，不许静默空转。
                        recordWarning(
                            "事件「${event.reason}」：回放栈暂不支持动作 ${event.action}（目标 ${piece.id}），未生效",
                        )
                        piece
                    }
                }
            }
            appliedEvents.add(key)
        }
    }

    /**
     * 条件触发事件（`turn = null`，按兵力阈值判定；口径对齐活栈 TriggerEngine.matches）。
     *
     * 条件字段真实 schema：回放事件模型无独立 trigger 子对象，阈值走事件 [BattleEvent.value]
     * 整数字串承载（与 STRENGTH_CHANGE 的数值 value 同口径）；`turn` 为 null 即表示
     * 「按兵力条件触发」（见 BattleModels.BattleEvent 的 turn 注释）。
     *
     * 判定语义：目标兵力 **严格低于** 阈值（`strength < threshold`）才点燃，等于 / 高于
     * 均不触发——对齐活栈 `subject.strength >= strengthBelow` 即不命中的既有口径，不另造数值。
     * 兜底：阈值缺失 / 非整数、目标棋子查不到时回落不触发（不误点燃）；非法阈值告警只记一次
     * （[conditionRejectedKeys] 去重），条件事件每帧重判不会刷屏。一次性语义由派发层
     * [appliedEvents] 去重键兜底，点燃后不重复结算。
     */
    private fun conditionTriggered(key: String, event: BattleEvent): Boolean {
        val threshold = event.value?.trim()?.toIntOrNull()
        if (threshold == null) {
            if (conditionRejectedKeys.add(key)) {
                recordWarning(
                    "事件「${event.reason}」：兵力阈值条件缺失或非法" +
                        "（value=${event.value}），目标 ${event.targetId} 未生效",
                )
            }
            return false
        }
        val target = armies.firstOrNull { it.id == event.targetId } ?: return false
        return target.strength < threshold
    }

    /**
     * 解析 SET_TARGET 的 value 坐标串，格式 "lat,lng"；非法 / 缺项返回 null，由调用方记告警。
     * 回放事件模型无独立 targetPos 字段（对照活栈 EventDef.targetPos），坐标暂走 value 串承载。
     */
    private fun parseTargetPoint(value: String?): Pair<Double, Double>? {
        val parts = value?.split(",")?.map { it.trim() } ?: return null
        if (parts.size != 2) return null
        val lat = parts[0].toDoubleOrNull() ?: return null
        val lng = parts[1].toDoubleOrNull() ?: return null
        return lat to lng
    }

    // ══════════════════════════ 交战 / 遭遇检测 ══════════════════════════

    /**
     * 交战配对池过滤：只有仍在阵、未被俘的棋子才进入敌我两两配对。
     *
     * 出局（[ArmyPiece.alive] = false，阵亡 / 失守 / 全歼）已脱离战斗序列，不构成交战对象；
     * 被俘（[ArmyPiece.surrendered]，被敌方收编控制）丧失交战意愿与自主权，基线语义上
     * 同属「不在阵」口径，故一并移出配对池——理由：被俘单位不会再向原阵营的敌人出击，
     * 拿它配对会把交战特效挂在已丧失战斗力的棋子上。
     * 边界：视觉 / 箭头派生仍展示棋子本体，渲染层是否隐去由后续 GOTY 单收口，本过滤
     * 只作用于交战配对，不改 [armies] / [visuals] / [arrows] 的既有输出。
     */
    private fun fieldFighting(piece: ArmyPiece): Boolean = piece.alive && !piece.surrendered

    private fun detectClashes(now: Long) {
        val own = armiesByRole(SideRole.OWN).filter(::fieldFighting)
        val enemy = armiesByRole(SideRole.ENEMY).filter(::fieldFighting)
        val currentAdjacent = mutableSetOf<String>()
        own.forEach { a ->
            enemy.forEach { b ->
                val dist = LatLng(a.lat, a.lng).distanceKm(LatLng(b.lat, b.lng))
                val pairKey = "${a.id}~${b.id}"
                if (dist <= clashThresholdKm) {
                    currentAdjacent.add(pairKey)
                    // 沿边触发：上一帧不相邻、这一帧才贴近才开战；同一场交战未结束前不重复生成。
                    if (!adjacentClashPairs.contains(pairKey) && !hasActiveClash(now)) {
                        val mid = LatLng((a.lat + b.lat) / 2, (a.lng + b.lng) / 2)
                        clashes.add(
                            ClashEffect(
                                id = "clash-${a.id}-${b.id}",
                                point = mid,
                                startedAtMs = now,
                                groundHeight = ReplayGround.heightAt(elevation, mid.lat, mid.lng),
                            ),
                        )
                    }
                }
            }
        }
        adjacentClashPairs.clear()
        adjacentClashPairs.addAll(currentAdjacent)

        // 箭头相遇 → 300ms 朱砂遭遇光环。
        val arrows = arrows()
        arrows.forEachIndexed { i, a ->
            arrows.drop(i + 1).forEach { b ->
                if (a.role != b.role && a.meets(b, clashThresholdKm)) {
                    val mid = a.points.last()
                    if (encounters.none { it.active(now) && it.point.distanceKm(mid) <= clashThresholdKm }) {
                        encounters.add(
                            EncounterRing(
                                id = "enc-${a.armyId}-${b.armyId}",
                                point = mid,
                                startedAtMs = now,
                                groundHeight = ReplayGround.heightAt(elevation, mid.lat, mid.lng),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun hasActiveClash(now: Long): Boolean = clashes.any { !it.isFinished(now) }

    private fun cleanupEffects(now: Long) {
        clashes.removeAll { it.isFinished(now) }
        encounters.removeAll { it.isFinished(now) }
    }

    // ══════════════════════════ 派生视图数据 ══════════════════════════

    fun armies(): List<ArmyPiece> = armies

    fun armiesByRole(role: SideRole): List<ArmyPiece> =
        armies.filter { campaign.sideOf(it)?.role == role }

    private fun roleOf(piece: ArmyPiece): SideRole? = campaign.sideOf(piece)?.role

    /** 棋子视觉状态列表；溃散棋子按已持续毫秒决定碎片 / 残影圈；基座高度按注入高程贴地采样。 */
    fun visuals(): List<PieceVisual> = armies.map { piece ->
        val routElapsed = routStartMs[piece.id]?.let { clock() - it }
        PieceVisual.of(
            piece = piece,
            role = roleOf(piece),
            selected = piece.id == selectedPieceId,
            routElapsedMs = routElapsed,
            elevation = elevation,
        )
    }

    /** 行军箭头列表；设伏棋子不出兵锋；箭身节点按注入高程贴地采样。 */
    fun arrows(): List<BattleArrow> = armies.mapNotNull { piece ->
        BattleArrow.fromPiece(piece, roleOf(piece) ?: SideRole.OWN, elevation)
    }

    /** 势力 / 战线多边形列表；无多边形数据时为空，渲染 pass 跳过。 */
    fun frontSectors(): List<ReplayFrontSector> = campaign.sectors

    /** 多边形逐顶点贴地采样结果（多边形 → 地表点序列），供渲染 pass 拼贴起伏色块。 */
    fun sectorSurface(): List<Pair<ReplayFrontSector, List<GroundPoint>>> =
        campaign.sectors.map { it to it.sampleSurface(elevation) }

    /**
     * 战役结束胜方解析（BGM 战后胜 / 败分流来源，POST_WIN / POST_LOSE 可达性收口）。
     *
     * 判定优先级：① 剧本预设 [Campaign.presetVictorSideId]；② 运行态反推：仅剩一方尚有未溃散、
     * 有兵、未出局、未被俘的军队；③ 事件反推：被投降事件点名的阵营为败方，候选胜方须仍握有存活
     * 战力（与②同一口径谓词），否则事件反推不予采信；④ 确定性兜底 [Campaign.fallbackVictorSideId]
     * （OWN 视角阵营）。
     * 空战役无阵营返回 null，宿主不喂 victory，走控制器既有未绑阵营降级告警，不静默 no-op。
     */
    fun resolveVictorSideId(): String? {
        campaign.presetVictorSideId()?.let { return it }

        // 存活战力口径（GOTY 单 15）：未溃散、有兵，且未出局、未被俘。
        // 出局（alive=false，阵亡 / 失守 / 全歼）与被俘（surrendered，被敌方收编）已脱离本方
        // 战斗序列，不能作为本方仍在坚守的证据，故不计入存活战力；与 detectClashes 配对池
        // 过滤同口径。注：全歼已把兵力清零，既有 strength > 0 条件已排除；失守保留残兵，
        // 必须靠 alive 位排除，这是 GOTY-04 验收观察到的旧偏差点。
        val aliveSideIds = armies
            .filter { it.alive && !it.surrendered && it.morale != Morale.ROUT && it.strength > 0 }
            .mapNotNull { campaign.sideOf(it)?.id }
            .distinct()
        if (aliveSideIds.size == 1) return aliveSideIds.first()

        // 事件反推（GOTY-20 收口验收观察项 O1）：投降事件点名的阵营为败方；候选胜方必须仍握有
        // 存活战力（与上方 aliveSideIds 同一谓词）。理由：投降事件只证明败方认输，并不自动等于
        // 另一方仍在坚守——若候选胜方已全灭（无存活 / 未被俘 / 未溃散 / 有兵的战力），事件反推
        // 不予采信，回落④确定性兜底，避免把已全灭一侧反推为胜方。双方均无存活战力时兜底按既有
        // 口径确定性返回 OWN 视角阵营，不崩、不臆造胜方；本分支不修改 armies 状态位。
        val routedSideIds = campaign.events.mapNotNull { event ->
            if (event.action == EventAction.SURRENDER) {
                armies.firstOrNull { it.id == event.targetId }?.sideId
            } else {
                null
            }
        }.toSet()
        if (routedSideIds.isNotEmpty()) {
            campaign.sides.firstOrNull { it.id !in routedSideIds && it.id in aliveSideIds }
                ?.let { return it.id }
        }

        return campaign.fallbackVictorSideId()
    }

    companion object {
        /** 交战相邻阈值：敌我棋子相距 10 公里内判定相邻（地形视野内的近身距离）。 */
        const val CLASH_THRESHOLD_KM: Double = 10.0

        /** 告警台账上限：超出截断最旧条目、保最新 N 条，避免长战役只增不减。 */
        const val MAX_WARNINGS: Int = 20
    }
}
