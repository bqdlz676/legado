package io.legado.app.help.candlelight

import kotlin.math.roundToInt

/**
 * 烛光圈调参内核（纯 JVM，零 Android / Compose 依赖）—— 补 [CandlelightParams] 缺的
 * 「可调 + 可存 + 可门禁」三件事。
 *
 * 为什么要有本件：[CandlelightParams] 只有 `normalize()` 一个归一化入口，渲染层
 * （`CandlelightOverlay.toCandlelightParams()`）**只喂 DEFAULT_\* 常量**，于是三个参数
 * 事实上是写死的 —— 用户看到的是「有一层固定暖光」，不是「可调的亮度 / 暖度 / 暗角」。
 *
 * 边界：
 *  - 不新增数据类、不改 [CandlelightParams] 字段（冻结口径保留）；
 *  - 不读 SharedPreferences、不碰 Context / Canvas；
 *  - 所有出参都经 [CandlelightParams.normalize]，故本件任何入口都不会产出越界值。
 */
object CandlelightTuning {

    /** 单轴步进：面板 ± 一次走 0.1（10 档手感，够细又不至于点 20 次才到位）。 */
    const val STEP: Float = 0.1f

    /** 参数轴下限 / 上限（与 [CandlelightParams.MIN] / [MAX] 同源，不另立口径）。 */
    const val AXIS_MIN: Float = CandlelightParams.MIN
    const val AXIS_MAX: Float = CandlelightParams.MAX

    /**
     * 主题门禁：把用户参数套到当前 [theme] 的开关上。
     *
     * @param candlelightOn 主题是否带烛光（纸白 / 护眼 / 烛光档 = true，暗色 / 纯黑 = false）。
     * @param vignetteOn    主题是否带暗角；false 时只把暗角归零，暖光保留。
     *
     * 语义：
     *  - `candlelightOn == false` → 整层关闭（[CandlelightParams.disabled]），渲染层零开销；
     *  - `candlelightOn == true` → 开启，且 `vignetteOn == false` 时暗角归 0（暖光仍在）。
     *
     * 这条门禁修的是旧实现的真实缺陷：旧 `toCandlelightParams()` 只在 CANDLELIGHT 档开启，
     * 纸白 / 护眼虽在 [ReaderTheme] 与规格里写明「烛光 + 暗角 ON」，实际一点光都没有。
     */
    fun gate(
        params: CandlelightParams,
        candlelightOn: Boolean,
        vignetteOn: Boolean,
    ): CandlelightParams {
        // 两个"关"的来源都必须被尊重：①主题不带烛光（暗色 / 纯黑）；②参数自己带 enabled=false
        // （旧版本存过 `e0,...`、或调用方显式传入 disabled()）。只判主题会在 ② 上把关闭态
        // 悄悄"复活"成开启（W17 发现的一致性漏洞 L2），所以这里必须合取。
        if (!candlelightOn || !params.enabled) return CandlelightParams.disabled()
        return CandlelightParams.normalize(
            enabled = true,
            brightness = params.brightness,
            warmth = params.warmth,
            vignette = if (vignetteOn) params.vignette else AXIS_MIN,
            grain = params.grain,
        )
    }

    /**
     * 环境光下的实际暖光强度：直通基线模型 [CandlelightAmbience.adapt]，不在本件另写衰减公式。
     *
     * 只衰减 **brightness（中心暖光强度）**，不动 warmth（色温偏向）：warmth 是色温不是
     * 强度，亮光下若再压 warm，会把画面往冷金 / 古铜推，冷光反而更刺眼；暗角、颗粒同理
     * 与环境光无关，保持原样。
     *
     * @param params      已归一化的烛光参数，取其 [CandlelightParams.brightness] 作基础强度。
     * @param ambience    环境模式：FIXED 不衰减，ADAPTIVE 随环境亮度反向调制。
     * @param ambientLevel 环境亮度 0f 暗 .. 1f 亮；NaN / 无穷由基线模型回落暗环境档。
     */
    fun effectiveBrightness(
        params: CandlelightParams,
        ambience: CandlelightAmbience,
        ambientLevel: Float,
    ): Float = CandlelightAmbience.adapt(params.brightness, ambience, ambientLevel)

