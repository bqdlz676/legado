package io.legado.app.core.anomaly

import kotlin.math.max

/**
 * 天文学异象「演出编排（时间轴关键帧）与结束复位」纯 JVM 内核件（W253）。
 *
 * 归属理由：本件只做「异象类型 + 历表天体坐标 + 天空窗口 + 性能档 → 一条可逐帧播出的
 * 时间轴」编排：有序关键帧（相对时刻、skyBlend、magLimit、镜头中心与 fov、高亮 / 脉冲
 * 目标、文案键、粒子层开关）+ 起兴 / 极盛 / 收束三段边界 + 总时长 + 快进倍率 + 结束复位
 * 快照 + 降档裁层留痕。本件不绘制、不读时钟 / 网络 / 文件、不绑界面框架与图形栈；坐标
 * 换算（赤道→地平）由已存档的 `core/sky/CelestialCoordinateSolver.kt` 完成，本件不重算。
 *
 * 节奏口径（样板 P8「起手—过程—收束」+ 切片-26 八态表）：三段齐全；按下脉冲 60ms 放大
 * [PRESS_ZOOM_MS] × [PRESS_ZOOM_SCALE]，呼吸周期 [PULSE_PERIOD_MS]；天外↔地上相机
 * 飞行基准 [VIEW_SWITCH_MS]；任一关键帧不改布局、不改选中 id——选中 id 只在演出结束时按
 * [AnomalyResetSnapshot] 逐字段复原（切片-26 §四跨态约束：关闭前后相机与选中 id 逐位相等）。
 * 域约束（切片-27 冲突 13）：国学模式 × 天相非法，异象演出只发生在地图模式相机推远的星空态。
 *
 * 边界口径（禁 null 兜底、禁裸抛，非法输入落 sealed [AnomalyDirectorResult.Rejected]）：
 * 已有演出在播（含同一异象重复点击）走互斥拒绝态；天体坐标缺失、档外窗口、屏宽高为 0、
 * 快照字段非有限、时长入参为 0 各自独立分支；低帧率 / 低端机按「流星 → 尘粒 → magLimit
 * 降到 9 → 银河」阶梯裁层，保留天体高亮与镜头推移主体，裁掉的层逐条留痕不静默。
 *
 * 确定性：同输入两次编排逐帧相等；不内置中文展示句，只出文案键（`anomaly.<type>.<段>`）。
 * 接线期只需把 `AnomalyLexicon` 的类型 / 天体 id / 演出档与 `PlanetEphemeris` 的
 * 黄经黄纬 / 赤经赤纬搬进本件两个入参 DTO；本件不 import 上述在飞件，避免在飞期绑死。
 */
object AnomalyDirector {

    // ── 规格锚定常量（值与出处见报告「演出参数表」；兜底值在同处说明理由） ──

    /** 天外↔地上相机飞行基准 800ms（切片-26 §2.2 第 4 条，规格:348）。 */
    const val VIEW_SWITCH_MS: Long = 800L

    /** 脉冲呼吸周期 1200ms，与 `MARKER_PULSE_PERIOD_MS` 同值（切片-26 §2.2 第 10 条，规格:354）。 */
    const val PULSE_PERIOD_MS: Long = 1200L

    /** 按下放大时长 60ms（切片-26 §四 八态表第 3 条，规格:210）。 */
    const val PRESS_ZOOM_MS: Long = 60L

    /** 按下放大倍率 1.6×（切片-26 §四 八态表第 3 条，规格:210）。 */
    const val PRESS_ZOOM_SCALE: Double = 1.6

    /** 星等深度上限 11.5（切片-26 §2.2 第 5 条，规格:349，写死不许改）。 */
    const val MAG_DEPTH_LIMIT: Float = 11.5f

    /** 实体星与密度层分界 6.5（切片-26 §2.2 第 6 条，规格:350）。 */
    const val MAG_BRIGHT_ENTITY: Float = 6.5f

