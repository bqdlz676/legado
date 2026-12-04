package io.legado.app.core.anomaly

import io.legado.app.core.layers.ArbiterLod
import io.legado.app.core.layers.PlanetLayerId
import io.legado.app.core.perf.SkyDegradeLadder
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.WireRequest
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.WireVerdict

/**
 * 地球引擎柱收口件 · 天象异象「接线星球」裁决内核（纯 JVM 纯函数，零平台依赖）。
 *
 * ## 职责边界（只做接线裁决，不重做判定、不画像素）
 *
 * 判定 / 词表 / 史源 / 演出编排四件已落：本件只吃入四类上游产物与当前星球状态，裁决
 * 「这条成立的异象能不能挂上星空、挂在哪一层、按什么顺序叠、演多久三段怎么切、
 * 与既有选中态 / 时间轴剧场谁优先、演完或中途打断怎么回收」。本件：
 * - 不重算异象是否成立（归 [AnomalyWitnessJudge]）、不重排演出关键帧（归 [AnomalyDirector]）；
 * - 不画像素、不绑 Android / Compose / 图形栈；不读系统时钟 / 网络 / 文件 / 随机；
 *   书内时刻与演出进度全部作为入参，同输入同输出，结论唯一。
 *
 * ## 规格回源
 *
 * - 域约束：MAP × SKY 合法、GUOXUE × SKY 非法（切片-27:540、:542；冲突 13，:199）；
 *   异象演出只发生在地图模式相机推远的星空态，天相内不叠加国学图元（切片-27:268）。
 * - 跨态约束：结束后选中态与视角逐字段复原，关闭前后相机与选中 id 逐位相等
 *   （切片-26:124，规格:217 / 规格:322）；低帧率降层不改布局与选中态（切片-26:142，规格:300）。
 * - 层序唯一事实源在 [PlanetLayerId]：异象特效挂最顶壳层 `SKY_ATMOSPHERE`（zOrder 11，
 *   SCREEN 提亮），壳内子层序由本件固定，与入参遍历序无关。
 * - 三段节奏 P8「起手—过程—收束」：OPENING / CLIMAX / CLOSING 齐全；降级时保收束、
 *   砍过程（极盛段压到下限），天体高亮与镜头主体保留（切片-26:119 八态第 5 条，规格:212）。
 *
 * ## 密封边界
 *
 * 不可上星逐条给原因：白昼压星 / 降级档不支持 / 主体层被隐藏 / 视点不在可见半球；
 * 另有判定未成立、编排未就绪、入参非法三类硬闸门。禁 null 兜底、禁裸抛、禁空白态；
 * 双异象并发只出两条确定规则：天区重叠串行排队，天区不重叠同壳叠加；剧场在播天象
 * 演出时异象一律让队。
 */
interface AnomalyPlanetWireArbiterContract {

    // ── 枚举（稳定 wire 名；与上游件同语义，本地副本避免在飞期绑死） ──

    /** 判定成立结论快照；对齐 `AnomalyWitnessJudgeContract.WitnessResult` 四态。 */
    enum class JudgeFate { ESTABLISHED, REFUTED, INSUFFICIENT, REJECTED }

    /** 强度三档；对齐 `AnomalyWitnessJudge.Strength` 本地副本。 */
    enum class Strength { MARKED, COMMON, MARGINAL }

    /** 演出档；对齐 `AnomalyLexiconContract.ShowTier` / `AnomalyDirector.PerformanceTier`。 */
    enum class ShowTier { LIGHT, MEDIUM, HEAVY }

    /** 昼夜阶段；对齐 `SkyAtmosphereCoupler.DayPhase` 本地副本。 */
    enum class DayPhase { DAY, CIVIL_TWILIGHT, NAUTICAL_TWILIGHT, ASTRONOMICAL_TWILIGHT, NIGHT }

