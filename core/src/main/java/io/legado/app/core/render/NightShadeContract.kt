package io.legado.app.core.render

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 夜读护眼调光与色温曲线决策契约（功能侧冻结项，规则收口在 core，纯 JVM 无视觉渲染）。
 *
 * 本契约只做「参数求解」：由调用方注入本地时刻与日出 / 日落分钟数，输出目标色温
 * （开尔文，[MIN_COLOR_TEMP_K, MAX_COLOR_TEMP_K] 平滑曲线）、亮度乘子、暖色蒙层不透明度、
 * 蓝光削减量；时刻由上层时钟读取后传入，core 不自己判钟点、不读系统真实时间、不做绘制。
 * 蒙层绘制、系统亮度与色温接线归另单，core 零 `android.*` / `io.legado.app.ui.*` import
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔边界口径·冻结〕非有限输入（NaN / ±Infinity）、时刻越界、日出晚于日落、色温区间倒置、
 * 调光档未知落 [NightShadeOutcome.InsufficientData]；手动亮度乘子 ≤0 显式拒绝不夹取；
 * 手动色温 / 蒙层 / 蓝光越界压回可达区间并落 [NightShadeOutcome.Clamped]，显式带理由，
 * 不静默取默认值兜底、不抛运行时异常。本函数纯：不读时钟、不读传感器、不读平台状态。
 */
interface NightShadeContract {

    /**
     * 调光档：自动跟随日照剖面 / 手动覆盖；手动档由设置页注入覆盖值，core 只按注入值求解。
     * 〔为什么两档〕自动档走日出日落剖面与黎明 / 黄昏过渡保护；手动档覆盖优先于自动剖面，
     * 未覆盖的字段仍回落到自动基线，避免手动一项把其余参数打空。
     */
    enum class ShadeMode {
        /** 自动：色温 / 亮度 / 蒙层 / 蓝光全部取日照剖面，受区间保护闸约束。 */
        AUTO,

        /** 手动：非空覆盖字段取注入值，未给字段回落自动基线。 */
        MANUAL,
    }

    /**
     * 手动覆盖参数集；每个字段可空，null 表示该项不覆盖、回落到自动基线。
     *
     * @param colorTemperatureK 手动色温（开尔文）；null 不覆盖
     * @param brightnessMultiplier 手动亮度乘子，取值 (0, 1]；null 不覆盖
     * @param overlayOpacity 暖色蒙层不透明度，取值 [0, 1]；null 不覆盖
     * @param blueLightReduction 蓝光削减量，取值 [0, 1]；null 不覆盖
     */
    data class ManualOverride(
        val colorTemperatureK: Double? = null,
        val brightnessMultiplier: Double? = null,
        val overlayOpacity: Double? = null,
        val blueLightReduction: Double? = null,
    )

    /**
     * 求解后的夜读调光参数集（全部为可调系数，视觉层按自身管线解释单位）。
     *
     * @param colorTemperatureK 目标色温（开尔文）；越低越暖，闭区间 [2200, 6500]
     * @param brightnessMultiplier 亮度乘子，闭区间 (0, 1]；1.0 表示不额外压暗
     * @param overlayOpacity 暖色蒙层不透明度，闭区间 [0, 1]；0.0 表示不叠蒙层
     * @param blueLightReduction 蓝光削减量，闭区间 [0, 1]；越大削减越多
     */
    data class NightShade(
        val colorTemperatureK: Double,
        val brightnessMultiplier: Double,
        val overlayOpacity: Double,
        val blueLightReduction: Double,
    )

    /** 求解封闭结果四态，禁 null 兜底；每个边界态都带可读理由。 */
    sealed interface NightShadeOutcome {

        /**
         * 自动档求解成功：参数落在可达区间，未触任何保护上限、未被手动覆盖。
         *
         * @param shade 调光参数集
         */
        data class Resolved(val shade: NightShade) : NightShadeOutcome

