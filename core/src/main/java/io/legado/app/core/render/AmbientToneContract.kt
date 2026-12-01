package io.legado.app.core.render

/**
 * 护眼 / 夜间色温与暖金辉光叠加决策契约（功能侧冻结项，规则收口在 core，纯 JVM 无视觉渲染）。
 *
 * 本契约只做「参数求解」：输入环境亮度代理值、时段、用户档、能力档，输出屏幕色温
 * （开尔文）、亮度系数、对比度微调量与暖金辉光参数；传感器读取与 Compose 接线归另单，
 * core 零 `android.*` / `io.legado.app.ui.*` import（纯度闸 check-core-purity.py 判红）。
 *
 * 〔边界口径·冻结〕非有限输入落 [AmbientToneOutcome.InsufficientData]；时段 / 用户档 /
 * 能力档未知、亮度越界、手动亮度系数 ≤0、色温暖过下限落 [AmbientToneOutcome.Unsupported]；
 * 冷度上限保护与夜间不刺眼闸触顶落 [AmbientToneOutcome.Clamped]，显式带理由，不静默兜底、
 * 不抛异常。本函数纯：不读时钟、不读传感器、不读平台状态、不做绘制。
 */
interface AmbientToneContract {

    /**
     * 时段四态：晨 / 昼 / 暮 / 夜；时段由上层按本地时钟归入枚举后注入，core 不自己判钟点。
     * 〔为什么四态〕护眼色温随日照节律分段：昼中性清晰，暮转暖，夜最暖最暗、辉光最盛。
     */
    enum class TimeOfDay {
        /** 晨：色温回暖，亮度略低于昼，辉光初起。 */
        MORNING,

        /** 昼：中性色温，亮度取满档，对比微调正向，辉光最轻。 */
        DAY,

        /** 暮：色温转暖，亮度下调，辉光抬升。 */
        DUSK,

        /** 夜：最暖最暗，对比微调保守，辉光最盛；走夜间不刺眼亮度闸。 */
        NIGHT,
    }

    /**
     * 用户档：跟随系统 / 手动；手动档必须给出手动色温，亮度系数可选覆盖。
     * 〔为什么两档〕跟随系统走时段剖面；手动档由设置页覆盖，core 只按注入值求解。
     */
    enum class UserMode {
        /** 跟随系统：色温 / 亮度取时段剖面，仅受护眼闸与能力档约束。 */
        FOLLOW_SYSTEM,

        /** 手动：色温取手动注入值，亮度取手动系数（若给）。 */
        MANUAL,
    }

    /**
     * 设备能力档：标准 / 低端；低端只调亮度与色温，不叠辉光并标记 degraded。
     * 〔为什么分档〕与 [FrostedGlassContract.CapabilityTier.LOW] 同系：不砍功能，只关
     * 最吃帧率的辉光叠加；机型探测归上层端口注入。
     */
    enum class DeviceTier {
        /** 标准档：辉光按时段剖面全量叠加。 */
        STANDARD,

        /** 低端档：辉光归零，结果标 degraded，色温 / 亮度 / 对比照常求解。 */
        LOW,
    }

    /**
     * 暖金辉光参数（强度 / 半径语义回 [FrostedGlassContract.WarmGlow]，本契约只持数值）。
     *
     * @param strength 辉光强度，闭区间 [0, 1]；0 表示不叠加辉光
     * @param radiusDp 辉光扩散半径（dp）；0.0 与 strength 0.0 成对出现
     */
    data class WarmGlow(
        val strength: Double,
        val radiusDp: Double,
    )

    /**
     * 求解后的环境色调参数集（全部为可调系数，视觉层按自身管线解释单位）。
     *
     * @param colorTemperatureK 屏幕色温（开尔文）；越低越暖，受冷度上限保护
     * @param brightnessCoefficient 亮度系数，闭区间 (0, 1]；夜间受不刺眼闸上限约束
     * @param contrastFineTune 对比度微调量，闭区间 [-1, 1]；正向提对比，负向压对比
     * @param glow 暖金辉光参数；低端档归零
     */
    data class AmbientTone(
        val colorTemperatureK: Double,
        val brightnessCoefficient: Double,
        val contrastFineTune: Double,
        val glow: WarmGlow,
    )

