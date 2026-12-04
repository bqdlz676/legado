package io.legado.app.core.campaign

import io.legado.app.core.layers.ArbiterLod
import io.legado.app.core.layers.DegradationStep
import io.legado.app.core.campaign.TimelineTheaterArbiterContract.TheaterInput
import io.legado.app.core.campaign.TimelineTheaterArbiterContract.TheaterVerdict

/**
 * 战役回放 · 剧场模式时间轴裁决内核（纯 JVM，功能侧冻结项）。
 *
 * 〔本单定位〕沙盘推演的「剧场模式」：按时间推进战役进程，裁决播放 / 暂停 / 结束 / 反向
 * 四态下的推进时刻、活动事件集、需要开启 / 关闭的视觉要素清单、跨事件跳转过渡方案、
 * 拖拽吸附结果与天象触发请求。本件只判时间轴状态与联动清单：不做渲染、不做寻路、
 * 不裁决异象是否成立。
 *
 * 〔边界口径·冻结〕
 * - 时间驱动只出「时刻 + 事件」；天象是否成立、强度与演出编排归
 *   [io.legado.app.core.anomaly.AnomalyWitnessJudge] 与
 *   [io.legado.app.core.anomaly.AnomalyDirector]，本件只发触发请求 [SkyTriggerRequest]。
 * - 寻路与双模式由 [CampaignModeArbiter] 判，本件只消费 [CampaignModeArbiter.EngineMode]，
 *   不重算 A* / 大圆路线。
 * - 层序与降级阶梯归 [io.legado.app.core.layers.PlanetLayerStackArbiter]，本件只消费 LOD 档与
 *   已落降级步，不重新编排层栈。
 *
 * 〔纯度闸〕core 零 `android.*` / `io.legado.app.ui.*` import（`data_scripts/check-core-purity.py`）；
 * 纯函数 + 不可变数据，不依赖时钟 / 随机 / 网络，时间只作为入参 [TheaterInput.elapsedMs]。
 *
 * 〔结论唯一性〕同一输入同一时刻结论唯一：事件按 offsetMs 再按 id 字典序定序；吸附平手取
 * 较早事件，再平手取 id 字典序；倍速只改推进速率，不改事件顺序与终态。
 */
interface TimelineTheaterArbiterContract {

    /** 战役意图（箭头状态对应军队意图，切片-07:156–161）。 */
    enum class MarchIntent {
        /** 进军：实线金箭头（:157）。 */
        ADVANCE,

        /** 急行军：虚线金箭头，间距短、闪得快（:158）。 */
        RUSH,

        /** 包抄：弧线金箭头，绕山走的曲线（:159）。 */
        FLANK,

        /** 撤退：箭头末端散开的虚线，像人在溃散（:160）。 */
        RETREAT,

        /** 设伏：棋子虚化半透明 + 地面微弱脉冲红点（:161）。 */
        AMBUSH,
    }

    /** 播放四态：播放 / 暂停 / 结束 / 反向；与派单口径一一对应。 */
    enum class PlaybackState {
        /** 播放：沿时间轴正向推进。 */
        PLAYING,

        /** 暂停：时刻冻结，拖拽恢复后不重复触发已演出事件。 */
        PAUSED,

        /** 结束：停留末事件时刻；继续点播按 [TheaterInput.replayRequested] 回放或停留。 */
        FINISHED,

        /** 反向：沿时间轴回退推进。 */
        REVERSE,
    }

    /**
     * 三档倍速：0.5× 慢放 / 1× 常速 / 2× 快进。
     *
     * 规格未给倍速档位（切片-20:87 仅给「1.2s 自动推进」节奏）；按剧场播放器通行三档兜底，
     * 倍率集中此处，B 段对照真机节奏复核。倍速不得改变事件顺序与终态。
     */
    enum class SpeedTier(val factor: Double) {
        SLOW_05(0.5),
        NORMAL_1(1.0),
        FAST_2(2.0),
    }

    /** 视觉要素类别：行军线 / 光柱 / 势力面 / 天象演出。 */
    enum class VisualElementKind {
        MARCH_LINE,
        LIGHT_PILLAR,
        TERRITORY_FACE,
        SKY_PERFORMANCE,
    }

