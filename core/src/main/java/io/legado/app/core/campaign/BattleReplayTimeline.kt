package io.legado.app.core.campaign

/**
 * 战役沙盘 · 战局回放时间轴与关键帧索引内核（纯 JVM，功能侧冻结项）。
 *
 * 口径同 [TurnAdvanceContract] / [BattleOutcomeSummaryContract]：只声明不可变帧 / 快照 / 关键帧 /
 * 时点状态与四态结论 [BattleReplayResult]；回放动画、滑条配色、地图镜头联动归上层与视觉侧，
 * core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸 `data_scripts/check-core-purity.py`）。
 *
 * 〔本单定位〕整局逐回合记录编成可拖动时间轴：回合 → 时间戳映射、关键帧（开战 / 转折 / 失守 /
 * 终局）识别标注、按时间点求状态（已发生事件 + 当时战线 / 兵力摘要）、拖动与跳转定位。回放 UI
 * 与地图联动另单；本内核不持有运行时状态、不读时钟。
 *
 * 〔结论优先级·写死〕空帧表 → [BattleReplayResult.Empty]；逐帧字段闸门 → 回合号 / 时间戳闸门 →
 * 时长闸门 → 缺回合稀疏记账 → 关键帧识别；前置边界命中即返回，不抛异常、不猜阵营、不兜底。
 *
 * 〔边界口径·冻结〕回合号负 / 重复、时间戳负 / 重复 / 倒挂、阵营标识空白 / 重复、兵力补给为负、
 * 回合时长为负、整局时长 0、帧内无阵营 → [BattleReplayResult.InsufficientData]；首末之间断档 →
 * [BattleReplayResult.SparseTimeline]（已得帧随附，缺项列明）；事件关键帧规则无命中仍出
 * [BattleReplayResult.Timeline]，不阻断回放。
 */
interface BattleReplayTimelineContract {

    /** 关键帧类别：开战 / 转折 / 失守 / 终局；上层标签经视觉侧映射，本内核只按帧字段收口。 */
    enum class KeyframeKind {
        /** 开战：整局第一帧，时间轴起点锚点。 */
        OPENING,

        /** 转折：较上一帧大幅兵力折损（触 [Contract.TURNING_POINT_DROP_RATIO]），战局易势。 */
        TURNING_POINT,

        /** 失守：城池归属较上一任易手（含转无主 / 空城）；按城池逐条记账。 */
        BREACH,

        /** 终局：末帧标记收场；无终局标志帧时不出本类关键帧。 */
        FINALE,
    }

    /**
     * 单阵营时点快照（不可变）。
     *
     * @param sideId 阵营标识；空白落 InsufficientData，同帧内不得重复
     * @param sideName 可读名（仅标注回源，不参与裁决）
     * @param strength 本帧可战规模；必须 ≥ 0
     * @param supply 本帧补给存量；必须 ≥ 0
     */
    data class ReplaySideSnapshot(
        val sideId: String,
        val sideName: String,
        val strength: Double,
        val supply: Double,
    )

    /**
     * 单回合回放帧（不可变）。
     *
     * @param turn 回合号；必须 ≥ 0，局内不得重复
     * @param timestamp 帧在时间轴上的毫秒时间戳；必须 ≥ 0，随回合严格递增
     * @param durationMillis 本回合时长（毫秒）；必须 ≥ 0；各帧时长之和为 0 落时长 0 分支
     * @param sides 本帧阵营快照表；空表落 InsufficientData
     * @param cityChanges 本帧城池易手表；无易手为空表；条目复用 [BattleOutcomeSummaryContract.CityChange]
     * @param terminal 本帧是否终局帧；true 才记 [KeyframeKind.FINALE]
     * @param note 本帧可读事件短句；null = 无附加说明
     */
    data class ReplayTurnFrame(
        val turn: Int,
        val timestamp: Long,
        val durationMillis: Long,
        val sides: List<ReplaySideSnapshot>,
        val cityChanges: List<BattleOutcomeSummaryContract.CityChange>,
        val terminal: Boolean,
        val note: String?,
    )

    /**
     * 单条关键帧（不可变）；列表按时间戳 / 类别序数 / 目标标识确定性排序。
     *
     * @param kind 类别；[turn] 命中回合；[timestamp] 命中时间戳供滑条定位
     * @param targetId 目标标识（sideId 或 cityId）；开战 / 终局为 null
     * @param label 短标注；[description] 中文短句，可直接进关键帧说明栏
     */
    data class Keyframe(
        val kind: KeyframeKind,
        val turn: Int,
        val timestamp: Long,
        val targetId: String?,
        val label: String,
        val description: String,
    )

