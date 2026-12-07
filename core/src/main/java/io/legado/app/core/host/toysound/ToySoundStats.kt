package io.legado.app.core.host.toysound

/** 兜底批次计票：七类件数、合法件数与各类说明条目。 */
data class FallbackTally(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val counts: Map<FallbackKind, Int>,
    val messages: Map<FallbackKind, String>
)

/**
 * 兜底统计主机。
 * 为什么独立成层：兜底判定在 Host，计票分布在 Stats；
 * 七类槽位固定建键，空批次也返回完整槽位表，渲染层无需补空。
 */
class ToySoundStats {

    /** 计票入口：合法件与非法件分列，类别桶七类全建键。 */
    fun tally(results: List<SoundResult>): FallbackTally {
        val bucket = HashMap<FallbackKind, Int>()
        for (kind in FallbackKind.entries) {
            bucket[kind] = 0
        }
        for (result in results) {
            bucket[result.kind] = (bucket[result.kind] ?: 0) + 1
        }
        val valid = results.count { it.valid }
        return FallbackTally(
            total = results.size,
            validCount = valid,
            invalidCount = results.size - valid,
            counts = bucket.toMap(),
            messages = slotDescriptions()
        )
    }

    /** 指定类别件数；无件返回零。 */
    fun countKind(results: List<SoundResult>, kind: FallbackKind): Int {
        return results.count { it.kind == kind }
    }

    /** 正常件占比：空批次返回零，不除零。 */
    fun normalFraction(results: List<SoundResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val valid = results.count { it.valid }
        return valid.toDouble() / results.size.toDouble()
    }

    /** 七类槽位固定说明：供兜底界面逐槽位取文案，口径唯一。 */
    fun slotDescriptions(): Map<FallbackKind, String> {
        return mapOf(
            FallbackKind.NORMAL to "参数落在工艺区间的正常哨体",
            FallbackKind.EMPTY_BODY to "空哨体：无腔无壁",
            FallbackKind.ZERO_WALL to "零壁厚：腔体无壁",
            FallbackKind.NEGATIVE_VOLUME to "负哨腔容积：读数有误",
            FallbackKind.ALL_NAN to "参数全非有限数",
            FallbackKind.HUGE to "参数超上限的极巨件",
            FallbackKind.TINY to "参数低于下限的极微件"
        )
    }

    /** 非法件清单标识：返回各类出现次数的有序描述，供日志排查。 */
    fun describeInvalid(results: List<SoundResult>): List<String> {
        return results.filter { !it.valid }.map { "${it.kind}: ${it.message}" }
    }
}