    /** 行军线样式档（切片-07:147–161）；NONE = 不出线。 */
    enum class MarchLineStyle {
        SOLID_GOLD,
        DASHED_GOLD,
        ARC_GOLD,
        SCATTER_DASH,
        FAINT_PULSE,
        NONE,
    }

    /** 光柱档位：无 / 弱 / 标准 / 强；由交战强度与 LOD / 降级档收口。 */
    enum class PillarTier {
        OFF,
        WEAK,
        STANDARD,
        STRONG,
    }

    /** 势力面透明度档：隐藏 / 淡入 / 标准 / 高亮。 */
    enum class TerritoryOpacity {
        HIDDEN,
        FAINT,
        STANDARD,
        EMPHASIZED,
    }

    /**
     * 单条战役事件（不可变纯数据）。
     *
     * @param id 事件标识；局内不得重复，定序平手兜底按 id 字典序
     * @param offsetMs 相对时间轴零点的毫秒时刻；必须 ≥ 0，局内不得重复
     * @param participants 参与者阵营 / 队伍 id 列表；至少 1 个
     * @param placeId 落点地名 / 城池 id；null = 无登记落点
     * @param intent 军队意图，决定行军线样式档
     * @param pillarStrength 交战强度 0.0–1.0；0 = 无交战光柱，越靠上光柱档越强
     * @param skyAnchor 天象锚点码；null = 无天象演出，非空才发触发请求
     */
    data class CampaignEvent(
        val id: String,
        val offsetMs: Long,
        val participants: List<String>,
        val placeId: String?,
        val intent: MarchIntent,
        val pillarStrength: Double,
        val skyAnchor: String?,
    )

    /**
     * 天象触发请求（不可变）：本件只请求、不裁决；成立与否、强度与编排归 anomaly 件。
     * [anchorCode] 原样回传锚点码，供上层交 [AnomalyWitnessJudge] / [AnomalyDirector]。
     */
    data class SkyTriggerRequest(
        val eventId: String,
        val anchorCode: String,
        val requestedAtMs: Long,
    )

    /**
     * 视觉要素开关结论（不可变）：开启 / 关闭成对给出，档位随附。
     *
     * @param kind 要素类别
     * @param targetId 目标标识（事件 id / 参与者 id / 落点 id）
     * @param enabled 是否开启；false 为关闭 / 摘除
     * @param lineStyle 行军线档；非行军线要素为 null
     * @param pillar 光柱档；非光柱要素为 null
     * @param territory 势力面透明度档；非势力面要素为 null
     */
    data class VisualElementToggle(
        val kind: VisualElementKind,
        val targetId: String,
        val enabled: Boolean,
        val lineStyle: MarchLineStyle?,
        val pillar: PillarTier?,
        val territory: TerritoryOpacity?,
    )

    /** 跨事件跳转过渡方案：直接切 / 插入过渡段，互斥。 */
    sealed interface TransitionPlan {

        /** 直接切：间隔短或未跨事件边界，不插过渡段。 */
        data class DirectCut(val reason: String) : TransitionPlan

        /** 插入过渡段：[fromMs] → [toMs]，跨事件边界或间隔逾阈值，视觉层插过渡帧。 */
        data class TransitionSegment(val fromMs: Long, val toMs: Long, val reason: String) : TransitionPlan
    }

    /** 拖拽吸附结论：吸附到最近事件 / 自由时刻，规则唯一可判。 */
    sealed interface SnapResult {

        /** 吸附：距最近事件 ≤ [Contract.SNAP_WINDOW_MS]，[distanceMs] 留痕。 */
        data class Snapped(val eventId: String, val momentMs: Long, val distanceMs: Long) : SnapResult

        /** 自由时刻：超出吸附窗口，停在拖拽目标原时刻。 */
        data class Free(val momentMs: Long) : SnapResult
    }