    /** 单阵营兵力摘要：时点状态战线 / 兵力条目，取截至时点最近一帧快照。 */
    data class SideStrengthSummary(
        val sideId: String,
        val sideName: String,
        val strength: Double,
        val supply: Double,
    )

    /**
     * 时点回放状态（不可变）；拖动 / 跳转定位后随附，供战报卡与地图层消费。
     *
     * @param turn 当前帧回合号；起点之前为 null
     * @param timestamp 当前定位时间戳；越界定位夹取到区间端点
     * @param occurredTurns 截至时点已发生回合号（升序）
     * @param sides 各阵营最新兵力摘要；后帧覆盖先前同名快照
     * @param holdings 截至时点城池归属：cityId → 归属阵营（null = 无主）
     * @param keyframesUpTo 截至时点已命中关键帧（时间戳 ≤ 当前时点）
     */
    data class ReplayState(
        val turn: Int?,
        val timestamp: Long,
        val occurredTurns: List<Int>,
        val sides: List<SideStrengthSummary>,
        val holdings: Map<String, String?>,
        val keyframesUpTo: List<Keyframe>,
    )

    /** 四态封闭结论：完整 / 稀疏 / 空回放 / 数据不足，互斥，禁 null 兜底。 */
    sealed interface BattleReplayResult {

        /** 完整时间轴：回合连续、时间戳合法、时长非 0；[frames] 升序，[keyframes] 已标注。 */
        data class Timeline(
            val frames: List<ReplayTurnFrame>,
            val keyframes: List<Keyframe>,
        ) : BattleReplayResult

        /** 稀疏时间轴：首末回合间断档；[frames] 已得帧，[missing] 逐项列明缺回合，[reason] 说明口径。 */
        data class SparseTimeline(
            val frames: List<ReplayTurnFrame>,
            val missing: List<String>,
            val reason: String,
        ) : BattleReplayResult

        /** 空回放：帧表为空；上层走待补数据分支，不出空白滑条。 */
        data object Empty : BattleReplayResult

        /** 数据不足：非法 / 越界 / 时长 0；上层走待补 / 重判分支，不猜兜底帧。 */
        data class InsufficientData(val reason: String) : BattleReplayResult
    }

    /** 定位结论：命中帧 / 起点之前 / 终点之后 / 不可定位，互斥。 */
    sealed interface ReplayLookup {

        /** 命中帧：[index] 帧表下标，[frame] 定位帧，[state] 截至该帧状态。 */
        data class Found(val index: Int, val frame: ReplayTurnFrame, val state: ReplayState) : ReplayLookup

        /** 早于首帧：尚无事件，[state] 为空战线基线，滑条夹取起点。 */
        data class BeforeStart(val state: ReplayState) : ReplayLookup

        /** 晚于末帧：[state] 终局全量状态，滑条夹取终点。 */
        data class AfterEnd(val state: ReplayState) : ReplayLookup

        /** 不可定位：结论为 Empty / InsufficientData，帧表不可消费。 */
        data class Unavailable(val reason: String) : ReplayLookup
    }

    /** 判定规则口径（纯函数，阈值常量单一来源，供单测逐例核对）。 */
    object Contract {

        /**
         * 转折兵力折损门槛：较上一帧同阵营折损比例 ≥ 本值记转折关键帧。
         *
         * 依据：切片未给转折阈值；按「折损逾四分之一即改变战场均势」取 0.25，量级对齐战果偏差
         * 中度倍率 [BattleOutcomeSummaryContract.Contract.CASUALTY_MODERATE_RATIO] 保守侧；
         * 阈值集中此处，B 段对照战例复核。
         */
        const val TURNING_POINT_DROP_RATIO: Double = 0.25

