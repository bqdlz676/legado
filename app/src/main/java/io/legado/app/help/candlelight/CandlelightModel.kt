package io.legado.app.help.candlelight

/**
 * 烛光叠层纯数值模型（零 Android / Compose 依赖，可离线单测）。
 *
 * 三组可调参数加纸面颗粒：
 *  - brightness 中心暖光强度，0f 暗 .. 1f 亮；
 *  - warmth 暖光色温偏向，0f 偏暖金 .. 1f 偏古铜；
 *  - vignette 右下暗角压暗强度，0f 无暗角 .. 1f 最深；
 *  - grain 纸面颗粒强度，0f 不画颗粒 .. 1f 最密。
 *
 * 钳制口径：NaN / 无穷回落缺省档；越界就地夹回 [MIN]..[MAX]；关闭态返回恒等参数，
 * 渲染层见到 disabled 直接跳过绘制。本模型不读 SharedPreferences、不碰 View / Canvas，
 * 持久化与宿主接线在 ink 壳层。
 */
data class CandlelightParams(
    val enabled: Boolean,
    val brightness: Float,
    val warmth: Float,
    val vignette: Float,
    val grain: Float,
) {

    companion object {
        /** 参数下限：任何强度不得低于 0。 */
        const val MIN = 0f

        /** 参数上限：任何强度不得高于 1。 */
        const val MAX = 1f

        /** 中心暖光缺省强度。 */
        const val DEFAULT_BRIGHTNESS = 0.6f

        /** 暖度缺省档：金铜之间正中。 */
        const val DEFAULT_WARMTH = 0.5f

        /** 暗角缺省强度。 */
        const val DEFAULT_VIGNETTE = 0.5f

        /** 纸面颗粒缺省强度。 */
        const val DEFAULT_GRAIN = 0.25f

        /**
         * 烛光暖光模拟色温锚点（开尔文 K）：规格口径 2800K。
         *
         * 切片-09:7「左上角暖光渐变（模拟烛光 2800K），左上方微暖微亮，右下角略暗」；
         * 切片-03:101「`gradient mesh` 左上暖光渐变（烛光 2800K）、`noise texture` 宣纸颗粒全覆盖、页边朱砂竖线 `subtle border`」。
         * 暖色仍取皮肤金轴（gold1↔gold3），本常量只作规格色温单源锚点与守卫目标，不按 Kelvin 自拟 hex。
         */
        const val CANDLE_KELVIN: Int = 2800

        /** 关闭态恒等参数：三个视觉强度全 0，叠层不画任何东西。 */
        fun disabled(): CandlelightParams =
            CandlelightParams(enabled = false, brightness = MIN, warmth = DEFAULT_WARMTH, vignette = MIN, grain = MIN)

        /**
         * 归一化入口：非法有限性回落缺省档，越界夹回区间；enabled=false 一律返回恒等参数。
         */
        fun normalize(
            enabled: Boolean,
            brightness: Float,
            warmth: Float,
            vignette: Float,
            grain: Float,
        ): CandlelightParams {
            if (!enabled) return disabled()
            return CandlelightParams(
                enabled = true,
                brightness = clampOrDefault(brightness, DEFAULT_BRIGHTNESS),
                warmth = clampOrDefault(warmth, DEFAULT_WARMTH),
                vignette = clampOrDefault(vignette, DEFAULT_VIGNETTE),
                grain = clampOrDefault(grain, DEFAULT_GRAIN),
            )
        }

        private fun clampOrDefault(value: Float, fallback: Float): Float =
            if (value.isFinite()) value.coerceIn(MIN, MAX) else fallback
    }
}

/**
 * 环境亮度模式：固定档不随环境光衰减；自适应档按环境亮度反向调制暖光强度。
 */
enum class CandlelightAmbience {
    /** 固定档：叠层强度不随环境光变化。 */
    FIXED,

    /** 自适应档：环境越亮暖光越弱，环境越暗暖光越显。 */
    ADAPTIVE;

    companion object {
        /** 自适应衰减系数：亮光环境（level=1）暖光保留 [1 - AMBIENT_DAMPING]。 */
        const val AMBIENT_DAMPING = 0.5f

        /** 由系统自动亮度开关状态映射环境模式：自动 = ADAPTIVE，手动 = FIXED。 */
        fun fromAuto(auto: Boolean): CandlelightAmbience = if (auto) ADAPTIVE else FIXED

        /**
         * 把基础暖光强度 [base] 按环境亮度 [ambientLevel]（0f 暗 .. 1f 亮）映射到叠层实际强度。
         * FIXED 原样返回；ADAPTIVE 下乘环境系数 `1 - AMBIENT_DAMPING * level`，结果夹回 0f..1f。
         * 入参 NaN / 无穷：base 回落缺省强度，level 回落 0f（暗环境，全量保留暖光）。
         */
        fun adapt(base: Float, mode: CandlelightAmbience, ambientLevel: Float): Float {
            val baseSafe = if (base.isFinite()) {
                base.coerceIn(CandlelightParams.MIN, CandlelightParams.MAX)
            } else {
                CandlelightParams.DEFAULT_BRIGHTNESS
            }
            val levelSafe = if (ambientLevel.isFinite()) {
                ambientLevel.coerceIn(CandlelightParams.MIN, CandlelightParams.MAX)
            } else {
                CandlelightParams.MIN
            }
            if (mode == FIXED) return baseSafe
            val factor = CandlelightParams.MAX - AMBIENT_DAMPING * levelSafe
            return (baseSafe * factor).coerceIn(CandlelightParams.MIN, CandlelightParams.MAX)
        }
    }
}

/**
 * 档位名解析（纯字符串回落规则，与 ReaderTheme.byLabel 同口径）。
 *
 * 空白串 / 未知名回落 [fallback]，不在此抛异常；命中 [candidates] 原样回传去掉首尾空白后的档位名。
 */
object CandlelightLabels {

    /** 解析持久化档位名；[candidates] 为当前合法档位名集合，[fallback] 为缺省档位。 */
    fun resolve(raw: String?, candidates: Set<String>, fallback: String): String {
        val candidate = raw?.trim().orEmpty()
        if (candidate.isEmpty()) return fallback
        return candidates.firstOrNull { it == candidate } ?: fallback
    }
}