        /**
         * 手动覆盖生效：至少一个字段取手动注入值且未触夹取保护；[source] 标注覆盖来源。
         *
         * @param shade 调光参数集
         * @param source 覆盖来源说明（如 `manual`），不得为空串
         */
        data class Overridden(val shade: NightShade, val source: String) : NightShadeOutcome

        /**
         * 触界兜底：手动色温 / 蒙层 / 蓝光越界被压回可达区间，或自动剖面触区间保护；
         * [reason] 说明触界项，不得假装原值已生效。
         */
        data class Clamped(val shade: NightShade, val reason: String) : NightShadeOutcome

        /**
         * 数据不足 / 不可受理：输入含非有限值、时刻越界、日出晚于日落、色温区间倒置、
         * 调光档未知、手动亮度乘子 ≤0；[reason] 说明哪一项不合法，不就近截断、不落默认值。
         */
        data class InsufficientData(val reason: String) : NightShadeOutcome
    }

    /** 求解规则口径（纯函数，规则常量单一来源，供单测逐例核对）。 */
    object Contract {

        /** 色温暖度下限：低于此值偏橙失真，任何路径不得暖过此值。 */
        const val MIN_COLOR_TEMP_K = 2200.0

        /** 色温冷度上限：任何路径不得冷过此值，超出压回并落 Clamped。 */
        const val MAX_COLOR_TEMP_K = 6500.0

        /** 一昼夜分钟数：本地时刻合法闭半开区间 [0, 1440)，越界显式拒绝。 */
        const val DAY_MINUTES = 1440.0

        /** 黎明过渡半窗宽（分钟）：日出前后各半窗走缓动，避免天色骤变跳色温。 */
        private const val DAWN_HALF_WINDOW_MIN = 45.0

        /** 黄昏过渡半窗宽（分钟）：日落前后各半窗走缓动，口径同黎明。 */
        private const val DUSK_HALF_WINDOW_MIN = 45.0

        /** 相邻锚点色温斜率阈值（K/分钟）：斜率超过它即切缓动插值，防止线性段生硬跳变。 */
        private const val STEP_SLOPE_THRESHOLD_K_PER_MIN = 15.0

        /** 手动亮度乘子合法下界：≤0 无提亮意义且可能压黑画面，显式拒绝不夹取。 */
        private const val MIN_MANUAL_BRIGHTNESS = 0.0

        /** 手动亮度乘子合法上界：1.0 = 不额外压暗，超出压回上界。 */
        private const val MAX_MANUAL_BRIGHTNESS = 1.0

        /**
         * 锚点剖面行：列序 = 色温 K、亮度乘子、蒙层不透明度、蓝光削减量，全部无量纲系数。
         * 〔为什么收一行〕四锚点系数集中本表，函数体与分支不散落魔法数；改观感只动本表。
         */
        private data class Profile(
            val tempK: Double,
            val brightness: Double,
            val overlay: Double,
            val blueReduction: Double,
        )

        /** 夜间锚点：2200K / 亮度 0.45 / 蒙层 0.30 / 蓝光 0.80（午夜与黎明前、黄昏后共用）。 */
        private val NIGHT_PROFILE = Profile(2200.0, 0.45, 0.30, 0.80)

        /** 清晨锚点：4000K / 亮度 0.70 / 蒙层 0.16 / 蓝光 0.45（黎明收尾、日出时刻）。 */
        private val MORNING_PROFILE = Profile(4000.0, 0.70, 0.16, 0.45)

        /** 正午锚点：6500K / 亮度 1.00 / 蒙层 0.05 / 蓝光 0.10（一天最冷最亮）。 */
        private val NOON_PROFILE = Profile(6500.0, 1.00, 0.05, 0.10)

        /** 傍晚锚点：3600K / 亮度 0.65 / 蒙层 0.20 / 蓝光 0.55（黄昏起手、日落时刻）。 */
        private val EVENING_PROFILE = Profile(3600.0, 0.65, 0.20, 0.55)