    /** 降档第三级 magLimit 封顶 9（切片-26 §六 第 4 条，规格:300）。 */
    const val MAG_DEGRADED_LIMIT: Float = 9.0f

    /** fov 推近下限（兜底：再窄贴脸畸变；规格未给异象演出 fov 下限，取地面观 60 的 1/6）。 */
    private const val FOV_FLOOR_DEG: Double = 10.0

    /** fov 合法上界：180 度为天球半周，等于或超出无可见视场（切片-26 §2.2 第 12 条）。 */
    private const val FOV_MAX_DEG: Double = 180.0

    // ── 枚举 ──

    /** 异象类型；[textKeyPrefix] 拼段后缀出文案键，本件不内置展示句。 */
    enum class AnomalyType(val textKeyPrefix: String) {
        YINGHUO_SHOUXIN("anomaly.yinghuo_shouxin"), // 荧惑守心（火星留守心宿）
        HUIBEI_RUDOU("anomaly.huibei_rudou"),       // 彗孛入斗（彗星扫过斗宿）
        RISHI("anomaly.rishi"),                      // 日食
        YUESHI("anomaly.yueshi"),                    // 月食
        WUXING_LIANZHU("anomaly.wuxing_lianzhu"),    // 五星连珠
        KEXING("anomaly.kexing"),                    // 客星（新星 / 超新星记录）
        TAIBAI_ZHOUJIAN("anomaly.taibai_zhoujian"),  // 太白昼见（金星昼现）
        TIANGOU("anomaly.tiangou"),                  // 天狗（日食 / 陨星类占候名）
        XINGYUN("anomaly.xingyun"),                   // 星陨（流星雨 / 陨星）
        JINGXING("anomaly.jingxing"),                 // 景星（祥瑞瑞星）
    }

    /** 演出档：轻 / 中 / 重；档内时长、magLimit、fov 与粒子层见 [TierProfile]。 */
    enum class PerformanceTier { LIGHT, MEDIUM, HEAVY }

    /** 三段节奏：起兴 → 极盛 → 收束（P8，禁突现）。 */
    enum class Segment { OPENING, CLIMAX, CLOSING }

    /** 降档裁层对象；MAG_LIMIT 是星等层而非粒子层，与三个粒子层并列留痕。 */
    enum class CutLayer { METEOR, DUST, MAG_LIMIT, GALAXY }

    // ── 入参 DTO（自定义，不 import 在飞的 AnomalyLexicon / PlanetEphemeris） ──

    /** 涉及天体在该时刻的坐标快照；历表拿不到坐标时填 NaN，编排即拒入。 */
    data class BodyInput(
        val id: String,                 // 天体 id；高亮与脉冲按此 id 下发
        val eclipticLonDeg: Double,     // 黄经（度）
        val eclipticLatDeg: Double,     // 黄纬（度）
        val raDeg: Double,               // 赤经（度，0~360）
        val decDeg: Double,              // 赤纬（度，-90~90）
    )

    /** 当前天空窗口快照；复位快照逐字段取自这里，故必须全部有限。 */
    data class SkyWindow(
        val centerRaDeg: Double,   // 窗口中心赤经（度）
        val centerDecDeg: Double,  // 窗口中心赤纬（度）
        val fovDeg: Double,        // 视场角（度）；必须 >0 且 <180
        val widthPx: Int,          // 屏宽（px）；必须 >0
        val heightPx: Int,         // 屏高（px）；必须 >0
        val skyBlend: Float,       // 天空混合标量 0→1（切片-26 §2.2 口径，连续无阈值）
        val magLimit: Float,       // 当前星等裁剪上限；演出结束复位回此值
    )