    /**
     * 裁决输入（不可变快照）。
     *
     * @param events 战役事件序列；空序列落数据不足
     * @param state 当前播放状态
     * @param speed 倍速档；只改推进速率
     * @param currentMs 当前时刻（毫秒）；必须 ≥ 0
     * @param elapsedMs 本拍经过的真实毫秒；纯入参，不读时钟；必须 ≥ 0
     * @param dragTargetMs 拖拽目标时刻；null = 无拖拽，走时间推进
     * @param performedEventIds 已演出事件 id 基线；暂停恢复 / 回退不重复触发，回放时清空
     * @param lod 当前 LOD 档，封顶光柱档
     * @param degradation 已落降级步清单；粒子收束步把光柱降一档
     * @param selectedId 当前选中要素 id；命中参与者的势力面高亮
     * @param mode 消费到的推演模式；NONE 时行军线不出线，本件不重算寻路
     * @param replayRequested 结束态继续点播：true = 回放重开，false = 停留终点
     */
    data class TheaterInput(
        val events: List<CampaignEvent>,
        val state: PlaybackState,
        val speed: SpeedTier,
        val currentMs: Long,
        val elapsedMs: Long,
        val dragTargetMs: Long?,
        val performedEventIds: Set<String>,
        val lod: ArbiterLod,
        val degradation: List<DegradationStep>,
        val selectedId: String?,
        val mode: CampaignModeArbiter.EngineMode,
        val replayRequested: Boolean,
    )

    /**
     * 裁决结论（不可变）。
     *
     * @param momentMs 推进后时刻；夹取在 [0, 末事件时刻]
     * @param state 推进后播放状态
     * @param occurredEvents 截至时刻已发生事件（offset ≤ momentMs，升序）
     * @param activeEvents 本拍仍在生效的活动事件集（已发生且未被同参与者后续事件接替）
     * @param newlyTriggered 本拍新跨越事件（不含已演出基线内的旧事件）
     * @param toggles 需要开启 / 关闭的视觉要素清单
     * @param skyRequests 本拍新发出的天象触发请求；已演出锚点不重发
     * @param transition 跨事件跳转过渡方案
     * @param snap 拖拽吸附结果
     * @param performedEventIds 推进后累计已演出 id；回放重开时为 emptySet（复位）
     * @param replayRestarted 是否结束态点播触发了回放重开
     */
    data class TheaterDecision(
        val momentMs: Long,
        val state: PlaybackState,
        val occurredEvents: List<CampaignEvent>,
        val activeEvents: List<CampaignEvent>,
        val newlyTriggered: List<CampaignEvent>,
        val toggles: List<VisualElementToggle>,
        val skyRequests: List<SkyTriggerRequest>,
        val transition: TransitionPlan,
        val snap: SnapResult,
        val performedEventIds: Set<String>,
        val replayRestarted: Boolean,
    )

    /** 裁决封闭结论：可裁决 / 数据不足 / 不可受理，互斥，禁 null 兜底。 */
    sealed interface TheaterVerdict {

        /** 可裁决：[decision] 为完整剧场结论。 */
        data class Admitted(val decision: TheaterDecision) : TheaterVerdict

        /** 数据不足：事件序列空 / 字段非法 / 标识重复；上层走待补数据分支。 */
        data class InsufficientData(val reason: String) : TheaterVerdict

        /** 不可受理：时刻 / 时长 / 强度越界等非法入参；不猜兜底时刻。 */
        data class Unacceptable(val reason: String) : TheaterVerdict
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 拖拽吸附窗口（毫秒）：目标时刻距最近事件 ≤ 本值即吸附。
         * 规格未给吸附粒度；按剧场滑条 typical 触点容差兜底 800ms，对齐单事件短间隔量级，
         * B 段对照真机滑条手感复核。
         */
        const val SNAP_WINDOW_MS: Long = 800L

        /**
         * 过渡段最短间隔（毫秒）：跳转间隔逾此值或跨事件边界，插入过渡段；否则直接切。
         * 规格未给过渡阈值；按「一眼可辨的跨段跳转」兜底 1200ms。
         */
        const val TRANSITION_MIN_GAP_MS: Long = 1200L

        /** 光柱强档强度门槛：≥ 0.66 记强档。 */
        const val PILLAR_STRONG_MIN: Double = 0.66