        /**
         * 由本地时刻、日出 / 日落分钟数与调光档求解夜读调光参数。
         *
         * 校验顺序：非有限 → 本地时刻越界 → 日出 / 日落越界 → 日出晚于日落 → 色温区间
         * 倒置 → 调光档未知；手动档再校亮度乘子 ≤0；合法输入走区间保护闸，触界记
         * [NightShadeOutcome.Clamped]，手动生效记 [NightShadeOutcome.Overridden]。
         *
         * @param localMinute 本地时刻（自午夜起分钟数），闭半开区间 [0, 1440)
         * @param sunriseMinute 日出分钟数，闭半开区间 [0, 1440)；须早于日落
         * @param sunsetMinute 日落分钟数，闭半开区间 [0, 1440)；须晚于日出
         * @param mode 调光档；null 落 InsufficientData
         * @param manual 手动覆盖集；AUTO 档忽略，MANUAL 档 null 视为未给覆盖值
         * @param floorTemperatureK 色温暖度下限（可由上层收窄）；默认 [MIN_COLOR_TEMP_K]
         * @param ceilingTemperatureK 色温冷度上限（可由上层收窄）；默认 [MAX_COLOR_TEMP_K]
         */
        fun resolve(
            localMinute: Double,
            sunriseMinute: Double,
            sunsetMinute: Double,
            mode: ShadeMode?,
            manual: ManualOverride? = null,
            floorTemperatureK: Double = MIN_COLOR_TEMP_K,
            ceilingTemperatureK: Double = MAX_COLOR_TEMP_K,
        ): NightShadeOutcome {
            val manualFinite = manual == null ||
                manual.colorTemperatureK?.isFinite() != false &&
                manual.brightnessMultiplier?.isFinite() != false &&
                manual.overlayOpacity?.isFinite() != false &&
                manual.blueLightReduction?.isFinite() != false
            if (!localMinute.isFinite() || !sunriseMinute.isFinite() ||
                !sunsetMinute.isFinite() || !floorTemperatureK.isFinite() ||
                !ceilingTemperatureK.isFinite() || !manualFinite
            ) {
                return NightShadeOutcome.InsufficientData(
                    "输入含非有限值（NaN / ±Infinity），无法求解夜读调光",
                )
            }
            if (localMinute < 0.0 || localMinute >= DAY_MINUTES) {
                return NightShadeOutcome.InsufficientData(
                    "时刻越界：本地时刻须落在 [0, 1440) 分钟，实得 $localMinute",
                )
            }
            if (sunriseMinute < 0.0 || sunriseMinute >= DAY_MINUTES ||
                sunsetMinute < 0.0 || sunsetMinute >= DAY_MINUTES
            ) {
                return NightShadeOutcome.InsufficientData(
                    "日出 / 日落时刻越界：须落在 [0, 1440) 分钟，" +
                        "实得日出 $sunriseMinute、日落 $sunsetMinute",
                )
            }
            if (sunriseMinute >= sunsetMinute) {
                return NightShadeOutcome.InsufficientData(
                    "日出晚于或等于日落：$sunriseMinute 不早于 $sunsetMinute，拒绝求解",
                )
            }
            if (floorTemperatureK > ceilingTemperatureK) {
                return NightShadeOutcome.InsufficientData(
                    "色温区间倒置：下限 $floorTemperatureK K 高于上限 $ceilingTemperatureK K",
                )
            }
            if (mode == null) {
                return NightShadeOutcome.InsufficientData(
                    "调光档（自动 / 手动）未知，不猜用户偏好",
                )
            }

            val base = naturalShade(localMinute, sunriseMinute, sunsetMinute)
            val reasons = mutableListOf<String>()

            var tempK = base.tempK
            var brightness = base.brightness
            var overlay = base.overlay
            var blueReduction = base.blueReduction
            var overridden = false

            if (mode == ShadeMode.MANUAL) {
                if (manual == null) {
                    return NightShadeOutcome.InsufficientData(
                        "手动档未给覆盖参数：不落默认值，请上层补手动色温或亮度后重算",
                    )
                }
                manual.colorTemperatureK?.let { requested ->
                    overridden = true
                    when {
                        requested < floorTemperatureK -> {
                            reasons.add(
                                "手动色温暖过下限 ${floorTemperatureK}K：$requested K，已夹回下限",
                            )
                            tempK = floorTemperatureK
                        }
                        requested > ceilingTemperatureK -> {
                            reasons.add(
                                "手动色温冷过上限 ${ceilingTemperatureK}K：$requested K，已夹回上限",
                            )
                            tempK = ceilingTemperatureK
                        }
                        else -> tempK = requested
                    }
                }
                manual.brightnessMultiplier?.let { requested ->
                    if (requested <= MIN_MANUAL_BRIGHTNESS) {
                        return NightShadeOutcome.InsufficientData(
                            "亮度乘子 ≤0：$requested，乘子须为正数，不夹取到正系数",
                        )
                    }
                    overridden = true
                    if (requested > MAX_MANUAL_BRIGHTNESS) {
                        reasons.add(
                            "手动亮度乘子 $requested 超过上界 $MAX_MANUAL_BRIGHTNESS，已压回上界",
                        )
                        brightness = MAX_MANUAL_BRIGHTNESS
                    } else {
                        brightness = requested
                    }
                }
                manual.overlayOpacity?.let { requested ->
                    overridden = true
                    if (requested < 0.0 || requested > 1.0) {
                        reasons.add("手动蒙层不透明度 $requested 越界 [0, 1]，已夹回区间")
                        overlay = coerceUnit(requested)
                    } else {
                        overlay = requested
                    }
                }
                manual.blueLightReduction?.let { requested ->
                    overridden = true
                    if (requested < 0.0 || requested > 1.0) {
                        reasons.add("手动蓝光削减量 $requested 越界 [0, 1]，已夹回区间")
                        blueReduction = coerceUnit(requested)
                    } else {
                        blueReduction = requested
                    }
                }
            }

            // 自动剖面区间保护：锚点默认落在默认区间，上层收窄上下限时仍压回可达区间。
            if (tempK < floorTemperatureK) {
                reasons.add("自动色温暖过下限 ${floorTemperatureK}K，已夹回下限")
                tempK = floorTemperatureK
            } else if (tempK > ceilingTemperatureK) {
                reasons.add("自动色温冷过上限 ${ceilingTemperatureK}K，已夹回上限")
                tempK = ceilingTemperatureK
            }

            val shade = NightShade(
                colorTemperatureK = tempK,
                brightnessMultiplier = brightness,
                overlayOpacity = overlay,
                blueLightReduction = blueReduction,
            )

            return when {
                reasons.isNotEmpty() -> NightShadeOutcome.Clamped(shade, reasons.joinToString("；"))
                overridden -> NightShadeOutcome.Overridden(shade, source = "manual")
                else -> NightShadeOutcome.Resolved(shade)
            }
        }