    /** 演出请求；[selectedId] 演出前选中 id，复位快照原样带回，帧内不改写。 */
    data class AnomalyRequest(
        val type: AnomalyType,
        val bodies: List<BodyInput>,          // 涉及天体；至少 1 个且坐标齐全
        val tier: PerformanceTier,
        val window: SkyWindow,                // 当前天空窗口（复位基线）
        val lowEndDevice: Boolean,            // 低端机标记：触发降档阶梯第一级起裁
        val budgetOverrun: Boolean,           // 帧预算连续超限：与低端机同阶梯裁层（切片-26 §六 4）
        val alreadyPlaying: Boolean,          // true 时互斥拒绝，不许叠加第二条时间轴
        val selectedId: String?,
        val overrideDurationMs: Long? = null, // 自定义总时长（毫秒）；null 走档位默认；必须 >0
    )

    // ── 出参 DTO ──

    /** 单条关键帧（相对时间轴零点的偏移毫秒；帧间插值由视觉层完成，本件只给端点）。 */
    data class AnomalyKeyframe(
        val offsetMs: Long,              // 相对时刻（毫秒）
        val segment: Segment,            // 所属三段之一
        val skyBlend: Float,             // 本帧天空混合标量；结束帧复位回窗口基线
        val magLimit: Float,             // 本帧星等上限；极盛段放宽，结束帧复位
        val centerRaDeg: Double,         // 本帧镜头中心赤经
        val centerDecDeg: Double,        // 本帧镜头中心赤纬
        val fovDeg: Double,              // 本帧视场角；极盛段推近，结束帧复位
        val highlightIds: Set<String>,   // 本帧高亮目标 id 集合
        val pulseIds: Set<String>,       // 本帧脉冲目标 id 集合（呼吸周期 [PULSE_PERIOD_MS]）
        val textKey: String,             // 文案键（`anomaly.<type>.<段>`），不含展示句
        val galaxyOn: Boolean,            // 银河层开关
        val dustOn: Boolean,             // 尘粒层开关
        val meteorOn: Boolean,           // 流星层开关
    )

    /** 结束复位快照：逐字段等于演出前窗口与选中态，供关闭时一字不差复原（切片-26 §四跨态约束）。 */
    data class AnomalyResetSnapshot(
        val selectedId: String?,
        val centerRaDeg: Double,
        val centerDecDeg: Double,
        val fovDeg: Double,
        val skyBlend: Float,
        val magLimit: Float,
    )

    /** 被降档裁掉的一层 / 一级；[step] 为阶梯次序（1 起），[reason] 写明触发条件。 */
    data class TrimmedEffect(
        val layer: CutLayer,
        val step: Int,
        val reason: String,
    )

    /** 编排成功产物：时间轴 + 三段边界 + 复位快照 + 裁层留痕。 */
    data class AnomalyTimeline(
        val keyframes: List<AnomalyKeyframe>,
        val openingMs: Long,
        val climaxMs: Long,
        val closingMs: Long,
        val totalDurationMs: Long,
        val fastForwardRate: Double,
        val reset: AnomalyResetSnapshot,
        val trimmed: List<TrimmedEffect>,
        val tier: PerformanceTier,
    )

    /** 编排结果 sealed：成功附时间轴；拒入带分类理由与明细。 */
    sealed class AnomalyDirectorResult {
        data class Ready(val timeline: AnomalyTimeline) : AnomalyDirectorResult()
        data class Rejected(val reason: RejectionReason, val detail: String) : AnomalyDirectorResult()
    }

    /** 拒入原因枚举；每条对应一条独立校验分支。 */
    enum class RejectionReason {
        ALREADY_PLAYING,   // 已有演出在播（含同一异象重复点击）：互斥，禁止叠加第二条时间轴
        EMPTY_BODIES,      // 天体列表为空：无主体可编排
        MISSING_COORDINATES, // 天体坐标缺失（历表拿不到）：赤经 / 赤纬 / 黄经 / 黄纬任一非有限
        FOV_OUT_OF_RANGE,  // 窗口 fov 为 0 或 ≥180：视场无合法尺度
        VIEWPORT_ZERO,     // 屏宽或屏高为 0：无投放面
        NON_FINITE_SNAPSHOT, // 复位快照字段非有限（窗口中心 / blend / magLimit 脏值）
        ZERO_DURATION,     // 演出时长入参为 0 或负
    }