    /** 求解封闭结果四态，禁 null 兜底；每个边界态都带可读理由。 */
    sealed interface AmbientToneOutcome {

        /**
         * 求解成功：参数落在可达区间，未触任何保护上限。
         *
         * @param tone 色调参数集
         * @param degraded 是否走低端降级（LOW 关辉光时为 true）；不得解释为不可用
         */
        data class Resolved(
            val tone: AmbientTone,
            val degraded: Boolean,
        ) : AmbientToneOutcome

        /**
         * 触顶兜底：冷度上限把色温压回 [Contract.MAX_COLOR_TEMP_K]，或夜间闸把亮度压回
         * 反比上限；[reason] 说明触顶项，不得假装剖面原值已生效。
         */
        data class Clamped(
            val tone: AmbientTone,
            val reason: String,
        ) : AmbientToneOutcome

        /**
         * 不可受理：时段 / 用户档 / 能力档未知、亮度越界、手动系数 ≤0、色温暖过下限；
         * [reason] 说明哪一项不合法，core 不猜最近时段、不就近截断。
         */
        data class Unsupported(val reason: String) : AmbientToneOutcome

        /**
         * 数据不足：输入含 NaN / ±Infinity；[reason] 说明缺哪一项，上层补值后重算。
         */
        data class InsufficientData(val reason: String) : AmbientToneOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 环境亮度代理值合法区间下界（0.0 = 暗夜）。 */
        const val MIN_BRIGHTNESS_PROXY = 0.0

        /** 环境亮度代理值合法区间上界（1.0 = 正午强光）。 */
        const val MAX_BRIGHTNESS_PROXY = 1.0

        /** 色温暖度下限：低于此值偏橙失真，属规格外输入，落 Unsupported。 */
        const val MIN_COLOR_TEMP_K = 2000.0

        /** 色温冷度上限（护眼闸保护阈值）：任何路径不得冷过此值，超出压回并落 Clamped。 */
        const val MAX_COLOR_TEMP_K = 6500.0

        /** 手动亮度系数合法下界：系数 ≤0 无提亮意义且可能压黑画面，落 Unsupported。 */
        const val MIN_MANUAL_BRIGHTNESS_COEFFICIENT = 0.0

        /** 手动亮度系数合法上界：1.0 = 不额外压暗。 */
        const val MAX_MANUAL_BRIGHTNESS_COEFFICIENT = 1.0

        /** 夜间不刺眼闸亮度上限基准：环境亮度为 0 时允许的最高亮度系数。 */
        private const val NIGHT_GLARE_BASE_CEILING = 0.60

        /** 夜间闸反比摆动量：环境亮度每增 1.0，上限回收幅度（上限随环境反比收紧）。 */
        private const val NIGHT_GLARE_SWING = 0.20

        /** 时段分档剖面：系数集中一处定义，函数体不散落魔法数。 */
        private data class ToneProfile(
            val colorTemperatureK: Double,
            val brightnessCoefficient: Double,
            val contrastFineTune: Double,
            val glowStrength: Double,
            val glowRadiusDp: Double,
        )

        /**
         * 时段剖面表（色温 K，其余为无量纲系数）：昼中性清晰辉光最轻；晨回暖过渡；暮转暖
         * 辉光抬升；夜最暖最暗辉光最盛，亮度另受夜间闸反比上限约束。辉光强度按
         * 昼 ≤ 晨 ≤ 暮 ≤ 夜 单调递增，供单测锁序。
         */
        private val PROFILES: Map<TimeOfDay, ToneProfile> = mapOf(
            TimeOfDay.DAY to ToneProfile(
                colorTemperatureK = 5600.0,
                brightnessCoefficient = 1.00,
                contrastFineTune = 0.10,
                glowStrength = 0.06,
                glowRadiusDp = 6.0,
            ),
            TimeOfDay.MORNING to ToneProfile(
                colorTemperatureK = 4200.0,
                brightnessCoefficient = 0.85,
                contrastFineTune = 0.05,
                glowStrength = 0.12,
                glowRadiusDp = 8.0,
            ),
            TimeOfDay.DUSK to ToneProfile(
                colorTemperatureK = 3400.0,
                brightnessCoefficient = 0.70,
                contrastFineTune = 0.04,
                glowStrength = 0.24,
                glowRadiusDp = 10.0,
            ),
            TimeOfDay.NIGHT to ToneProfile(
                colorTemperatureK = 2700.0,
                brightnessCoefficient = 0.45,
                contrastFineTune = -0.02,
                glowStrength = 0.30,
                glowRadiusDp = 12.0,
            ),
        )

