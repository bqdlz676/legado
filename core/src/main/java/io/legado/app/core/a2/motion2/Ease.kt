package io.legado.app.core.a2.motion2

/** 缓动曲线型：线性 / 先快后慢 / 先慢后快 / 回弹。 */
enum class EaseType {
    LINEAR,

    /** 先快后慢：起步斜率大，末段收敛到终点。 */
    EASE_OUT,

    /** 先慢后快：起步平缓，末段加速逼近终点。 */
    EASE_IN,

    /** 回弹：越过终点再收回，段内允许输出落在 0..1 之外。 */
    BACK,
}

/**
 * 单次缓动求值结果。
 *
 * @param type 实际采用的曲线型；未知型回退线性后这里记 LINEAR，assumed 留痕
 * @param progress 钳到 0..1 后的进度；越界原始进度不保留
 * @param value 曲线输出值；回弹型可能超出 0..1
 * @param clamped 原始进度越过 0..1 被钳回
 * @param assumed 曲线型名无法识别，按线性兜底；兜底决策留痕供上层回查
 */
data class EaseEvaluation(
    val type: EaseType,
    val progress: Double,
    val value: Double,
    val clamped: Boolean,
    val assumed: Boolean,
)

/**
 * 缓动曲线求值器：四型曲线 + 进度钳制 + 未知型兜底。
 *
 * 为什么未知型回退线性而不是报错：动效装配端可能传入主题或历史遗留的曲线名，
 * 求值链在播放期不宜因名字不识而中断；回退线性保证动效仍可播放，assumed 标记
 * 把"这里退过底"暴露给统计与上层复核。
 */
object Eases {

    /** 回弹曲率系数：标准 easeOutBack 的 c1；c3 = c1 + 1 由本件内联推算。 */
    private const val BACK_C1: Double = 1.70158

    /**
     * 按曲线型求值；进度越界钳到 0..1 并标 clamped。
     */
    fun evaluate(type: EaseType, progress: Double): EaseEvaluation {
        val clamped = progress < 0.0 || progress > 1.0
        val p = progress.coerceIn(0.0, 1.0)
        return EaseEvaluation(
            type = type,
            progress = p,
            value = curve(type, p),
            clamped = clamped,
            assumed = false,
        )
    }

    /**
     * 按曲线型名求值；名字不识则回退线性并标 assumed。
     *
     * @param name 曲线型名；大小写与首尾空白不敏感
     * @param progress 动画进度
     */
    fun evaluateNamed(name: String, progress: Double): EaseEvaluation {
        val type = parse(name)
        if (type == null) {
            return evaluate(EaseType.LINEAR, progress).copy(assumed = true)
        }
        return evaluate(type, progress)
    }

    /**
     * 纯曲线取值：不做钳制与标记，供批量采样逐点复用。
     *
     * @param type 曲线型
     * @param progress 假定已落在 0..1 的进度
     */
    fun curve(type: EaseType, progress: Double): Double = when (type) {
        EaseType.LINEAR -> progress
        EaseType.EASE_OUT -> 1.0 - (1.0 - progress) * (1.0 - progress) * (1.0 - progress)
        EaseType.EASE_IN -> progress * progress * progress
        EaseType.BACK -> {
            val c3 = BACK_C1 + 1.0
            val x = progress - 1.0
            1.0 + c3 * x * x * x + BACK_C1 * x * x
        }
    }

    /** 名字到曲线型的别名映射；不识返回 null，由调用方走兜底口径。 */
    private fun parse(name: String): EaseType? = when (name.trim().lowercase()) {
        "linear", "line" -> EaseType.LINEAR
        "ease_out", "out", "easeout" -> EaseType.EASE_OUT
        "ease_in", "in", "easein" -> EaseType.EASE_IN
        "back", "rebound" -> EaseType.BACK
        else -> null
    }
}