    /**
     * 带环境光的主题门禁：先套 [gate] 开关 / 暗角门禁，再按环境档把亮度换成实际强度。
     *
     * 语义：
     *  - `candlelightOn == false` → 直接返回 [CandlelightParams.disabled]，不白算亮度（整层零开销）；
     *  - 否则在门禁结果上把 brightness 换成 [effectiveBrightness] 的返回值，warmth / vignette / grain
     *    不随环境光改变，最后再过一次 [CandlelightParams.normalize] 夹回 0..1。
     */
    fun gateWithAmbience(
        params: CandlelightParams,
        candlelightOn: Boolean,
        vignetteOn: Boolean,
        ambience: CandlelightAmbience,
        ambientLevel: Float,
    ): CandlelightParams {
        if (!candlelightOn) return CandlelightParams.disabled()
        val gated = gate(params, candlelightOn, vignetteOn)
        // gated.enabled 为假 = 参数自己带关闭（旧 `e0,...` / 调用方传 disabled()）：
        // 这里不能再 `enabled = true` 把它复活，否则"关"会失效（与 gate 同一口径）。
        if (!gated.enabled) return CandlelightParams.disabled()
        return CandlelightParams.normalize(
            enabled = true,
            brightness = effectiveBrightness(gated, ambience, ambientLevel),
            warmth = gated.warmth,
            vignette = gated.vignette,
            grain = gated.grain,
        )
    }

    /**
     * 系统自动亮度开关 → 环境模式：自动 = ADAPTIVE，手动 = FIXED（直通基线 [CandlelightAmbience.fromAuto]）。
     * 宿主接线时读系统自动亮度状态，一行传入即可。
     */
    fun ambienceFromAuto(auto: Boolean): CandlelightAmbience = CandlelightAmbience.fromAuto(auto)

    /** 取某轴当前值。 */
    fun valueOf(params: CandlelightParams, axis: CandlelightAxis): Float = when (axis) {
        CandlelightAxis.BRIGHTNESS -> params.brightness
        CandlelightAxis.WARMTH -> params.warmth
        CandlelightAxis.VIGNETTE -> params.vignette
    }

    /** 绝对设定某轴（夹回 0..1，非法值回落该轴缺省档）。 */
    fun withAxis(params: CandlelightParams, axis: CandlelightAxis, value: Float): CandlelightParams {
        val fallback = when (axis) {
            CandlelightAxis.BRIGHTNESS -> CandlelightParams.DEFAULT_BRIGHTNESS
            CandlelightAxis.WARMTH -> CandlelightParams.DEFAULT_WARMTH
            CandlelightAxis.VIGNETTE -> CandlelightParams.DEFAULT_VIGNETTE
        }
        val safe = if (value.isFinite()) value.coerceIn(AXIS_MIN, AXIS_MAX) else fallback
        return CandlelightParams.normalize(
            enabled = params.enabled,
            brightness = if (axis == CandlelightAxis.BRIGHTNESS) safe else params.brightness,
            warmth = if (axis == CandlelightAxis.WARMTH) safe else params.warmth,
            vignette = if (axis == CandlelightAxis.VIGNETTE) safe else params.vignette,
            grain = params.grain,
        )
    }

    /** 单轴步进；到边界停住，不绕回、不抛异常。 */
    fun stepAxis(
        params: CandlelightParams,
        axis: CandlelightAxis,
        delta: Float = STEP,
    ): CandlelightParams = withAxis(params, axis, valueOf(params, axis) + delta)

    /**
     * 持久化裸串：`e1,b600,w500,v500,g250`（千分整数，locale 无关、无浮点尾数）。
     * [CandlelightParams.enabled] 一并存：关着关掉再接回来，不该在重启后自己亮起来。
     */
    fun encode(params: CandlelightParams): String = buildString {
        append("e").append(if (params.enabled) 1 else 0)
        append(",b").append(permille(params.brightness))
        append(",w").append(permille(params.warmth))
        append(",v").append(permille(params.vignette))
        append(",g").append(permille(params.grain))
    }