        /**
         * 由环境亮度、时段、用户档与能力档求解环境色调参数。
         *
         * 校验顺序：非有限 → 时段未知 → 用户档未知 → 能力档未知 → 亮度越界 → 手动档缺
         * 色温 → 手动系数 ≤0 / 越界 → 暖过下限；合法输入走冷度上限与夜间闸两道保护，
         * 触顶记 [AmbientToneOutcome.Clamped]。
         *
         * @param ambientBrightness 环境亮度代理值，闭区间 [0, 1]（传感器读数上层归一化注入）
         * @param timeOfDay 时段；null 落 Unsupported
         * @param mode 用户档；null 落 Unsupported
         * @param deviceTier 能力档；null 落 Unsupported
         * @param manualColorTemperatureK 手动档色温（开尔文）；跟随系统时忽略
         * @param manualBrightnessCoefficient 手动档亮度系数；null 跟随时段剖面，取值 (0, 1]
         */
        fun resolve(
            ambientBrightness: Double,
            timeOfDay: TimeOfDay?,
            mode: UserMode?,
            deviceTier: DeviceTier?,
            manualColorTemperatureK: Double? = null,
            manualBrightnessCoefficient: Double? = null,
        ): AmbientToneOutcome {
            if (!ambientBrightness.isFinite() ||
                (manualColorTemperatureK != null && !manualColorTemperatureK.isFinite()) ||
                (manualBrightnessCoefficient != null && !manualBrightnessCoefficient.isFinite())
            ) {
                return AmbientToneOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity），无法计算色温与亮度",
                )
            }
            if (timeOfDay == null) {
                return AmbientToneOutcome.Unsupported("时段未知，不猜最近时段")
            }
            if (mode == null) {
                return AmbientToneOutcome.Unsupported("用户档（跟随系统 / 手动）未知，不猜偏好")
            }
            if (deviceTier == null) {
                return AmbientToneOutcome.Unsupported("设备能力档未知，不猜档位")
            }
            if (ambientBrightness < MIN_BRIGHTNESS_PROXY ||
                ambientBrightness > MAX_BRIGHTNESS_PROXY
            ) {
                return AmbientToneOutcome.Unsupported(
                    "环境亮度越界：代理值须落在 [0, 1] 闭区间，实得 $ambientBrightness",
                )
            }
            if (mode == UserMode.MANUAL && manualColorTemperatureK == null) {
                return AmbientToneOutcome.Unsupported("手动档必须给出手动色温，未提供不落默认值")
            }
            if (manualBrightnessCoefficient != null &&
                manualBrightnessCoefficient <= MIN_MANUAL_BRIGHTNESS_COEFFICIENT
            ) {
                return AmbientToneOutcome.Unsupported(
                    "手动亮度系数 ≤0：$manualBrightnessCoefficient，系数须为正数",
                )
            }
            if (manualBrightnessCoefficient != null &&
                manualBrightnessCoefficient > MAX_MANUAL_BRIGHTNESS_COEFFICIENT
            ) {
                return AmbientToneOutcome.Unsupported(
                    "手动亮度系数越界：$manualBrightnessCoefficient，须落在 (0, 1] 闭区间",
                )
            }

            val profile = PROFILES.getValue(timeOfDay)
            val clampedReasons = mutableListOf<String>()