    // ── 档位参数表（兜底值与理由见报告「演出参数表」） ──

    /** 档内编排剖面：时长三段、极盛 magLimit / fov 倍率、快进倍率、基线粒子层。 */
    private data class TierProfile(
        val totalMs: Long,
        val openingMs: Long,
        val climaxMs: Long,
        val climaxMagLimit: Float,
        val climaxFovRatio: Double,
        val fastForwardRate: Double,
        val galaxy: Boolean,
        val dust: Boolean,
        val meteor: Boolean,
    )

    /** 档位剖面表；时长三段比 1:1:1 起步，重档留足观演时间，轻档可快放（兜底，规格未给异象演出时长）。 */
    private val profiles: Map<PerformanceTier, TierProfile> = mapOf(
        PerformanceTier.LIGHT to TierProfile(
            totalMs = 3_600L, openingMs = 1_200L, climaxMs = 2_400L,
            climaxMagLimit = MAG_DEGRADED_LIMIT, climaxFovRatio = 0.85,
            fastForwardRate = 1.5, galaxy = true, dust = false, meteor = false,
        ),
        PerformanceTier.MEDIUM to TierProfile(
            totalMs = 4_800L, openingMs = 1_600L, climaxMs = 3_200L,
            climaxMagLimit = 10.0f, climaxFovRatio = 0.70,
            fastForwardRate = 1.25, galaxy = true, dust = true, meteor = true,
        ),
        PerformanceTier.HEAVY to TierProfile(
            totalMs = 6_000L, openingMs = 2_000L, climaxMs = 4_000L,
            climaxMagLimit = MAG_DEPTH_LIMIT, climaxFovRatio = 0.60,
            fastForwardRate = 1.0, galaxy = true, dust = true, meteor = true,
        ),
    )

