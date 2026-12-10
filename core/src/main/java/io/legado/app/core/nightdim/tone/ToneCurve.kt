package io.legado.app.core.nightdim.tone

/**
 * 夜间调光三通道纯数值曲线；三通道统一 0..100，与系统亮度/色温 API 完全解耦。
 *
 * 主构造器私有：只接收已夹紧的终值；对外构造统一走 companion 的 invoke 工厂，
 * 工厂先逐通道过 [clamp100] 再构造，保留 `ToneCurve(brightness, warmth, contrast)` 调用写法。
 */
data class ToneCurve private constructor(
    /** 亮度档位 0..100：0 全黑、100 原值。 */
    val brightness: Int,

    /** 暖色温偏移 0..100：越高越偏暖黄。 */
    val warmth: Int,

    /** 对比度增益档位 0..100：压暗后用于维持字边清晰。 */
    val contrast: Int
) {
    companion object {
        /** 把任意整数夹到 0..100；所有外部数值进入曲线前先过这道闸，避免脏值越界。 */
        fun clamp100(v: Int): Int = if (v < 0) 0 else if (v > 100) 100 else v

        /** 公开构造入口：逐通道夹紧到 0..100 后再构造曲线；脏值不进入对象字段。 */
        operator fun invoke(brightness: Int, warmth: Int, contrast: Int): ToneCurve =
            ToneCurve(clamp100(brightness), clamp100(warmth), clamp100(contrast))
    }
}