        /** 纯函数建轴：帧表 → 四态结论；校验顺序见接口 KDoc，本函数纯，不读时钟不抛异常。 */
        fun build(frames: List<ReplayTurnFrame>): BattleReplayResult {
            // 闸门①：空帧表。无记录不算「战事平稳」，显式落空回放态。
            if (frames.isEmpty()) {
                return BattleReplayResult.Empty
            }

            val fieldIssue = validateFrames(frames)
            if (fieldIssue != null) {
                return BattleReplayResult.InsufficientData(fieldIssue)
            }

            val ordered = frames.sortedBy { it.turn }
            val turnIssue = validateTurnAndTimestamps(ordered)
            if (turnIssue != null) {
                return BattleReplayResult.InsufficientData(turnIssue)
            }

            // 时长闸门：各帧时长皆 0 则无可播时段，显式落数据不足。
            val totalDuration = ordered.sumOf { it.durationMillis }
            if (totalDuration <= 0L) {
                return BattleReplayResult.InsufficientData(
                    "整局回放时长为 $totalDuration 毫秒，无可播时段，时间轴无法编排",
                )
            }

            val missing = findMissingTurns(ordered)
            val keyframes = detectKeyframes(ordered)

            return if (missing.isEmpty()) {
                BattleReplayResult.Timeline(frames = ordered, keyframes = keyframes)
            } else {
                BattleReplayResult.SparseTimeline(
                    frames = ordered,
                    missing = missing,
                    reason = "回合号不连续，部分回合记录缺失，时间轴按现有帧编排并标注稀疏段",
                )
            }
        }

        /** 拖动定位：取时间戳 ≤ 查询时点的最近帧；越界落 BeforeStart / AfterEnd；不可消费落 Unavailable。 */
        fun locate(result: BattleReplayResult, timestamp: Long): ReplayLookup {
            val frames = framesOf(result) ?: return unavailable(result)
            if (frames.isEmpty()) return ReplayLookup.Unavailable("时间轴帧表为空，不可定位")

            val first = frames.first()
            val last = frames.last()
            if (timestamp < first.timestamp) {
                return ReplayLookup.BeforeStart(buildState(frames, cursorIndex = -1, queryTimestamp = timestamp))
            }
            if (timestamp > last.timestamp) {
                return ReplayLookup.AfterEnd(buildState(frames, cursorIndex = frames.lastIndex, queryTimestamp = timestamp))
            }
            val index = frames.indexOfLast { it.timestamp <= timestamp }
            val cursor = frames[index]
            return ReplayLookup.Found(
                index = index,
                frame = cursor,
                state = buildState(frames, cursorIndex = index, queryTimestamp = timestamp),
            )
        }

        /** 跳转定位：按回合号求状态；稀疏段缺失回合回退最近已得帧，不抛异常、不猜缺帧内容。 */
        fun locateTurn(result: BattleReplayResult, turn: Int): ReplayLookup {
            val frames = framesOf(result) ?: return unavailable(result)
            if (frames.isEmpty()) return ReplayLookup.Unavailable("时间轴帧表为空，不可定位")

            val first = frames.first()
            val last = frames.last()
            if (turn < first.turn) {
                return ReplayLookup.BeforeStart(buildState(frames, cursorIndex = -1, queryTimestamp = first.timestamp))
            }
            if (turn > last.turn) {
                return ReplayLookup.AfterEnd(buildState(frames, cursorIndex = frames.lastIndex, queryTimestamp = last.timestamp))
            }
            val index = frames.indexOfLast { it.turn <= turn }
            val cursor = frames[index]
            return ReplayLookup.Found(
                index = index,
                frame = cursor,
                state = buildState(frames, cursorIndex = index, queryTimestamp = cursor.timestamp),
            )
        }

        /** 帧表抽取：完整 / 稀疏态返回已得帧；空 / 数据不足态返回 null，交 Unavailable 分支。 */
        private fun framesOf(result: BattleReplayResult): List<ReplayTurnFrame>? = when (result) {
            is BattleReplayResult.Timeline -> result.frames
            is BattleReplayResult.SparseTimeline -> result.frames
            BattleReplayResult.Empty,
            is BattleReplayResult.InsufficientData,
            -> null
        }

        /** 不可定位分支：把中文理由原样带回，不补空状态。 */
        private fun unavailable(result: BattleReplayResult): ReplayLookup.Unavailable = when (result) {
            BattleReplayResult.Empty -> ReplayLookup.Unavailable("回放记录为空，时间轴不可定位")
            is BattleReplayResult.InsufficientData -> ReplayLookup.Unavailable(result.reason)
            else -> ReplayLookup.Unavailable("时间轴状态不可消费，不可定位")
        }