    /**
     * 编排入口：纯函数，同输入同输出。校验顺序固定：互斥 → 空天体 → 坐标齐全 → 窗口 fov →
     * 屏宽高 → 快照有限性 → 时长；任一不过即落 [AnomalyDirectorResult.Rejected]，不产出半成品轴。
     */
    fun build(request: AnomalyRequest): AnomalyDirectorResult {
        val window = request.window

        if (request.alreadyPlaying) {
            return AnomalyDirectorResult.Rejected(
                RejectionReason.ALREADY_PLAYING,
                "已有演出在播；同一异象重复点击或叠加第二条时间轴均被互斥拒绝",
            )
        }
        if (request.bodies.isEmpty()) {
            return AnomalyDirectorResult.Rejected(
                RejectionReason.EMPTY_BODIES,
                "天体列表为空：无高亮主体可编排，上层走待补历表分支",
            )
        }
        val missing = request.bodies.firstOrNull { body ->
            !body.raDeg.isFinite() || !body.decDeg.isFinite() ||
                !body.eclipticLonDeg.isFinite() || !body.eclipticLatDeg.isFinite()
        }
        if (missing != null) {
            return AnomalyDirectorResult.Rejected(
                RejectionReason.MISSING_COORDINATES,
                "天体 ${missing.id} 坐标缺失（历表未返回有限黄经黄纬 / 赤经赤纬）",
            )
        }
        if (window.fovDeg <= 0.0 || window.fovDeg >= FOV_MAX_DEG) {
            return AnomalyDirectorResult.Rejected(
                RejectionReason.FOV_OUT_OF_RANGE,
                "窗口 fov=${window.fovDeg} 非法：必须 >0 且 <180",
            )
        }
        if (window.widthPx <= 0 || window.heightPx <= 0) {
            return AnomalyDirectorResult.Rejected(
                RejectionReason.VIEWPORT_ZERO,
                "屏宽 ${window.widthPx} / 屏高 ${window.heightPx} 为 0：无投放面",
            )
        }
        if (!window.centerRaDeg.isFinite() || !window.centerDecDeg.isFinite() ||
            !window.skyBlend.isFinite() || !window.magLimit.isFinite()
        ) {
            return AnomalyDirectorResult.Rejected(
                RejectionReason.NON_FINITE_SNAPSHOT,
                "复位快照字段含 NaN / ±Infinity：窗口中心、skyBlend、magLimit 须全部有限",
            )
        }
        val override = request.overrideDurationMs
        if (override != null && override <= 0L) {
            return AnomalyDirectorResult.Rejected(
                RejectionReason.ZERO_DURATION,
                "演出时长入参 ${override}ms 非正：必须 >0",
            )
        }

        val profile = profiles.getValue(request.tier)
        val timing = resolveTiming(profile, override)

        val highlightIds = request.bodies.map { it.id }.toSet()
        val pulseIds = setOf(request.bodies.first().id)
        val targetRa = request.bodies.map { it.raDeg }.average()
        val targetDec = request.bodies.map { it.decDeg }.average()

        val reset = AnomalyResetSnapshot(
            selectedId = request.selectedId,
            centerRaDeg = window.centerRaDeg,
            centerDecDeg = window.centerDecDeg,
            fovDeg = window.fovDeg,
            skyBlend = window.skyBlend,
            magLimit = window.magLimit,
        )

        val downgrade = applyDowngrade(profile, request.lowEndDevice, request.budgetOverrun)
        val climaxFov = max(window.fovDeg * profile.climaxFovRatio, FOV_FLOOR_DEG)
        val prefix = request.type.textKeyPrefix

        val keyframes = listOf(
            keyframe(0L, Segment.OPENING, window.skyBlend, window.magLimit,
                window.centerRaDeg, window.centerDecDeg, window.fovDeg,
                highlightIds, pulseIds, "$prefix.opening", downgrade),
            keyframe(timing.openingMs, Segment.OPENING, window.skyBlend, downgrade.climaxMagLimit,
                targetRa, targetDec, climaxFov, highlightIds, pulseIds, "$prefix.arrive", downgrade),
            keyframe(timing.climaxMs, Segment.CLIMAX, window.skyBlend, downgrade.climaxMagLimit,
                targetRa, targetDec, climaxFov, highlightIds, pulseIds, "$prefix.climax", downgrade),
            keyframe(timing.closingMs, Segment.CLOSING, window.skyBlend, downgrade.climaxMagLimit,
                targetRa, targetDec, climaxFov, highlightIds, pulseIds, "$prefix.begin_close", downgrade),
            keyframe(timing.totalMs, Segment.CLOSING, window.skyBlend, window.magLimit,
                window.centerRaDeg, window.centerDecDeg, window.fovDeg,
                emptySet(), emptySet(), "$prefix.closing", downgrade),
        )

        val timeline = AnomalyTimeline(
            keyframes = keyframes,
            openingMs = timing.openingMs,
            climaxMs = timing.climaxMs,
            closingMs = timing.totalMs,
            totalDurationMs = timing.totalMs,
            fastForwardRate = profile.fastForwardRate,
            reset = reset,
            trimmed = downgrade.trimmed,
            tier = request.tier,
        )
        return AnomalyDirectorResult.Ready(timeline)
    }

    /** 单帧构造小助手：粒子层开关取自降档结果，避免五条帧字面量重复铺字段。 */
    private fun keyframe(
        offsetMs: Long,
        segment: Segment,
        skyBlend: Float,
        magLimit: Float,
        centerRaDeg: Double,
        centerDecDeg: Double,
        fovDeg: Double,
        highlightIds: Set<String>,
        pulseIds: Set<String>,
        textKey: String,
        downgrade: Downgrade,
    ) = AnomalyKeyframe(
        offsetMs = offsetMs,
        segment = segment,
        skyBlend = skyBlend,
        magLimit = magLimit,
        centerRaDeg = centerRaDeg,
        centerDecDeg = centerDecDeg,
        fovDeg = fovDeg,
        highlightIds = highlightIds,
        pulseIds = pulseIds,
        textKey = textKey,
        galaxyOn = downgrade.galaxy,
        dustOn = downgrade.dust,
        meteorOn = downgrade.meteor,
    )