        /** 光柱标准档强度门槛：≥ 0.33 记标准档，高于 0 记弱档。 */
        const val PILLAR_STANDARD_MIN: Double = 0.33

        /** 纯函数裁决入口：输入快照 → 封闭结论；不抛异常、不返 null。 */
        fun adjudicate(input: TheaterInput): TheaterVerdict {
            val gate = validate(input)
            if (gate != null) return gate

            val events = input.events.sortedWith(compareBy({ it.offsetMs }, { it.id }))
            val endMs = events.last().offsetMs

            // 结束态分支：点播回放则复位重开；否则停留终点，不重复触发。
            if (input.state == PlaybackState.FINISHED) {
                return if (input.replayRequested) {
                    buildRestart(input)
                } else {
                    buildFinishedStay(input, events, endMs)
                }
            }

            val seeking = input.dragTargetMs != null
            val snap = resolveSnap(events, input.dragTargetMs, input.currentMs)
            val targetMs = when (snap) {
                is SnapResult.Snapped -> snap.momentMs
                is SnapResult.Free -> input.dragTargetMs ?: input.currentMs
            }.coerceIn(0L, endMs)

            val nextMs = when {
                seeking -> targetMs
                else -> advance(input, endMs)
            }

            val nextState = resolveState(input.state, nextMs, endMs, seeking)
            val occurred = events.filter { it.offsetMs <= nextMs }
            val crossed = crossedEvents(events, input.currentMs, nextMs)
            val newlyTriggered = crossed.filter { it.id !in input.performedEventIds }

            val performed = input.performedEventIds + crossed.map { it.id }
            val skyRequests = newlyTriggered
                .filter { !it.skyAnchor.isNullOrBlank() }
                .map { event ->
                    SkyTriggerRequest(
                        eventId = event.id,
                        anchorCode = event.skyAnchor.orEmpty(),
                        requestedAtMs = nextMs,
                    )
                }

            val active = resolveActive(occurred)
            val baseToggles = resolveToggles(input, active, occurred)
            // 天象演出开关：本拍新请求的锚点事件开启演出；成立与否仍归 anomaly 件裁决。
            val skyToggles = skyRequests.map {
                VisualElementToggle(
                    kind = VisualElementKind.SKY_PERFORMANCE,
                    targetId = it.eventId,
                    enabled = true,
                    lineStyle = null,
                    pillar = null,
                    territory = null,
                )
            }
            val toggles = baseToggles + skyToggles
            val transition = resolveTransition(input.currentMs, nextMs, events, seeking)

            return TheaterVerdict.Admitted(
                TheaterDecision(
                    momentMs = nextMs,
                    state = nextState,
                    occurredEvents = occurred,
                    activeEvents = active,
                    newlyTriggered = newlyTriggered,
                    toggles = toggles,
                    skyRequests = skyRequests,
                    transition = transition,
                    snap = snap,
                    performedEventIds = performed,
                    replayRestarted = false,
                ),
            )
        }

        /** 入口闸门：返回封闭结论即拦截；null = 字段齐备可裁决。 */
        private fun validate(input: TheaterInput): TheaterVerdict? {
            if (input.events.isEmpty()) {
                return TheaterVerdict.InsufficientData("战役事件序列为空，剧场时间轴无可编排节点")
            }
            if (input.currentMs < 0L) {
                return TheaterVerdict.Unacceptable("当前时刻为负（${input.currentMs}），时间轴不可定位")
            }
            if (input.elapsedMs < 0L) {
                return TheaterVerdict.Unacceptable("本拍时长为负（${input.elapsedMs} 毫秒），推进不可计算")
            }
            input.dragTargetMs?.let {
                if (it < 0L) return TheaterVerdict.Unacceptable("拖拽目标时刻为负（$it），不可定位")
            }

            val seenIds = mutableSetOf<String>()
            val seenOffsets = mutableSetOf<Long>()
            for (event in input.events) {
                val id = event.id.trim()
                if (id.isEmpty()) return TheaterVerdict.InsufficientData("存在标识空白的战役事件，无法编入时间轴")
                if (!seenIds.add(id)) return TheaterVerdict.InsufficientData("事件「$id」重复登记，时间轴不可定位")
                if (event.offsetMs < 0L) return TheaterVerdict.InsufficientData("事件「$id」时刻为负（${event.offsetMs}），数据异常")
                if (!seenOffsets.add(event.offsetMs)) {
                    return TheaterVerdict.InsufficientData("时刻 ${event.offsetMs} 被事件「$id」与另一事件重复占用")
                }
                if (event.participants.isEmpty()) {
                    return TheaterVerdict.InsufficientData("事件「$id」无参与者，无法归属阵营与势力面")
                }
                if (event.pillarStrength < 0.0 || event.pillarStrength > 1.0) {
                    return TheaterVerdict.Unacceptable(
                        "事件「$id」交战强度越界（${event.pillarStrength}），须在 0.0–1.0 之间",
                    )
                }
            }
            return null
        }

