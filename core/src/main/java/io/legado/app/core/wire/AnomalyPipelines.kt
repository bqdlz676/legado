package io.legado.app.core.wire

import io.legado.app.core.anomaly.AnomalyDirector
import io.legado.app.core.anomaly.AnomalyLexiconContract
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiter
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract
import io.legado.app.core.anomaly.AnomalyWitnessJudge
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract

/**
 * 〔异象跨件网关〕把已入库的异象内核串成一条纯 JVM 裁决链：
 * W256 见证判定 → W253 演出编排 → W301 接线仲裁。
 *
 * 〔职责边界〕本件只做「上游 DTO 互搬 + 枚举本地副本映射 + 逐步故障收口」：
 * 不重算词表匹配（归 W251）、不重算天体坐标（归 `core/sky/PlanetEphemeris`，历表快照
 * 由装配层喂入）、不排关键帧（归 W253）、不画像素。坐标 / 可见性 / 星球状态快照全部
 * 作为入参传入，同输入同输出；不读时钟 / 网络 / 文件 / 随机。
 *
 * 〔故障口径〕沿用 [CorePipelines] 同一套 [StepOutcome] 收口：任一步异常转
 * [StepOutcome.Fault]，流水线不中断、不出 `null`；判定未成立 / 编排未就绪时下游步骤
 * 落故障留痕，不产出半成品接线计划。跨件适配函数全部独立公开、可单测，缝编号见各适配器。
 */
object AnomalyPipelines {

    /**
     * 异象链路入参：词表命中裁决 + 历表 / 可见性 / 星球状态三类上游快照 + 剧场与并发
     * 冲突快照。历表坐标与可见性由装配层从历表件 / 投影件取好后注入，网关不回查历表。
     */
    data class AnomalyChainInput(
        /** W251 词表唯一命中（命中 / 首选项；歧义待选由装配层先选定后再入链）。 */
        val matched: AnomalyLexiconContract.MatchedAnomaly,
        /** 见证判定天体历表快照（黄经黄纬 / 赤经赤纬 / 视运动方向 / 角距表）。 */
        val bodySnapshots: List<AnomalyWitnessJudgeContract.BodySnapshot>,
        /** 编排件天体坐标输入（与 [bodySnapshots] 同序，坐标口径归历表件）。 */
        val bodyInputs: List<AnomalyDirector.BodyInput>,
        /** 接线仲裁天体可见性快照（地平高度角 / 是否在视场）。 */
        val bodyVisibility: List<AnomalyPlanetWireArbiterContract.BodyVisibility>,
        /** 当前天空窗口（编排复位基线；须全部有限，口径归 W253 校验）。 */
        val window: AnomalyDirector.SkyWindow,
        /** 当前星球状态快照（LOD / 降级档 / 昼夜 / 可见层集 / 选中态 / 设备标记）。 */
        val planet: AnomalyPlanetWireArbiterContract.PlanetSnapshot,
        /** 时间轴剧场冲突快照；剧场在播天象演出时异象让队。 */
        val theater: AnomalyPlanetWireArbiterContract.TheaterSnapshot,
        /** 同刻其他成立 / 在播异象清单；顺序不参与排序，仲裁件走确定性比较器。 */
        val concurrent: List<AnomalyPlanetWireArbiterContract.ConcurrentAnomaly>,
        /** 日月黄经差（度）；交食判据参考，缺省 null。 */
        val sunMoonLongitudeDiffDeg: Double? = null,
        /** 观测点纬度（度）；缺省 null，见证件按数据不足留痕。 */
        val observerLatitudeDeg: Double? = null,
        /** 观测点经度（度）；缺省 null。 */
        val observerLongitudeDeg: Double? = null,
        /** 附加判据量（如 `fall-count`）；缺省空表。 */
        val extras: Map<String, Double> = emptyMap(),
        /** 书内时刻（毫秒，入参）；排队同档平手先到先得。 */
        val requestAtMs: Long,
        /** 当前演出进度（毫秒，入参）；中途打断回收按此定位收束段。 */
        val progressMs: Long,
        /** 低端机标记：触发编排降档阶梯第一级起裁。 */
        val lowEndDevice: Boolean,
        /** 帧预算连续超限：与低端机同阶梯裁层。 */
        val budgetOverrun: Boolean,
        /** 已有演出在播：编排件互斥拒绝，不许叠加第二条时间轴。 */
        val alreadyPlaying: Boolean,
        /** 演出前选中 id；复位快照原样带回，帧内不改写。 */
        val selectedId: String?,
        /** 自定义总时长（毫秒）；null 走档位默认；必须 >0。 */
        val overrideDurationMs: Long? = null,
    )