        /** 逐帧字段闸门：返回中文理由即数据不足；null = 字段齐备。 */
        private fun validateFrames(frames: List<ReplayTurnFrame>): String? {
            for (frame in frames) {
                if (frame.turn < 0) return "回合号为负（${frame.turn}），回放帧数据异常"
                if (frame.timestamp < 0L) return "回合 ${frame.turn} 时间戳为负（${frame.timestamp}），回放帧数据异常"
                if (frame.durationMillis < 0L) {
                    return "回合 ${frame.turn} 时长为负（${frame.durationMillis} 毫秒），回放帧数据异常"
                }
                if (frame.sides.isEmpty()) return "回合 ${frame.turn} 无阵营快照，无法编入时间轴"

                val seenSideIds = mutableSetOf<String>()
                for (side in frame.sides) {
                    val sideId = side.sideId.trim()
                    if (sideId.isEmpty()) return "回合 ${frame.turn} 存在阵营标识空白的快照，回放无法归属"
                    if (!seenSideIds.add(sideId)) return "回合 ${frame.turn} 阵营「$sideId」重复登记，回放帧数据异常"
                    if (side.strength < 0.0 || side.supply < 0.0) {
                        return "回合 ${frame.turn} 阵营「${side.sideName}」兵力或补给为负" +
                            "（兵力 ${side.strength} / 补给 ${side.supply}），数据异常"
                    }
                }

                for (change in frame.cityChanges) {
                    if (change.cityId.isBlank()) return "回合 ${frame.turn} 存在城池标识空白的易手记录"
                }
            }
            return null
        }

        /** 回合号 / 时间戳闸门：重复回合、重复时间戳、时间戳随回合倒挂，逐项拒绝。 */
        private fun validateTurnAndTimestamps(ordered: List<ReplayTurnFrame>): String? {
            val seenTurns = mutableSetOf<Int>()
            val seenTimestamps = mutableSetOf<Long>()
            for (frame in ordered) {
                if (!seenTurns.add(frame.turn)) return "回合 ${frame.turn} 重复登记，回放帧数据异常"
                if (!seenTimestamps.add(frame.timestamp)) {
                    return "时间戳 ${frame.timestamp} 被回合 ${frame.turn} 与另一回合重复占用，时间轴不可定位"
                }
            }
            for (i in 1..ordered.lastIndex) {
                val prev = ordered[i - 1]
                val cur = ordered[i]
                if (prev.timestamp > cur.timestamp) {
                    return "回合 ${cur.turn} 时间戳 ${cur.timestamp} 早于上一回合 ${prev.turn} 的 " +
                        "${prev.timestamp}，时间轴倒挂"
                }
            }
            return null
        }

        /** 缺回合扫描：首末之间未出现的回合逐项列明；连续无断档返回空表。 */
        private fun findMissingTurns(ordered: List<ReplayTurnFrame>): List<String> {
            val turns = ordered.map { it.turn }.toSet()
            val first = turns.minOrNull() ?: return emptyList()
            val last = turns.maxOrNull() ?: return emptyList()
            return (first..last).filter { it !in turns }.map { "回合 $it 记录缺失" }
        }

        /**
         * 关键帧识别：开战取首帧；终局取末帧终局标志；失守按城池易手逐条；转折按大幅折损逐条。
         * 事件规则全程无命中返回空表，时间轴仍可回放。
         */
        private fun detectKeyframes(ordered: List<ReplayTurnFrame>): List<Keyframe> {
            val keyframes = mutableListOf<Keyframe>()
            val opening = ordered.first()
            keyframes.add(
                Keyframe(
                    kind = KeyframeKind.OPENING,
                    turn = opening.turn,
                    timestamp = opening.timestamp,
                    targetId = null,
                    label = "开战",
                    description = "第 ${opening.turn} 回合开战，回放时间轴起点",
                ),
            )

            // 跨帧累计城池持有：失守比对上一任持有者，不是上一帧易手表；
            // 否则中间未动的城池会被重复误标失守。
            val holdings = linkedMapOf<String, String?>()
            for (change in opening.cityChanges) {
                holdings[change.cityId] = change.toSideId
            }

            for (index in 1..ordered.lastIndex) {
                val cur = ordered[index]
                val prev = ordered[index - 1]

                // 转折：任一阵营较上一帧折损比例触门槛；多阵营命中各记一条，排序兜底。
                for (side in cur.sides) {
                    val prior = prev.sides.firstOrNull { it.sideId == side.sideId } ?: continue
                    if (prior.strength > 0.0) {
                        val dropRatio = (prior.strength - side.strength) / prior.strength
                        if (dropRatio >= TURNING_POINT_DROP_RATIO) {
                            keyframes.add(
                                Keyframe(
                                    kind = KeyframeKind.TURNING_POINT,
                                    turn = cur.turn,
                                    timestamp = cur.timestamp,
                                    targetId = side.sideId,
                                    label = "转折",
                                    description = "阵营「${side.sideName}」兵力由 ${prior.strength} " +
                                        "降至 ${side.strength}，折损比例 ${"%.2f".format(dropRatio)}，战局转折",
                                ),
                            )
                        }
                    }
                }

                // 失守：归属与累计持有者不同（含转无主）逐条记账，随后更新持有。
                for (change in cur.cityChanges) {
                    val priorHolder = holdings[change.cityId]
                    if (priorHolder != change.toSideId) {
                        keyframes.add(
                            Keyframe(
                                kind = KeyframeKind.BREACH,
                                turn = cur.turn,
                                timestamp = cur.timestamp,
                                targetId = change.cityId,
                                label = "失守",
                                description = "城池「${change.cityName}」归属由 " +
                                    "${priorHolder ?: "无主"} 转为 ${change.toSideId ?: "无主"}",
                            ),
                        )
                    }
                    holdings[change.cityId] = change.toSideId
                }
            }

            // 终局：仅末帧带终局标志才记；全程无终局帧不出 FINALE 条目。
            val last = ordered.last()
            if (last.terminal) {
                keyframes.add(
                    Keyframe(
                        kind = KeyframeKind.FINALE,
                        turn = last.turn,
                        timestamp = last.timestamp,
                        targetId = null,
                        label = "终局",
                        description = "第 ${last.turn} 回合战役收场，回放时间轴终点",
                    ),
                )
            }

            return keyframes.sortedWith(
                compareBy({ it.timestamp }, { it.kind.ordinal }, { it.targetId ?: "" }, { it.description }),
            )
        }