            // 色温：手动取注入值，跟随系统取剖面；冷度上限保护不得冷过 MAX_COLOR_TEMP_K。
            var colorTemperatureK = if (mode == UserMode.MANUAL) {
                manualColorTemperatureK!!
            } else {
                profile.colorTemperatureK
            }
            if (colorTemperatureK < MIN_COLOR_TEMP_K) {
                return AmbientToneOutcome.Unsupported(
                    "色温暖过下限 ${MIN_COLOR_TEMP_K}K：$colorTemperatureK K，再暖偏橙失真",
                )
            }
            if (colorTemperatureK > MAX_COLOR_TEMP_K) {
                clampedReasons.add(
                    "色温冷度上限保护：请求 ${colorTemperatureK}K 冷过阈值 " +
                        "${MAX_COLOR_TEMP_K}K，已压回上限",
                )
                colorTemperatureK = MAX_COLOR_TEMP_K
            }

            // 亮度：手动取注入系数（若给），跟随系统取剖面；夜间走不刺眼闸反比上限。
            var brightnessCoefficient = if (mode == UserMode.MANUAL &&
                manualBrightnessCoefficient != null
            ) {
                manualBrightnessCoefficient
            } else {
                profile.brightnessCoefficient
            }
            if (timeOfDay == TimeOfDay.NIGHT) {
                val glareCeiling = nightGlareCeiling(ambientBrightness)
                if (brightnessCoefficient > glareCeiling) {
                    clampedReasons.add(
                        "夜间不刺眼闸：亮度系数 ${brightnessCoefficient} 超过环境亮度反比上限 " +
                            "$glareCeiling，已压回上限",
                    )
                    brightnessCoefficient = glareCeiling
                }
            }

            // 辉光：低端档关闭（强度 / 半径归零），其余按剖面；降级标记只由能力档决定。
            val degraded = deviceTier == DeviceTier.LOW
            val glow = if (degraded) {
                WarmGlow(strength = 0.0, radiusDp = 0.0)
            } else {
                WarmGlow(
                    strength = profile.glowStrength,
                    radiusDp = profile.glowRadiusDp,
                )
            }

            val tone = AmbientTone(
                colorTemperatureK = colorTemperatureK,
                brightnessCoefficient = brightnessCoefficient,
                contrastFineTune = profile.contrastFineTune,
                glow = glow,
            )

            return if (clampedReasons.isNotEmpty()) {
                AmbientToneOutcome.Clamped(
                    tone = tone,
                    reason = clampedReasons.joinToString("；"),
                )
            } else {
                AmbientToneOutcome.Resolved(tone = tone, degraded = degraded)
            }
        }

        /**
         * 夜间不刺眼闸亮度上限：随环境亮度反比收紧——环境越亮上限越低，避免暗环境反推
         * 过亮屏幕刺眼；基准 [NIGHT_GLARE_BASE_CEILING]，摆动 [NIGHT_GLARE_SWING]，
         * 结果闭区间 [0.40, 0.60]，恒为正。
         */
        private fun nightGlareCeiling(ambientBrightness: Double): Double =
            NIGHT_GLARE_BASE_CEILING - ambientBrightness * NIGHT_GLARE_SWING
    }
}

/**
 * 环境色调参数纯函数求解器（归功能侧）：规则收口在 [AmbientToneContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [AmbientToneContract.AmbientToneOutcome]，不裸写嵌套类型。
 */
object AmbientToneResolver : AmbientToneContract {

    /** 求解门面：委托 [AmbientToneContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        ambientBrightness: Double,
        timeOfDay: AmbientToneContract.TimeOfDay?,
        mode: AmbientToneContract.UserMode?,
        deviceTier: AmbientToneContract.DeviceTier?,
        manualColorTemperatureK: Double? = null,
        manualBrightnessCoefficient: Double? = null,
    ): AmbientToneContract.AmbientToneOutcome =
        AmbientToneContract.Contract.resolve(
            ambientBrightness,
            timeOfDay,
            mode,
            deviceTier,
            manualColorTemperatureK,
            manualBrightnessCoefficient,
        )
}