    /** 链路三步结论：见证 / 编排 / 接线各持一份封闭结论（正常结论或故障收口）。 */
    data class AnomalyChainOutcome(
        val judge: StepOutcome<AnomalyWitnessJudgeContract.WitnessResult>,
        val director: StepOutcome<AnomalyDirector.AnomalyDirectorResult>,
        val wire: StepOutcome<AnomalyPlanetWireArbiterContract.WireVerdict>,
    )

    /**
     * 跑异象链路：见证判定 → （成立才）编排 → （就绪才）接线仲裁。上游未成立 / 未就绪
     * 时下游不落半成品计划，只留故障结论；任一步异常防御性收口，不中断链路。
     */
    fun runChain(input: AnomalyChainInput): AnomalyChainOutcome {
        val judge = runStep(WireStep.WITNESS_JUDGE) {
            AnomalyWitnessJudge.judge(toWitnessRequest(input))
        }
        val established = (judge as? StepOutcome.Ok)?.value as?
            AnomalyWitnessJudgeContract.WitnessResult.Established

        val director = if (established != null) {
            runStep(WireStep.DIRECTOR_PLAN) {
                AnomalyDirector.build(toDirectorRequest(input, established))
            }
        } else {
            StepOutcome.Fault(
                WireStep.DIRECTOR_PLAN,
                "见证判定未成立或不可受理，未产出编排时间轴",
            )
        }
        val ready = (director as? StepOutcome.Ok)?.value as? AnomalyDirector.AnomalyDirectorResult.Ready

        val wire = if (ready != null && established != null) {
            runStep(WireStep.WIRE_ADJUDICATE) {
                AnomalyPlanetWireArbiter.adjudicate(
                    toWireRequest(input, established, ready.timeline),
                )
            }
        } else {
            StepOutcome.Fault(
                WireStep.WIRE_ADJUDICATE,
                "编排未就绪，未产出上星接线计划",
            )
        }
        return AnomalyChainOutcome(judge, director, wire)
    }

    // ─────────────────────────── 适配缝（独立可单测） ───────────────────────────

    /** 〔缝 A1〕词表命中 → 见证判定请求；类型名同词典内枚举逐项对齐，未知 kind 落 null 由判定件拒入。 */
    fun toWitnessRequest(input: AnomalyChainInput): AnomalyWitnessJudgeContract.WitnessRequest =
        AnomalyWitnessJudgeContract.WitnessRequest(
            kind = AnomalyWitnessJudgeContract.AnomalyKind.values()
                .firstOrNull { it.name == input.matched.type.name },
            bodies = input.bodySnapshots,
            sunMoonLongitudeDiffDeg = input.sunMoonLongitudeDiffDeg,
            observerLatitudeDeg = input.observerLatitudeDeg,
            observerLongitudeDeg = input.observerLongitudeDeg,
            extras = input.extras,
        )

    /** 〔缝 A2〕判定成立结论 → 编排请求；类型 / 档位按映射表搬运，坐标走装配层注入的历表快照。 */
    fun toDirectorRequest(
        input: AnomalyChainInput,
        established: AnomalyWitnessJudgeContract.WitnessResult.Established,
    ): AnomalyDirector.AnomalyRequest {
        val directorType = directorTypeOf(input.matched.type)
            ?: throw IllegalStateException(
                "异象类型未登记到编排枚举：${input.matched.type.name}",
            )
        return AnomalyDirector.AnomalyRequest(
            type = directorType,
            bodies = input.bodyInputs,
            tier = AnomalyDirector.PerformanceTier.valueOf(input.matched.tier.name),
            window = input.window,
            lowEndDevice = input.lowEndDevice,
            budgetOverrun = input.budgetOverrun,
            alreadyPlaying = input.alreadyPlaying,
            selectedId = input.selectedId,
            overrideDurationMs = input.overrideDurationMs,
        )
    }

    /** 〔缝 A3〕判定 + 编排时间轴 → 接线仲裁请求；摘要快照只搬三段时长与复位基线，不重排关键帧。 */
    fun toWireRequest(
        input: AnomalyChainInput,
        established: AnomalyWitnessJudgeContract.WitnessResult.Established,
        timeline: AnomalyDirector.AnomalyTimeline,
    ): AnomalyPlanetWireArbiterContract.WireRequest =
        AnomalyPlanetWireArbiterContract.WireRequest(
            anomalyId = input.matched.type.name,
            fate = toFate(established),
            strength = AnomalyPlanetWireArbiterContract.Strength.valueOf(established.strength.name),
            tier = AnomalyPlanetWireArbiterContract.ShowTier.valueOf(input.matched.tier.name),
            bodies = input.bodyVisibility,
            planet = input.planet,
            choreography = toChoreographySnapshot(timeline),
            theater = input.theater,
            concurrent = input.concurrent,
            requestAtMs = input.requestAtMs,
            progressMs = input.progressMs,
        )