    /** 星空可见层角色；对齐 `SkyAtmosphereCoupler.SkyLayerRole` 本地副本。 */
    enum class LayerRole {
        STAR_POINTS, MILKY_WAY, ZODIAC_LINE,
        CONSTELLATION_LINES, DUST_PARTICLES, METEOR_SHOWER,
    }

    /** 三段节奏；对齐 `AnomalyDirector.Segment`（P8 起手—过程—收束）。 */
    enum class StageSegment { OPENING, CLIMAX, CLOSING }

    /** 不可上星原因；每条对应一条独立校验分支，不合并、不静默择一。 */
    enum class RejectReason {
        /** 判定未成立：裁决结论不是 Established（Refuted / Insufficient / Rejected）。 */
        NOT_ESTABLISHED,
        /** 编排未就绪：Director 未产出 Ready 时间轴。 */
        DIRECTOR_NOT_READY,
        /** 白昼压星：昼间 / 极昼压制，星空整体不可见。 */
        DAY_SUPPRESSED,
        /** 降级档不支持：远距 LOD0 或最严阶梯档 + 预算超限，不承接新异象叠加。 */
        DEGRADED_UNSUPPORTED,
        /** 主体层被隐藏：星空实体星层不在当前可见层集。 */
        LAYER_HIDDEN,
        /** 视点不在可见半球：涉及天体全部低于地平或不在视场内。 */
        VIEWPOINT_NOT_VISIBLE,
        /** 入参非法：标识空白 / 时刻为负 / 天体为空 / 高度角非有限。 */
        INVALID_INPUT,
    }

    /** 双异象并发规则：串行排队（互斥第二条时间轴）/ 同壳叠加。 */
    enum class ConcurrencyRule { SEQUENTIAL_QUEUE, SUPERPOSE }

    /** 回收触发时机；自然结束 / 拖时间轴 / 切书 / 其余中途打断。 */
    enum class RecoveryTrigger { ON_FINISH, ON_DRAG_TIMELINE, ON_BOOK_SWITCH, ON_INTERRUPT }

    /** 回收动作；逐字段复位基线，高亮 / 脉冲 / 特效层摘除，队列与已演出登记按时机处置。 */
    enum class RecoveryAction {
        RESTORE_SELECTED_ID,
        RESTORE_CAMERA,
        RESTORE_SKY_BLEND,
        RESTORE_MAG_LIMIT,
        CLEAR_HIGHLIGHT,
        CLEAR_PULSE,
        DETACH_EFFECT_LAYER,
        DISCARD_QUEUE,
        REGISTER_PERFORMED,
    }

    /** 星空壳层内子叠放次序（自下而上）；[stackIndex] 固定，不随入参遍历序漂移。 */
    enum class AnomalySubLayer(val stackIndex: Int) {
        HIGHLIGHT_TARGETS(0), // 主体天体高亮填充，贴星点层之上
        PULSE_RING(1),        // 呼吸脉冲环（周期对齐 PULSE_PERIOD_MS）
        EFFECT_TRAIL(2),      // 彗尾 / 流星迹 / 辉光等弥散特效
        LABEL_TAG(3),         // 异象文案注记，恒在子层最顶
    }

    // ── 入参 DTO（自定义不可变快照；不 import 在飞件） ──

    /** 单体可见性快照：地平高度角由上游坐标解算直给，本件不重算天体位置。 */
    data class BodyVisibility(
        val id: String,
        val altitudeDeg: Double,
        val inFieldOfView: Boolean,
    )

    /** 复位基线快照；字段对齐 `AnomalyDirector.AnomalyResetSnapshot`，结束 / 打断逐字段复原。 */
    data class WireResetSnapshot(
        val selectedId: String?,
        val centerRaDeg: Double,
        val centerDecDeg: Double,
        val fovDeg: Double,
        val skyBlend: Float,
        val magLimit: Float,
    )