        /**
         * 时点状态汇总：截至 [cursorIndex]（含）累计已发生事件、阵营最新摘要与城池归属；
         * -1 = 起点之前（空战线基线）。摘要只取已发生帧，不预读未到帧。
         */
        private fun buildState(
            frames: List<ReplayTurnFrame>,
            cursorIndex: Int,
            queryTimestamp: Long,
        ): ReplayState {
            val occurred = if (cursorIndex < 0) emptyList() else frames.subList(0, cursorIndex + 1)
            val latestBySide = linkedMapOf<String, ReplaySideSnapshot>()
            val holdings = linkedMapOf<String, String?>()

            for (frame in occurred) {
                for (side in frame.sides) {
                    latestBySide[side.sideId] = side
                }
                for (change in frame.cityChanges) {
                    holdings[change.cityId] = change.toSideId
                }
            }

            val summaries = latestBySide.values.map {
                SideStrengthSummary(
                    sideId = it.sideId,
                    sideName = it.sideName,
                    strength = it.strength,
                    supply = it.supply,
                )
            }.sortedBy { it.sideId }

            val keyframesUpTo = detectKeyframes(frames).filter { it.timestamp <= queryTimestamp }
            val cursorTurn = occurred.lastOrNull()?.turn

            return ReplayState(
                turn = cursorTurn,
                timestamp = queryTimestamp,
                occurredTurns = occurred.map { it.turn },
                sides = summaries,
                holdings = holdings.toMap(),
                keyframesUpTo = keyframesUpTo,
            )
        }
    }
}

/**
 * 回放时间轴纯函数顾问（归功能侧）：规则收口在 [BattleReplayTimelineContract.Contract]，
 * 本对象只做门面转发。写法口径同 [TurnAdvanceAdvisor]：全限定嵌套类型，不裸写、不 typealias 绕行。
 */
object BattleReplayTimelineAdvisor : BattleReplayTimelineContract {

    /** 建轴门面：委托 [BattleReplayTimelineContract.Contract.build]，纯函数无附加状态。 */
    fun build(
        frames: List<BattleReplayTimelineContract.ReplayTurnFrame>,
    ): BattleReplayTimelineContract.BattleReplayResult =
        BattleReplayTimelineContract.Contract.build(frames)

    /** 拖动定位门面：委托 [BattleReplayTimelineContract.Contract.locate]。 */
    fun locate(
        result: BattleReplayTimelineContract.BattleReplayResult,
        timestamp: Long,
    ): BattleReplayTimelineContract.ReplayLookup =
        BattleReplayTimelineContract.Contract.locate(result, timestamp)

    /** 跳转定位门面：委托 [BattleReplayTimelineContract.Contract.locateTurn]。 */
    fun locateTurn(
        result: BattleReplayTimelineContract.BattleReplayResult,
        turn: Int,
    ): BattleReplayTimelineContract.ReplayLookup =
        BattleReplayTimelineContract.Contract.locateTurn(result, turn)
}