    /** 〔缝 A4〕编排时间轴 → 仲裁件编排摘要快照；档位 / 时长 / 复位基线逐字段透传。 */
    fun toChoreographySnapshot(
        timeline: AnomalyDirector.AnomalyTimeline,
    ): AnomalyPlanetWireArbiterContract.ChoreographySnapshot =
        AnomalyPlanetWireArbiterContract.ChoreographySnapshot(
            tier = AnomalyPlanetWireArbiterContract.ShowTier.valueOf(timeline.tier.name),
            openingMs = timeline.openingMs,
            climaxMs = timeline.climaxMs,
            closingMs = timeline.closingMs,
            totalMs = timeline.totalDurationMs,
            reset = toWireReset(timeline.reset),
        )

    /** 〔缝 A5〕编排复位快照 → 仲裁件复位基线快照；六字段逐字段对齐，结束 / 打断原样复原。 */
    fun toWireReset(
        reset: AnomalyDirector.AnomalyResetSnapshot,
    ): AnomalyPlanetWireArbiterContract.WireResetSnapshot =
        AnomalyPlanetWireArbiterContract.WireResetSnapshot(
            selectedId = reset.selectedId,
            centerRaDeg = reset.centerRaDeg,
            centerDecDeg = reset.centerDecDeg,
            fovDeg = reset.fovDeg,
            skyBlend = reset.skyBlend,
            magLimit = reset.magLimit,
        )

    /** 〔缝 A6〕见证结论四态 → 仲裁件命运枚举；非成立态由仲裁件闸门拒绝，映射不合并。 */
    fun toFate(result: AnomalyWitnessJudgeContract.WitnessResult):
        AnomalyPlanetWireArbiterContract.JudgeFate = when (result) {
        is AnomalyWitnessJudgeContract.WitnessResult.Established ->
            AnomalyPlanetWireArbiterContract.JudgeFate.ESTABLISHED
        is AnomalyWitnessJudgeContract.WitnessResult.Refuted ->
            AnomalyPlanetWireArbiterContract.JudgeFate.REFUTED
        is AnomalyWitnessJudgeContract.WitnessResult.Insufficient ->
            AnomalyPlanetWireArbiterContract.JudgeFate.INSUFFICIENT
        is AnomalyWitnessJudgeContract.WitnessResult.Rejected ->
            AnomalyPlanetWireArbiterContract.JudgeFate.REJECTED
    }

    /**
     * 〔缝 A7〕词表类型 → 编排枚举显式映射表；两侧枚举名不同源（词表按天文义、编排按
     * 古名目），禁按名直转。未登记返回 null，编排请求落故障留痕，不静默择一。
     */
    fun directorTypeOf(
        lexiconType: AnomalyLexiconContract.AnomalyType,
    ): AnomalyDirector.AnomalyType? = when (lexiconType) {
        AnomalyLexiconContract.AnomalyType.MARS_RETROGRADE_COR ->
            AnomalyDirector.AnomalyType.YINGHUO_SHOUXIN
        AnomalyLexiconContract.AnomalyType.COMET_BEIDOU ->
            AnomalyDirector.AnomalyType.HUIBEI_RUDOU
        AnomalyLexiconContract.AnomalyType.SOLAR_ECLIPSE ->
            AnomalyDirector.AnomalyType.RISHI
        AnomalyLexiconContract.AnomalyType.LUNAR_ECLIPSE ->
            AnomalyDirector.AnomalyType.YUESHI
        AnomalyLexiconContract.AnomalyType.FIVE_PLANETS_ALIGN ->
            AnomalyDirector.AnomalyType.WUXING_LIANZHU
        AnomalyLexiconContract.AnomalyType.GUEST_STAR ->
            AnomalyDirector.AnomalyType.KEXING
        AnomalyLexiconContract.AnomalyType.VENUS_DAYLIGHT ->
            AnomalyDirector.AnomalyType.TAIBAI_ZHOUJIAN
        AnomalyLexiconContract.AnomalyType.SKY_DOG ->
            AnomalyDirector.AnomalyType.TIANGOU
        AnomalyLexiconContract.AnomalyType.STAR_FALL ->
            AnomalyDirector.AnomalyType.XINGYUN
        AnomalyLexiconContract.AnomalyType.AUSPICIOUS_STAR ->
            AnomalyDirector.AnomalyType.JINGXING
    }

    /** 单步执行包装：与 [CorePipelines] 同口径，`try/catch` 兜底任何 [Throwable]。 */
    private inline fun <T> runStep(step: WireStep, block: () -> T): StepOutcome<T> =
        try {
            StepOutcome.Ok(block())
        } catch (t: Throwable) {
            StepOutcome.Fault(step, t.message ?: t.javaClass.simpleName)
        }
}