    /** 编排摘要快照；取自 Director Ready 时间轴的三段时长与复位基线，本件不重排关键帧。 */
    data class ChoreographySnapshot(
        val tier: ShowTier,
        val openingMs: Long,
        val climaxMs: Long,
        val closingMs: Long,
        val totalMs: Long,
        val reset: WireResetSnapshot,
    )

    /**
     * 星球当前状态快照（不可变）：LOD 档 / 降级档 / 昼夜月相耦合 / 可见层集 / 选中要素 / 设备标记。
     * [moonlightDimMag] 为月相压暗星等量（耦合件产物）；只留痕 advisory，不单独作拒入闸门——
     * 压暗深度归 [SkyAtmosphereCoupler]，本件只判能不能上星。
     */
    data class PlanetSnapshot(
        val lod: ArbiterLod,
        val ladder: SkyDegradeLadder.SkyLevel?,
        val suppressedByDay: Boolean,
        val dayPhase: DayPhase,
        val moonlightDimMag: Double = 0.0,
        val visibleRoles: Set<LayerRole>,
        val selectedId: String?,
        val lowEndDevice: Boolean,
        val budgetOverrun: Boolean,
    )

    /** 时间轴剧场冲突快照；剧场正在播天象演出时，异象让队不抢占。 */
    data class TheaterSnapshot(
        val theaterActive: Boolean,
        val activeSkyPerformance: Boolean,
    )

    /** 同刻已成立 / 在播的另一异象；排队与叠加规则按此清单裁决。 */
    data class ConcurrentAnomaly(
        val anomalyId: String,
        val tier: ShowTier,
        val active: Boolean,
        val bodyIds: Set<String>,
        val requestAtMs: Long,
    )

    /**
     * 接线请求（不可变）。
     *
     * @param anomalyId 异象稳定标识；队列入队与平手兜底按此字典序
     * @param fate 判定成立结论；非 ESTABLISHED 直接闸门拒绝
     * @param strength 强度档；未成立时可为 null
     * @param tier 演出档；排队先重后轻的排序依据
     * @param bodies 涉及天体可见性清单；至少 1 条且高度角有限
     * @param planet 当前星球状态快照
     * @param choreography Director 编排摘要；null 即编排未就绪
     * @param theater 时间轴剧场冲突快照
     * @param concurrent 同刻其他成立异象清单；顺序不参与排序，排序只走确定性比较器
     * @param requestAtMs 书内时刻（毫秒，入参）；排队同档平手先到先得
     * @param progressMs 当前演出进度（毫秒，入参）；中途打断回收按此定位收束段
     */
    data class WireRequest(
        val anomalyId: String,
        val fate: JudgeFate,
        val strength: Strength?,
        val tier: ShowTier,
        val bodies: List<BodyVisibility>,
        val planet: PlanetSnapshot,
        val choreography: ChoreographySnapshot?,
        val theater: TheaterSnapshot,
        val concurrent: List<ConcurrentAnomaly>,
        val requestAtMs: Long,
        val progressMs: Long,
    )

    // ── 出参 DTO ──

    /** 三段演出计划；降级保收束砍过程：极盛段压到下限，起手与收束原样保留。 */
    data class StagePlan(
        val openingMs: Long,
        val climaxMs: Long,
        val closingMs: Long,
        val totalMs: Long,
        val climaxTrimmed: Boolean,
        val retained: List<StageSegment>,
        val trimmedReason: String?,
    )

    /** 优先级裁决：剧场是否优先占用、既有选中态是否原样保留不改写。 */
    data class PriorityResolution(
        val theaterHeld: Boolean,
        val selectionPreserved: Boolean,
        val note: String,
    )

    /** 回收计划：按触发时机分列动作清单，动作顺序即执行顺序；复位基线逐字段带回。 */
    data class RecoveryPlan(
        val finish: List<RecoveryAction>,
        val onDragTimeline: List<RecoveryAction>,
        val onBookSwitch: List<RecoveryAction>,
        val reset: WireResetSnapshot,
    )