    /** 时长求解：入参覆盖则按档位三段比例等比缩放，末段对齐总时长；否则取档位剖面。 */
    private fun resolveTiming(profile: TierProfile, overrideMs: Long?): Timing {
        if (overrideMs == null) {
            return Timing(
                totalMs = profile.totalMs,
                openingMs = profile.openingMs,
                climaxMs = profile.climaxMs,
                closingMs = profile.climaxMs + (profile.totalMs - profile.climaxMs) / 2,
            )
        }
        val scale = overrideMs.toDouble() / profile.totalMs.toDouble()
        val opening = (profile.openingMs * scale).toLong().coerceAtLeast(1L)
        val climax = (profile.climaxMs * scale).toLong().coerceAtLeast(opening + 1L)
        return Timing(
            totalMs = overrideMs,
            openingMs = opening,
            climaxMs = climax,
            closingMs = climax + (overrideMs - climax) / 2,
        )
    }

    /** 降档结果：裁层后的粒子开关、极盛 magLimit 与留痕清单。 */
    private data class Downgrade(
        val galaxy: Boolean,
        val dust: Boolean,
        val meteor: Boolean,
        val climaxMagLimit: Float,
        val trimmed: List<TrimmedEffect>,
    )

    /**
     * 降档阶梯（切片-26 §六 第 4 条，规格:300）：先关流星 → 再关尘粒 → 再降 magLimit 到 9
     * → 最后关银河；天体高亮与镜头推移主体始终保留。[lowEndDevice] 与 [budgetOverrun]
     * 任一命中即逐级裁，裁到哪级留痕到哪级，不静默。
     */
    private fun applyDowngrade(
        profile: TierProfile,
        lowEndDevice: Boolean,
        budgetOverrun: Boolean,
    ): Downgrade {
        val triggered = lowEndDevice || budgetOverrun
        if (!triggered) {
            return Downgrade(profile.galaxy, profile.dust, profile.meteor,
                profile.climaxMagLimit, emptyList())
        }

        val reason = if (lowEndDevice) "低端机降档" else "帧预算连续超限降档"
        val trimmed = mutableListOf<TrimmedEffect>()
        var meteor = profile.meteor
        var dust = profile.dust
        var galaxy = profile.galaxy
        var climaxMagLimit = profile.climaxMagLimit
        var step = 0

        if (meteor) {
            step += 1
            meteor = false
            trimmed.add(TrimmedEffect(CutLayer.METEOR, step, reason))
        }
        if (dust) {
            step += 1
            dust = false
            trimmed.add(TrimmedEffect(CutLayer.DUST, step, reason))
        }
        if (climaxMagLimit > MAG_DEGRADED_LIMIT) {
            step += 1
            climaxMagLimit = MAG_DEGRADED_LIMIT
            trimmed.add(TrimmedEffect(CutLayer.MAG_LIMIT, step, reason))
        }
        if (galaxy) {
            step += 1
            galaxy = false
            trimmed.add(TrimmedEffect(CutLayer.GALAXY, step, reason))
        }
        return Downgrade(galaxy, dust, meteor, climaxMagLimit, trimmed)
    }

    /** 三段时间边界内部载体；[closingMs] 对外等于总时长。 */
    private data class Timing(val totalMs: Long, val openingMs: Long, val climaxMs: Long) {
        /** 收尾边界对外等于总时长。 */
        val closingMs: Long get() = totalMs
    }
}
