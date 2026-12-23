package io.legado.app.core.shelf.spine.grain

/**
 * 纹理颗粒 · 常量档（纯 JVM，零 Android / ui / 系统钟依赖）。
 * 为什么集中在本件：满档书龄、分量权重、默认分类都是可调口径，集中一处便于单测反例回源；
 * 本件只载不可变数值，不做强度计算。
 */
object SpineGrainConstants {

    /** 满档书龄（毫秒）：书龄达到此值年龄分量取 1；约一年，旧书纹理分量趋于饱和。 */
    const val REF_AGE_MS: Long = 365L * 24L * 60L * 60L * 1000L

    /** 年龄分量权重：强度 = 年龄分量 × 此权重 + 分类分量 × [CATEGORY_WEIGHT]。 */
    const val AGE_WEIGHT: Float = 0.6f

    /** 分类分量权重：与年龄权重之和为 1，保证加权后强度不越出 0..1。 */
    const val CATEGORY_WEIGHT: Float = 0.4f

    /** 空白分类回落键：分类 null / 空白折叠后归入此键，同类去重按此键归并。 */
    const val DEFAULT_CATEGORY: String = "未分类"

    /** 分类哈希乘数：31 为字符串散列常用奇乘数，打散相邻字符；纯整型位运算，确定性可复现。 */
    const val CATEGORY_HASH_MULTIPLIER: Long = 31L
}
