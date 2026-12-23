package io.legado.app.core.covercolor.sample

/**
 * 像素采样步长计算器：在总像素数与目标采样数之间求整除步长。
 * 适用条件：纯 JVM 无 IO；输入非法（total/target<=0）退化为步长 1，保证全量回退不崩。
 */
object PixelSampler {

    /** 返回每隔多少像素取一个；total<=0 或 target<=0 时回 1，避免除零与空数据误判。 */
    fun stride(total: Int, target: Int): Int {
        if (total <= 0 || target <= 0) return 1
        val ratio = total / target
        return if (ratio < 1) 1 else ratio
    }
}
