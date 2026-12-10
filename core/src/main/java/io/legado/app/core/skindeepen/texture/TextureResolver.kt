package io.legado.app.core.skindeepen.texture

import kotlin.math.max
import kotlin.math.min

/**
 * 材质叠加参数解析内核：按皮肤标识确定性散列，派生纸纹 / 绢纹 / 墨晕的透明度与颗粒强度。
 *
 * 〔散列口径〕FNV-1a 32 位（UTF-16 码元序列），同标识恒定出同参；类别位通过
 *  ordinal 乘黄金比例常数混入两个独立 32 位字，透明度与颗粒强度各取一个均匀 0..1 小数。
 *  不引 `java.util.Random` / 系统时钟 / 随机源，纯函数可复现。
 *
 * 〔钳位口径〕opacity / grain 先落到各自建议区间，再统一钳 [0,1]；散列小数即便偏移
 * 也不会出 0..1 之外的叠加参数。
 *
 * 〔边界〕标识折叠空白后为空时，回落到默认种子并在 [SkinTexture.fallback] 留痕，
 * 不留空材质轮廓；时刻戳由调用方传入 `nowMs: Long`，内核不读系统钟。
 */
object TextureResolver {

    /** FNV-1a 初始 basis（32 位）。 */
    // 0x811c9dc5 超 Int 正值域，按 32 位补码落成有符号十进制初值，散列口径不变。
    private const val FNV_BASIS: Int = -2128831035

    /** FNV-1a 质数（32 位）。 */
    private const val FNV_PRIME: Long = 0x01000193L

    /** 32 位无符号归一化分母；散列字归一到 [0,1] 用。 */
    private const val UNSIGNED_MAX: Double = 4294967295.0

    /** 透明度建议区间下界；纸纹类底纹不压到全透，保留可察觉的饰面。 */
    private const val OPACITY_MIN: Double = 0.15

    /** 透明度建议区间上界；强调块也不全盖住下层底色。 */
    private const val OPACITY_MAX: Double = 0.90

    /** 颗粒强度建议区间下界；再疏也留一丝纤维质感。 */
    private const val GRAIN_MIN: Double = 0.10

    /** 颗粒强度建议区间上界；颗粒最显时不顶到 1，避免噪点盖住文字。 */
    private const val GRAIN_MAX: Double = 0.90

    /** 标识空白时的兜底种子；与正式标识同口径散列，保证兜底轮廓稳定。 */
    const val FALLBACK_SEED: String = "default-skin"

    /**
     * 解析入口：皮肤标识 + 时刻戳 → 材质轮廓。
     *
     * @param skinId 皮肤标识；折叠空白后为空走 [FALLBACK_SEED] 兜底
     * @param nowMs 调用方传入的当前时刻毫秒；内核不读系统钟
     */
    fun resolve(skinId: String, nowMs: Long): SkinTexture {
        val folded = skinId.trim()
        val fallback = folded.isEmpty()
        val seed = if (fallback) FALLBACK_SEED else folded
        val hash = fnv1a(seed)

        val params = TextureKind.values().map { kind ->
            val h1 = hash xor (kind.ordinal * 0x9E3779B9.toInt())
            val h2 = hash.rotateLeft(kind.ordinal + 1) xor (kind.ordinal * 0x85EBCA6B.toInt())
            val opacity = scale(unsigned(h1), OPACITY_MIN, OPACITY_MAX)
            val grain = scale(unsigned(h2), GRAIN_MIN, GRAIN_MAX)
            TextureParams(
                kind = kind,
                opacity = clamp01(opacity),
                grain = clamp01(grain),
                seedKey = seed,
            )
        }

        return SkinTexture(
            skinId = folded,
            resolvedAt = nowMs,
            fallback = fallback,
            params = params,
        )
    }

    /** 轮廓留痕：种子字符数 / 类别数 / 是否兜底，供统计与测试回源。 */
    fun trace(profile: SkinTexture): Trace = Trace(
        seedChars = profile.params.firstOrNull()?.seedKey?.length ?: 0,
        kindCount = profile.params.size,
        fallback = profile.fallback,
    )

    /** FNV-1a 32 位散列；码元逐字符混入，乘法按 2^32 取模。 */
    private fun fnv1a(text: String): Int {
        var hash = FNV_BASIS
        for (ch in text) {
            hash = hash xor ch.code
            hash = ((hash.toLong() and 0xFFFFFFFFL) * FNV_PRIME and 0xFFFFFFFFL).toInt()
        }
        return hash
    }

    /** 32 位有符号字转无符号 [0, 2^32-1]；负数补码高位按掩码清掉。 */
    private fun unsigned(word: Int): Double = (word.toLong() and 0xFFFFFFFFL) / UNSIGNED_MAX

    /** 散列小数落到建议区间；min > max 时由调用方保证，本件不二次交换。 */
    private fun scale(unit: Double, min: Double, max: Double): Double = min + (max - min) * unit

    /** 统一 [0,1] 钳位；叠加参数越界不进渲染层。 */
    private fun clamp01(value: Double): Double = max(0.0, min(1.0, value))
}