    /** 上星接线计划：层归属 + 子层序 + 三段计划 + 优先级 + 回收 + 并发规则。 */
    data class WirePlan(
        val anomalyId: String,
        val hostLayer: PlanetLayerId,
        val subLayerOrder: List<AnomalySubLayer>,
        val stage: StagePlan,
        val priority: PriorityResolution,
        val recovery: RecoveryPlan,
        val concurrency: ConcurrencyRule?,
        val notes: List<String>,
    )

    /** 排队位置：规则 + 名次（0 起）+ 排在队首的标识清单 + 理由键。 */
    data class QueuePosition(
        val rule: ConcurrencyRule,
        val rank: Int,
        val ahead: List<String>,
        val reasonKeys: List<String>,
    )

    /** 裁决密封结论：可上星 / 排队待演 / 拒入；互斥，禁 `null` 兜底、禁静默降级。 */
    sealed interface WireVerdict {
        /** 可上星：[plan] 为完整接线计划。 */
        data class Admitted(val plan: WirePlan) : WireVerdict

        /** 排队待演：剧场占用或与在播异象互斥；[queue] 给确定名次与队首清单。 */
        data class Queued(val queue: QueuePosition, val reason: String) : WireVerdict

        /** 拒入：[reason] 分类原因 + [detail] 明细，不产出半成品接线计划。 */
        data class Rejected(val reason: RejectReason, val detail: String) : WireVerdict
    }

    /** 规则、阈值与理由键集中处（纯函数；阈值单一来源，供单测逐例核对）。 */
    object Contract {

        // ── 常量（规格锚定 / 兜底理由见报告「接线参数表」） ──

        /** 地平高度角下限（度）：≥0 方在可见半球；通用地平定义，兜底取 0°。 */
        const val HORIZON_FLOOR_DEG: Double = 0.0

        /**
         * 降级后极盛段下限（毫秒，兜底）：规格未给异象降级时长；取一脉冲呼吸周期的
         * 三分之一（PULSE_PERIOD_MS=1200ms，切片-26:70），保证过程段仍可分辨、收束段不被压。
         */
        const val MIN_TRIMMED_CLIMAX_MS: Long = 400L

        /** 主体层角色：异象高亮依附的实体星层；被隐藏即拒入。 */
        val SUBJECT_ROLE: LayerRole = LayerRole.STAR_POINTS

        /** 降级砍过程的阶梯起点：L2 关尘粒及更严档（SkyDegradeLadder 档序 0..4）。 */
        const val TRIM_CLIMAX_FROM_LADDER: Int = 2

        // ── 理由键 / 排序键（单测逐字断言） ──

        const val REASON_THEATER_HELD: String = "theater-sky-held"
        const val REASON_OVERLAP_QUEUE: String = "overlap-sequential"
        const val REASON_TIER_HEAVY_FIRST: String = "tier-heavy-first"
        const val REASON_ARRIVAL_ORDER: String = "arrival-order"
        const val REASON_SUPERPOSE_DISJOINT: String = "superpose-disjoint"
        const val REASON_ID_TIEBREAK: String = "id-lexicographic"

        /** 档权重：先重后轻；数值只服务排序，不产绘制分量。 */
        private fun tierRank(tier: ShowTier): Int = when (tier) {
            ShowTier.LIGHT -> 1
            ShowTier.MEDIUM -> 2
            ShowTier.HEAVY -> 3
        }