        /** 时间推进：方向 × 倍速 × 本拍时长；夹取在 [0, endMs]。倍速不改顺序与终态。 */
        private fun advance(input: TheaterInput, endMs: Long): Long {
            val direction = when (input.state) {
                PlaybackState.PLAYING -> 1
                PlaybackState.REVERSE -> -1
                PlaybackState.PAUSED, PlaybackState.FINISHED -> 0
            }
            val delta = (input.elapsedMs * input.speed.factor).toLong() * direction
            return (input.currentMs + delta).coerceIn(0L, endMs)
        }

        /** 推进后状态：播到终点记结束；反向退回起点记暂停；其余随原态。 */
        private fun resolveState(
            state: PlaybackState,
            nextMs: Long,
            endMs: Long,
            seeking: Boolean,
        ): PlaybackState {
            if (seeking) return state
            return when (state) {
                PlaybackState.PLAYING -> if (nextMs >= endMs) PlaybackState.FINISHED else PlaybackState.PLAYING
                PlaybackState.REVERSE -> if (nextMs <= 0L) PlaybackState.PAUSED else PlaybackState.REVERSE
                else -> state
            }
        }

        /** 区间跨越事件：正向取 (old, new]，反向取 (new, old]；平移 / 无跨越返回空表。 */
        private fun crossedEvents(
            events: List<CampaignEvent>,
            oldMs: Long,
            newMs: Long,
        ): List<CampaignEvent> {
            val lo = minOf(oldMs, newMs)
            val hi = maxOf(oldMs, newMs)
            return events.filter { it.offsetMs > lo && it.offsetMs <= hi }
        }

        /** 活动事件：同一参与者保留最晚一条，较早者被接替下线。 */
        private fun resolveActive(occurred: List<CampaignEvent>): List<CampaignEvent> {
            val latestByParticipant = linkedMapOf<String, CampaignEvent>()
            for (event in occurred) {
                for (participant in event.participants) {
                    latestByParticipant[participant] = event
                }
            }
            return latestByParticipant.values.distinctBy { it.id }
                .sortedWith(compareBy({ it.offsetMs }, { it.id }))
        }

        /** 视觉要素清单：行军线 / 光柱 / 势力面逐活动事件收口；被接替者出线关闭。 */
        private fun resolveToggles(
            input: TheaterInput,
            active: List<CampaignEvent>,
            occurred: List<CampaignEvent>,
        ): List<VisualElementToggle> {
            val toggles = mutableListOf<VisualElementToggle>()
            val activeIds = active.map { it.id }.toSet()

            // 被同参与者接替的旧事件：行军线关闭，光柱随事件下线。
            for (event in occurred) {
                if (event.id !in activeIds) {
                    toggles += VisualElementToggle(
                        kind = VisualElementKind.MARCH_LINE,
                        targetId = event.id,
                        enabled = false,
                        lineStyle = MarchLineStyle.NONE,
                        pillar = PillarTier.OFF,
                        territory = null,
                    )
                }
            }

            for (event in active) {
                val lineStyle = resolveLineStyle(event, input.mode)
                toggles += VisualElementToggle(
                    kind = VisualElementKind.MARCH_LINE,
                    targetId = event.id,
                    enabled = lineStyle != MarchLineStyle.NONE,
                    lineStyle = lineStyle,
                    pillar = null,
                    territory = null,
                )

                if (event.pillarStrength > 0.0) {
                    toggles += VisualElementToggle(
                        kind = VisualElementKind.LIGHT_PILLAR,
                        targetId = event.id,
                        enabled = true,
                        lineStyle = null,
                        pillar = resolvePillar(event.pillarStrength, input.lod, input.degradation),
                        territory = null,
                    )
                }

                for (participant in event.participants) {
                    val opacity = if (participant == input.selectedId) {
                        TerritoryOpacity.EMPHASIZED
                    } else {
                        TerritoryOpacity.STANDARD
                    }
                    toggles += VisualElementToggle(
                        kind = VisualElementKind.TERRITORY_FACE,
                        targetId = participant,
                        enabled = true,
                        lineStyle = null,
                        pillar = null,
                        territory = opacity,
                    )
                }
            }
            return toggles
        }