        /**
         * 自动剖面：按黎明 / 上午 / 正午 / 下午 / 黄昏 / 夜间六段求锚点间插值。
         * 黎明与黄昏半窗内走缓动（smoothstep），斜率超阈值的相邻锚点段同样切缓动，
         * 避免相邻采样点生硬跳变；正午取最冷最亮档，午夜取最暖最暗档。
         */
        private fun naturalShade(
            localMinute: Double,
            sunriseMinute: Double,
            sunsetMinute: Double,
        ): Profile {
            val noonMinute = (sunriseMinute + sunsetMinute) / 2.0
            val dawnStart = max(0.0, sunriseMinute - DAWN_HALF_WINDOW_MIN)
            val dawnEnd = min(DAY_MINUTES, sunriseMinute + DAWN_HALF_WINDOW_MIN)
            val duskStart = max(0.0, sunsetMinute - DUSK_HALF_WINDOW_MIN)
            val duskEnd = min(DAY_MINUTES, sunsetMinute + DUSK_HALF_WINDOW_MIN)

            return when {
                localMinute < dawnStart -> NIGHT_PROFILE
                localMinute <= dawnEnd -> blend(
                    NIGHT_PROFILE, MORNING_PROFILE,
                    t01(localMinute, dawnStart, dawnEnd), dawnStart, dawnEnd,
                )
                localMinute <= noonMinute -> blend(
                    MORNING_PROFILE, NOON_PROFILE,
                    t01(localMinute, dawnEnd, noonMinute), dawnEnd, noonMinute,
                )
                localMinute < duskStart -> blend(
                    NOON_PROFILE, EVENING_PROFILE,
                    t01(localMinute, noonMinute, duskStart), noonMinute, duskStart,
                )
                localMinute <= duskEnd -> blend(
                    EVENING_PROFILE, NIGHT_PROFILE,
                    t01(localMinute, duskStart, duskEnd), duskStart, duskEnd,
                )
                else -> NIGHT_PROFILE
            }
        }