        /**
         * 裁决入口：纯函数、确定性；校验顺序固定——入参合法 → 判定成立 → 编排就绪 →
         * 白昼压制 → 可见半球 → 主体层可见 → 降级档门槛 → 剧场 / 并发冲突。任一闸门
         * 不过即落 [WireVerdict.Rejected]；冲突落 [WireVerdict.Queued]；全过出 [WirePlan]。
         */
        fun adjudicate(request: WireRequest): WireVerdict {
            validate(request)?.let { return it }

            if (request.fate != JudgeFate.ESTABLISHED) {
                return WireVerdict.Rejected(
                    RejectReason.NOT_ESTABLISHED,
                    "判定结论非成立（${request.fate}）：能否上星只以 AnomalyWitnessJudge 的 Established 为唯一来源",
                )
            }
            val choreography = request.choreography ?: return WireVerdict.Rejected(
                RejectReason.DIRECTOR_NOT_READY,
                "演出编排未就绪：Director 未产出 Ready 时间轴，无上星可挂的三段计划",
            )

            val planet = request.planet
            if (planet.suppressedByDay || planet.dayPhase == DayPhase.DAY) {
                return WireVerdict.Rejected(
                    RejectReason.DAY_SUPPRESSED,
                    "白昼 / 极昼压星：dayPhase=${planet.dayPhase}，suppressedByDay=${planet.suppressedByDay}，星空层整体待天光落后再评估",
                )
            }
            if (!visibleInHemisphere(request.bodies)) {
                return WireVerdict.Rejected(
                    RejectReason.VIEWPOINT_NOT_VISIBLE,
                    "视点不在可见半球：涉及天体全部低于地平 ${HORIZON_FLOOR_DEG}° 或不在当前视场内",
                )
            }
            if (SUBJECT_ROLE !in planet.visibleRoles) {
                return WireVerdict.Rejected(
                    RejectReason.LAYER_HIDDEN,
                    "主体层 ${SUBJECT_ROLE} 被隐藏：当前可见层集不含实体星层，异象高亮无依附面",
                )
            }
            if (unsupportedByDegrade(planet)) {
                return WireVerdict.Rejected(
                    RejectReason.DEGRADED_UNSUPPORTED,
                    "降级档不承接新异象叠加：lod=${planet.lod}，ladder=${planet.ladder?.stepLabel ?: "无"}，budgetOverrun=${planet.budgetOverrun}",
                )
            }

            // 剧场占用优先：时间轴剧场正在播天象演出，异象让队，不抢第二条时间轴。
            if (request.theater.activeSkyPerformance) {
                val ahead = listOf("theater:sky-performance")
                return WireVerdict.Queued(
                    QueuePosition(
                        rule = ConcurrencyRule.SEQUENTIAL_QUEUE,
                        rank = 0,
                        ahead = ahead,
                        reasonKeys = listOf(REASON_THEATER_HELD),
                    ),
                    "剧场天象演出在播：本异象排队待演，剧场结束后再评估上星",
                )
            }

            // 双异象并发：与在播异象天区重叠 → 串行排队；不重叠 → 同壳叠加。
            val active = request.concurrent.filter { it.active }
            val overlap = active.firstOrNull { it.bodyIds.intersect(bodyIds(request)).isNotEmpty() }
            if (overlap != null) {
                val ahead = queueAhead(request, active)
                return WireVerdict.Queued(
                    QueuePosition(
                        rule = ConcurrencyRule.SEQUENTIAL_QUEUE,
                        rank = ahead.size,
                        ahead = ahead,
                        reasonKeys = listOf(REASON_OVERLAP_QUEUE, REASON_TIER_HEAVY_FIRST, REASON_ARRIVAL_ORDER),
                    ),
                    "与在播异象「${overlap.anomalyId}」天区重叠：互斥串行排队，不叠加第二条时间轴",
                )
            }

            val superpose = active.isNotEmpty()
            val notes = buildList {
                if (superpose) add("天区不重叠：与 ${active.joinToString { it.anomalyId }} 同壳叠加，子层按登记序排开")
                if (choreography.tier != request.tier) add("编排档与请求档不一致：以编排摘要为准")
            }

            val stage = resolveStage(planet, choreography)
            val priority = PriorityResolution(
                theaterHeld = false,
                selectionPreserved = true,
                note = "既有选中要素 ${planet.selectedId ?: "无"} 原样冻结：演出只挂星空壳层脉冲高亮，不改写选中态，结束逐字段复原",
            )
            val recovery = resolveRecovery(choreography.reset)

            return WireVerdict.Admitted(
                WirePlan(
                    anomalyId = request.anomalyId,
                    hostLayer = PlanetLayerId.SKY_ATMOSPHERE,
                    subLayerOrder = AnomalySubLayer.entries.sortedBy { it.stackIndex },
                    stage = stage,
                    priority = priority,
                    recovery = recovery,
                    concurrency = if (superpose) ConcurrencyRule.SUPERPOSE else null,
                    notes = notes,
                ),
            )
        }