        /** 行军线样式：意图映射优先；球面模式正向线走大圆弧线；模式未裁定不出线。 */
        private fun resolveLineStyle(
            event: CampaignEvent,
            mode: CampaignModeArbiter.EngineMode,
        ): MarchLineStyle {
            if (mode == CampaignModeArbiter.EngineMode.NONE) return MarchLineStyle.NONE
            val base = when (event.intent) {
                MarchIntent.ADVANCE -> MarchLineStyle.SOLID_GOLD
                MarchIntent.RUSH -> MarchLineStyle.DASHED_GOLD
                MarchIntent.FLANK -> MarchLineStyle.ARC_GOLD
                MarchIntent.RETREAT -> MarchLineStyle.SCATTER_DASH
                MarchIntent.AMBUSH -> MarchLineStyle.FAINT_PULSE
            }
            // 球面 / 混合模式下，进军与急行军沿大圆最短路径走弧线（切片-20:79）。
            if (mode == CampaignModeArbiter.EngineMode.SPHERE || mode == CampaignModeArbiter.EngineMode.MIXED) {
                if (base == MarchLineStyle.SOLID_GOLD || base == MarchLineStyle.DASHED_GOLD) {
                    return MarchLineStyle.ARC_GOLD
                }
            }
            return base
        }

        /** 光柱档：强度定级 → 粒子收束降级步降一档 → LOD 封顶。 */
        private fun resolvePillar(
            strength: Double,
            lod: ArbiterLod,
            degradation: List<DegradationStep>,
        ): PillarTier {
            var tier = when {
                strength >= PILLAR_STRONG_MIN -> PillarTier.STRONG
                strength >= PILLAR_STANDARD_MIN -> PillarTier.STANDARD
                else -> PillarTier.WEAK
            }
            if (DegradationStep.PARTICLE_TRIM in degradation) {
                tier = stepDown(tier)
            }
            tier = when (lod) {
                ArbiterLod.LOD0 -> capAtMost(tier, PillarTier.WEAK)
                ArbiterLod.LOD1 -> capAtMost(tier, PillarTier.STANDARD)
                ArbiterLod.LOD2, ArbiterLod.LOD3 -> tier
            }
            return tier
        }

        /** 光柱降一档：弱档不再降。 */
        private fun stepDown(tier: PillarTier): PillarTier = when (tier) {
            PillarTier.STRONG -> PillarTier.STANDARD
            PillarTier.STANDARD -> PillarTier.WEAK
            PillarTier.WEAK, PillarTier.OFF -> PillarTier.OFF
        }

        /** 光柱封顶：高于 [max] 降到 [max]。 */
        private fun capAtMost(tier: PillarTier, max: PillarTier): PillarTier =
            if (tier.ordinal > max.ordinal) max else tier

