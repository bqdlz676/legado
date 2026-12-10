package io.legado.app.help.candlelight

import kotlin.math.roundToInt

/**
 * 烛光面板的**读屏文案内核**（纯 JVM，无 Compose 依赖）。
 *
 * 为什么单独抽一层：Compose 语义只能在真机 / androidTest 里断言，本仓没有 androidTest 目录，
 * 为让"读屏念什么"也可被 JVM 单测钉住（CI 能红），把所有会被 TalkBack 念出来的字符串
 * 收在这里，面板只负责把它们塞进 `contentDescription` / `stateDescription`。
 *
 * 口径（与 `D20CandlePanel` 一一对应）：
 * - 读数：轴名 + 显示值（0..100），不带单位，避免"亮度 60 %"这类误导（亮度不是百分比亮度）；
 * - ± 键：轴名 + 减/加 + 步进量（步进 0.1 → 读数 10）；
 * - 预设：档名（选中时后缀「· 已选」）；
 * - 环境光：前缀「环境光」+ 档名（选中时后缀「· 已选」）；
 * - 停用：`disabled()` 之外再给一句原因，**不静默置灰**。
 */
object CandleA11y {

    /** 读数节点：`亮度 60`。 */
    fun axisValue(label: String, value: Float): String = "$label ${displayValue(value)}"

    /** 读数取值范围（`stateDescription`）：三轴同口径 0..100。 */
    const val RANGE: String = "范围 0 到 100"

    /** 显示值：0..1 折 0..100 整数，与面板可见数字同一算法。 */
    fun displayValue(value: Float): Int = (value.coerceIn(0f, 1f) * 100f).roundToInt()

    /** ± 键：`亮度减 10` / `亮度加 10`。步进 = [CandlelightTuning.STEP]（0.1 → 10）。 */
    fun axisStep(label: String, delta: Float): String {
        val amount = (kotlin.math.abs(delta) * 100f).roundToInt()
        val verb = if (delta < 0f) "减" else "加"
        return "$label$verb $amount"
    }

    /** 预设档：`夜读 · 已选` / `夜读`。 */
    fun preset(name: String, selected: Boolean): String =
        if (selected) "$name · 已选" else name

    /** 复原：说明改的是什么，不只念「复原」。 */
    const val RESET: String = "复原三参数为默认值"

    /** 环境光档：`环境光 固定 · 已选` / `环境光 固定`。 */
    fun ambience(name: String, selected: Boolean): String =
        if (selected) "环境光 $name · 已选" else "环境光 $name"

    /**
     * 停用原因（`stateDescription`）：必须与面板 hint 同口径。
     * - 整层关闭（暗色 / 纯黑 / 无烛光主题）：暖光与暗角都不生效；
     * - 仅暗角不生效：主题不带暗角；
     * - 可用：null（不设 stateDescription，免得念一句无意义的话）。
     */
    fun disabledReason(
        label: String,
        candleOn: Boolean,
        showVignette: Boolean,
        axis: CandlelightAxis?,
        candleEnabled: Boolean = true,
    ): String? = when {
        !candleOn -> "已停用，$label 主题已关烛光与暗角"
        // 第 7 波 D57：面板加了总开关，关掉时轴行也要停用 —— 但原因与"主题关了"不同，
        // 必须分开念，否则用户会以为主题坏了而不是自己把开关关了。
        !candleEnabled -> "已停用，烛光开关已关闭"
        axis == CandlelightAxis.VIGNETTE && !showVignette -> "已停用，$label 主题不带暗角"
        else -> null
    }

    /**
     * 到边界说明：只有真到端点才说，避免每按一次都念一句。
     * `已到最小值` / `已到最大值` / null。
     */
    fun boundReason(value: Float): String? = when {
        value <= 0f -> "已到最小值"
        value >= 1f -> "已到最大值"
        else -> null
    }

    /**
     * ± 键专用：停用原因优先，否则只报**该方向**的边界（减键报下限、加键报上限）。
     * 为什么不能复用 [stateReason]：加键在 value=0 时是可用且该念「加」，若把
     * 「已到最小值」挂上去，读屏会把一个可点的加键念成已到下限。
     */
    fun keyStateReason(
        label: String,
        candleOn: Boolean,
        showVignette: Boolean,
        axis: CandlelightAxis?,
        value: Float,
        delta: Float,
        candleEnabled: Boolean = true,
    ): String? {
        disabledReason(label, candleOn, showVignette, axis, candleEnabled)?.let { return it }
        if (!candleOn) return null
        return if (delta < 0f) {
            if (value <= 0f) "已到最小值" else null
        } else {
            if (value >= 1f) "已到最大值" else null
        }
    }

    /** 停用原因与边界原因合成一句（都为空则 null）。 */
    fun stateReason(
        label: String,
        candleOn: Boolean,
        showVignette: Boolean,
        axis: CandlelightAxis?,
        value: Float,
        candleEnabled: Boolean = true,
    ): String? {
        val disabled = disabledReason(label, candleOn, showVignette, axis, candleEnabled)
        if (disabled != null) return disabled
        return boundReason(value)
    }

    /** 总开关（第 7 波 D57）：名字只说"这是什么"，开关状态走 stateDescription。 */
    const val CANDLE_SWITCH: String = "烛光开关"

    /**
     * 总开关的状态句：停用（主题本身不显示烛光）优先，其次开 / 关。
     * 不用"已选 / 未选"，因为开关不是单选组，用"已开启 / 已关闭"更贴近读屏习惯。
     */
    fun switchState(on: Boolean, usable: Boolean, label: String): String = when {
        !usable -> "已停用，$label 主题不显示烛光"
        on -> "已开启"
        else -> "已关闭"
    }

    /**
     * 面板唯一一条提示（第 7 波 D54）。**互斥**：任何状态组合只返回一句，null 表示无需提示。
     *
     * 为什么要收成一条：面板高度是稀缺资源 —— 6.1" 手机半屏视口只有 ≈336dp，而面板本身
     * 367dp 起（`入口可达与首屏.md`），每多一条小字就少露一根轴。
     *
     * 顺序即优先级：主题整层关闭 > 总开关关闭 > 缺暗角 > 自适应 > 常规方向说明。
     *
     * **长度纪律（第 12 波 D88）**：11sp、1dp≈1em 时内容宽 288dp ≈ **26.2em 单行**。
     * 主题关与自适应两句原长 27.7em / 29.0em，在 320dp 上要折 2 行、在 2.0× 字体下折 3 行
     * （块高 87.9dp ≈ 两行轴行）—— 半屏首屏本来就看不全（未闭合 #17），提示行不许再涨。
     * 故两句各砍掉一处冗余修饰，压到 24em 内；**句数不变（仍只出一条）、语义不变**。
     * 只看原始字段（不含 Compose 类型），故可被 JVM 单测钉住。
     */
    fun panelHint(
        themeLabel: String,
        showCandlelight: Boolean,
        switchOn: Boolean,
        showVignette: Boolean,
        adaptive: Boolean,
    ): String? = when {
        !showCandlelight -> "$themeLabel 主题已关烛光，切到纸白 / 护眼 / 烛光即生效"
        !switchOn -> "烛光已关闭；关掉会复位三轴，点预设或拨开关即回标准档"
        !showVignette -> "$themeLabel 主题不带暗角，暗角参数在该主题下不生效"
        adaptive -> "自适应：越亮暖光越弱；亮度只压暗，暗角只压右下角"
        else -> "亮度只让暖光更浓（略压暗、不会更亮）；暗角只压右下角"
    }
}