        // ── 闸门 ──

        /** 入口硬校验：返回 null 表示通过；否则落 [RejectReason.INVALID_INPUT]。 */
        private fun validate(request: WireRequest): WireVerdict.Rejected? {
            if (request.anomalyId.isBlank()) {
                return WireVerdict.Rejected(RejectReason.INVALID_INPUT, "异象标识空白：无法登记队列与复位基线")
            }
            if (request.requestAtMs < 0L) {
                return WireVerdict.Rejected(RejectReason.INVALID_INPUT, "书内时刻为负（${request.requestAtMs}ms）：时间轴不可定位")
            }
            if (request.progressMs < 0L) {
                return WireVerdict.Rejected(RejectReason.INVALID_INPUT, "演出进度为负（${request.progressMs}ms）：打断回收段无法定位")
            }
            if (request.bodies.isEmpty()) {
                return WireVerdict.Rejected(RejectReason.INVALID_INPUT, "天体清单为空：无主体可挂星空")
            }
            val bad = request.bodies.firstOrNull { !it.altitudeDeg.isFinite() }
            if (bad != null) {
                return WireVerdict.Rejected(
                    RejectReason.INVALID_INPUT,
                    "天体 ${bad.id} 高度角非有限值：${bad.altitudeDeg}",
                )
            }
            if (!request.planet.moonlightDimMag.isFinite()) {
                return WireVerdict.Rejected(
                    RejectReason.INVALID_INPUT,
                    "月相压暗量非有限值：${request.planet.moonlightDimMag}",
                )
            }
            val choreography = request.choreography
            if (choreography != null) {
                if (choreography.openingMs < 0L || choreography.closingMs <= 0L || choreography.totalMs <= 0L) {
                    return WireVerdict.Rejected(
                        RejectReason.INVALID_INPUT,
                        "编排时长非法：opening=${choreography.openingMs}ms，closing=${choreography.closingMs}ms，total=${choreography.totalMs}ms",
                    )
                }
            }
            return null
        }

        /** 可见半球：至少一个主体高度角 ≥ 地平且落在视场内；全落地平下即视点不可见。 */
        private fun visibleInHemisphere(bodies: List<BodyVisibility>): Boolean =
            bodies.any { it.altitudeDeg >= HORIZON_FLOOR_DEG && it.inFieldOfView }

        /** 降级门槛：远距 LOD0 不接新叠加；最严档 L4 且预算超限不接新演出（已在播不打断）。 */
        private fun unsupportedByDegrade(planet: PlanetSnapshot): Boolean {
            if (planet.lod == ArbiterLod.LOD0) return true
            val ladder = planet.ladder
            return ladder == SkyDegradeLadder.SkyLevel.L4_GALAXY_OFF && planet.budgetOverrun
        }

        /** 是否进入降级保收束：低端机 / 预算超限 / 阶梯 L2 及更严。 */
        private fun downgradeTrimmed(planet: PlanetSnapshot): Boolean =
            planet.lowEndDevice || planet.budgetOverrun ||
                (planet.ladder != null && planet.ladder!!.ordinal >= TRIM_CLIMAX_FROM_LADDER)

        // ── 三段计划 ──