        /** 吸附：最近事件距离 ≤ 窗口即吸附；平手取较早事件，再平手取 id 字典序。非拖拽返回当前时刻自由态。 */
        private fun resolveSnap(events: List<CampaignEvent>, targetMs: Long?, currentMs: Long): SnapResult {
            if (targetMs == null) return SnapResult.Free(currentMs)
            val nearest = events.minWithOrNull(
                compareBy(
                    { kotlin.math.abs(it.offsetMs - targetMs) },
                    { it.offsetMs },
                    { it.id },
                ),
            ) ?: return SnapResult.Free(targetMs)
            val distance = kotlin.math.abs(nearest.offsetMs - targetMs)
            return if (distance <= SNAP_WINDOW_MS) {
                SnapResult.Snapped(eventId = nearest.id, momentMs = nearest.offsetMs, distanceMs = distance)
            } else {
                SnapResult.Free(targetMs)
            }
        }

        /** 过渡方案：拖拽 / 跳转跨事件边界或间隔逾阈值插过渡段；连续推进直接切。 */
        private fun resolveTransition(
            oldMs: Long,
            newMs: Long,
            events: List<CampaignEvent>,
            seeking: Boolean,
        ): TransitionPlan {
            if (!seeking) {
                return TransitionPlan.DirectCut("连续推进，无跨段跳转")
            }
            val gap = kotlin.math.abs(newMs - oldMs)
            val lo = minOf(oldMs, newMs)
            val hi = maxOf(oldMs, newMs)
            val crossed = events.count { it.offsetMs > lo && it.offsetMs <= hi }
            val direction = if (newMs >= oldMs) "正向" else "反向"
            return if (gap >= TRANSITION_MIN_GAP_MS || crossed > 0) {
                TransitionPlan.TransitionSegment(
                    fromMs = oldMs,
                    toMs = newMs,
                    reason = "$direction 跳转跨越 $crossed 个事件边界，间隔 ${gap}ms，插入过渡段",
                )
            } else {
                TransitionPlan.DirectCut("$direction 短距平移，未跨事件边界，直接切")
            }
        }

        /** 结束态停留：时刻钉在终点，已演出基线原样保留，不重发天象请求。 */
        private fun buildFinishedStay(
            input: TheaterInput,
            events: List<CampaignEvent>,
            endMs: Long,
        ): TheaterVerdict {
            val occurred = events.filter { it.offsetMs <= endMs }
            val active = resolveActive(occurred)
            return TheaterVerdict.Admitted(
                TheaterDecision(
                    momentMs = endMs,
                    state = PlaybackState.FINISHED,
                    occurredEvents = occurred,
                    activeEvents = active,
                    newlyTriggered = emptyList(),
                    toggles = resolveToggles(input, active, occurred),
                    skyRequests = emptyList(),
                    transition = TransitionPlan.DirectCut("结束态停留终点"),
                    snap = SnapResult.Free(endMs),
                    performedEventIds = input.performedEventIds,
                    replayRestarted = false,
                ),
            )
        }

        /**
         * 回放重开：时刻归零，已演出清单复位为空集（`emptySet`），天象锚点随回放重新请求；
         * 状态记播放，交正常推进分支的同套规则裁决。
         */
        private fun buildRestart(input: TheaterInput): TheaterVerdict {
            val restartInput = input.copy(
                state = PlaybackState.PLAYING,
                currentMs = 0L,
                dragTargetMs = null,
                performedEventIds = emptySet(),
                replayRequested = false,
                elapsedMs = 0L, // 回放重开不从本拍时长预推进，时刻钉在零点基线
            )
            val inner = adjudicate(restartInput)
            val decision = (inner as TheaterVerdict.Admitted).decision
            return TheaterVerdict.Admitted(decision.copy(replayRestarted = true))
        }
    }
}

/**
 * 剧场时间轴纯函数顾问（归功能侧）：规则收口在 [TimelineTheaterArbiterContract.Contract]，
 * 本对象只做门面转发，写法口径同 [CampaignModeArbiter]：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object TimelineTheaterArbiter : TimelineTheaterArbiterContract {

    /** 裁决门面：委托 [TimelineTheaterArbiterContract.Contract.adjudicate]，纯函数无附加状态。 */
    fun adjudicate(
        input: TimelineTheaterArbiterContract.TheaterInput,
    ): TimelineTheaterArbiterContract.TheaterVerdict =
        TimelineTheaterArbiterContract.Contract.adjudicate(input)
}