    /**
     * 裸串解析；**没存过 / 认不出**一律返回 null（由调用方决定回落哪一档），
     * 不把「解析失败」伪装成「用户选过默认值」。
     */
    fun decode(raw: String?): CandlelightParams? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        var enabled = true
        var brightness = CandlelightParams.DEFAULT_BRIGHTNESS
        var warmth = CandlelightParams.DEFAULT_WARMTH
        var vignette = CandlelightParams.DEFAULT_VIGNETTE
        var grain = CandlelightParams.DEFAULT_GRAIN
        var hit = false
        text.split(',', ';', '-', '|').forEach { token ->
            val item = token.trim().lowercase()
            if (item.length < 2) return@forEach
            // 千分整数只认 ASCII 数字：toIntOrNull 底层走 java.lang.Character.digit，
            // 会接受 Unicode 十进制数字（含全角 ０-９），全角串必须回落 null，
            // 不能被当成"用户存过的值"。
            val digits = item.substring(1)
            if (digits.isEmpty() || digits.any { it !in '0'..'9' }) return@forEach
            val number = digits.toIntOrNull() ?: return@forEach
            // 只有「认得的轴」才算命中：未知轴（x700 / 乱码键）不能把 hit 置真，
            // 否则一条全是垃圾的串会伪装成"用户选过默认值"，与"认不出返回 null"的口径冲突。
            when (item[0]) {
                'e' -> {
                    enabled = number != 0
                    hit = true
                }
                'b' -> {
                    brightness = number / 1000f
                    hit = true
                }
                'w' -> {
                    warmth = number / 1000f
                    hit = true
                }
                'v' -> {
                    vignette = number / 1000f
                    hit = true
                }
                'g' -> {
                    grain = number / 1000f
                    hit = true
                }
                else -> Unit
            }
        }
        if (!hit) return null
        return CandlelightParams.normalize(enabled, brightness, warmth, vignette, grain)
    }

    /** 面板「一键到位」三档：夜读（暗而收敛）/ 标准（缺省）/ 浓烛（亮而压角）。 */
    val PRESETS: List<CandlelightPreset> = listOf(
        CandlelightPreset("夜读", CandlelightParams.normalize(true, 0.25f, 0.25f, 0.70f, 0.15f)),
        CandlelightPreset(
            "标准",
            CandlelightParams.normalize(
                true,
                CandlelightParams.DEFAULT_BRIGHTNESS,
                CandlelightParams.DEFAULT_WARMTH,
                CandlelightParams.DEFAULT_VIGNETTE,
                CandlelightParams.DEFAULT_GRAIN,
            ),
        ),
        CandlelightPreset("浓烛", CandlelightParams.normalize(true, 0.85f, 0.75f, 0.85f, 0.40f)),
    )

    /** 档位名 → 参数；未知档回落「标准」，不抛异常。 */
    fun presetOf(name: String?): CandlelightParams {
        val key = name?.trim().orEmpty()
        return PRESETS.firstOrNull { it.name == key }?.params ?: PRESETS[1].params
    }

    /** 缺省参数（= 旧渲染层写死的那一组，保证观感不跳变）。 */
    val DEFAULT: CandlelightParams get() = PRESETS[1].params

    private fun permille(value: Float): Int =
        (value.coerceIn(AXIS_MIN, AXIS_MAX) * 1000f).roundToInt()
}

/**
 * 三轴枚举：面板行 / 步进 / 裸串共用，避免各处散落字符串。
 *
 * 语义取自 [CandlelightParams] 字段注释，不另造含义：
 *  - [BRIGHTNESS] 中心暖光强度（0 暗 .. 1 亮）；
 *  - [WARMTH] 暖光色温偏向（0 暖金 .. 1 古铜）；
 *  - [VIGNETTE] 右下暗角压暗强度（0 无 .. 1 最深）。
 */
enum class CandlelightAxis {
    BRIGHTNESS,
    WARMTH,
    VIGNETTE,
}

/** 预设档（名字 + 参数），面板直接遍历。 */
data class CandlelightPreset(
    val name: String,
    val params: CandlelightParams,
)