        /** 三段求解：未降级原样透传 Director 时长；降级砍过程（极盛段压下限），收束完整保留。 */
        private fun resolveStage(planet: PlanetSnapshot, choreography: ChoreographySnapshot): StagePlan {
            if (!downgradeTrimmed(planet)) {
                return StagePlan(
                    openingMs = choreography.openingMs,
                    climaxMs = choreography.climaxMs,
                    closingMs = choreography.closingMs,
                    totalMs = choreography.totalMs,
                    climaxTrimmed = false,
                    retained = StageSegment.entries.toList(),
                    trimmedReason = null,
                )
            }
            val trimmedClimax = MIN_TRIMMED_CLIMAX_MS
            val total = choreography.openingMs + trimmedClimax + choreography.closingMs
            return StagePlan(
                openingMs = choreography.openingMs,
                climaxMs = trimmedClimax,
                closingMs = choreography.closingMs,
                totalMs = total,
                climaxTrimmed = true,
                retained = listOf(StageSegment.OPENING, StageSegment.CLOSING),
                trimmedReason = "降级保收束砍过程：极盛段压至 ${MIN_TRIMMED_CLIMAX_MS}ms，起手过渡与收束段原样保留，天体高亮主体不砍",
            )
        }

        // ── 回收 ──

        /** 回收计划：自然结束复位四基线 + 清高亮脉冲 + 摘特效层；拖时间轴加登记已演出；切书清队列。 */
        private fun resolveRecovery(reset: WireResetSnapshot): RecoveryPlan {
            val baseline = listOf(
                RecoveryAction.RESTORE_SELECTED_ID,
                RecoveryAction.RESTORE_CAMERA,
                RecoveryAction.RESTORE_SKY_BLEND,
                RecoveryAction.RESTORE_MAG_LIMIT,
                RecoveryAction.CLEAR_HIGHLIGHT,
                RecoveryAction.CLEAR_PULSE,
                RecoveryAction.DETACH_EFFECT_LAYER,
            )
            return RecoveryPlan(
                finish = baseline,
                onDragTimeline = baseline + RecoveryAction.REGISTER_PERFORMED,
                onBookSwitch = listOf(
                    RecoveryAction.RESTORE_SELECTED_ID,
                    RecoveryAction.RESTORE_CAMERA,
                    RecoveryAction.RESTORE_SKY_BLEND,
                    RecoveryAction.RESTORE_MAG_LIMIT,
                    RecoveryAction.DETACH_EFFECT_LAYER,
                    RecoveryAction.DISCARD_QUEUE,
                ),
                reset = reset,
            )
        }

        // ── 并发排序 ──

        /** 请求主体 id 集；去重保序。 */
        private fun bodyIds(request: WireRequest): Set<String> =
            request.bodies.map { it.id }.toSet()

        /** 排队队首清单：先重后轻，同档先到先得，平手按 id 字典序；只含确定性序在前的在播项。 */
        private fun queueAhead(request: WireRequest, active: List<ConcurrentAnomaly>): List<String> {
            val order = active.sortedWith(
                compareByDescending<ConcurrentAnomaly> { tierRank(it.tier) }
                    .thenBy { it.requestAtMs }
                    .thenBy { it.anomalyId },
            )
            val mine = tierRank(request.tier)
            return order.filter {
                tierRank(it.tier) > mine ||
                    (tierRank(it.tier) == mine &&
                        (it.requestAtMs < request.requestAtMs ||
                            (it.requestAtMs == request.requestAtMs && it.anomalyId < request.anomalyId)))
            }.map { it.anomalyId }
        }
    }
}

/** 接线裁决门面（归功能侧）：规则收口在 [AnomalyPlanetWireArbiterContract.Contract]，本对象只做转发，纯函数无附加状态。 */
object AnomalyPlanetWireArbiter : AnomalyPlanetWireArbiterContract {

    /** 裁决门面：委托 [AnomalyPlanetWireArbiterContract.Contract.adjudicate]。 */
    fun adjudicate(
        request: AnomalyPlanetWireArbiterContract.WireRequest,
    ): AnomalyPlanetWireArbiterContract.WireVerdict =
        AnomalyPlanetWireArbiterContract.Contract.adjudicate(request)
}