        /** 锚点间插值：斜率超 [STEP_SLOPE_THRESHOLD_K_PER_MIN] 切 smoothstep 缓动，否则线性。 */
        private fun blend(
            a: Profile,
            b: Profile,
            t: Double,
            minute0: Double,
            minute1: Double,
        ): Profile {
            val span = max(minute1 - minute0, 1e-9)
            val tempSlope = abs(b.tempK - a.tempK) / span
            val easedT = if (tempSlope > STEP_SLOPE_THRESHOLD_K_PER_MIN) smoothstep(t) else t
            return Profile(
                tempK = lerp(a.tempK, b.tempK, easedT),
                brightness = lerp(a.brightness, b.brightness, easedT),
                overlay = lerp(a.overlay, b.overlay, easedT),
                blueReduction = lerp(a.blueReduction, b.blueReduction, easedT),
            )
        }

        /** 进度归一化到 [0, 1]，端点越界不外延（剖面不外推到锚点之外）。 */
        private fun t01(value: Double, start: Double, end: Double): Double {
            val span = max(end - start, 1e-9)
            return coerceUnit((value - start) / span)
        }

        /** 线性插值；t 已归一化，返回值落在两端点之间。 */
        private fun lerp(from: Double, to: Double, t: Double): Double =
            from + (to - from) * t

        /** smoothstep 缓动：两端导数为 0，过渡段首尾无速度突变，供黎明 / 黄昏保护使用。 */
        private fun smoothstep(t: Double): Double = t * t * (3.0 - 2.0 * t)

        /** 单位区间夹取：[0, 1]，用于蒙层不透明度与蓝光削减量的越界压回。 */
        private fun coerceUnit(value: Double): Double = min(1.0, max(0.0, value))
    }
}

/**
 * 夜读调光纯函数求解器（归功能侧）：规则收口在 [NightShadeContract.Contract]，
 * 本对象只做门面转发，供壳层按同一口径调用。
 *
 * 〔写法口径·勿回退〕object 实现接口时实现体内一律用全限定名
 * [NightShadeContract.NightShadeOutcome]，不裸写嵌套类型。
 */
object NightShadeResolver : NightShadeContract {

    /** 求解门面：委托 [NightShadeContract.Contract.resolve]，纯函数无附加状态。 */
    fun resolve(
        localMinute: Double,
        sunriseMinute: Double,
        sunsetMinute: Double,
        mode: NightShadeContract.ShadeMode?,
        manual: NightShadeContract.ManualOverride? = null,
        floorTemperatureK: Double = NightShadeContract.Contract.MIN_COLOR_TEMP_K,
        ceilingTemperatureK: Double = NightShadeContract.Contract.MAX_COLOR_TEMP_K,
    ): NightShadeContract.NightShadeOutcome =
        NightShadeContract.Contract.resolve(
            localMinute, sunriseMinute, sunsetMinute, mode, manual,
            floorTemperatureK, ceilingTemperatureK,
        )
}
