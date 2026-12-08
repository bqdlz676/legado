package io.legado.app.core.host.pondcourtblank

import kotlin.math.isNaN

/**
 * 空态兜底汇总：类别计数、缺陷率、回收安全核对与类别标签对照。
 * 空列表返回全零确定对象，不抛异常、不返回 null。
 */
data class BlankTally(
    val counts: Map<Int, Int>,
    val total: Int,
    val defectiveCount: Int,
    val defectRate: Double
) {
    /** 某类别命中条数，未命中返回 0。 */
    fun countOf(code: Int): Int = counts[code] ?: 0
}

/** 类别标签行：码、中文名、命中条数，供报告按类别罗列。 */
data class CategoryCountRow(
    val code: Int,
    val label: String,
    val count: Int
)

/** 汇总门面：纯函数，同一份判定结果重复调用一致。 */
class BlankStats {

    /**
     * 汇总一批兜底判定。
     * 缺陷率 = 需修复的异常态条数 / 总条数；总条数为 0 时缺陷率记 0，避免除零。
     * 适用条件：列表可为空；元素均为 classify 返回的确定结果。
     */
    fun tally(verdicts: List<BlankVerdict>): BlankTally {
        val acc = HashMap<Int, Int>()
        var defective = 0
        for (v in verdicts) {
            acc[v.code] = (acc[v.code] ?: 0) + 1
            if (v.isDefective) {
                defective += 1
            }
        }
        val rate = if (verdicts.isEmpty()) 0.0 else defective.toDouble() / verdicts.size
        return BlankTally(acc.toMap(), verdicts.size, defective, rate)
    }

    /**
     * 类别标签行：按码升序罗列命中类别，未命中类别不出现。
     * 适用条件：界面层据此出分类清单；label 取自判定结果，保证与 Host 口径一致。
     */
    fun rows(verdicts: List<BlankVerdict>, host: BlankHost): List<CategoryCountRow> {
        val tally = tally(verdicts)
        return tally.counts.entries.sortedBy { it.key }.map { entry ->
            val descriptor = host.descriptor(entry.key)
            CategoryCountRow(entry.key, descriptor.label, entry.value)
        }
    }

    /**
     * 核对一批回收场景是否全部安全：非负、有限、未超封顶。
     * 为什么单独提供：界面层在批量兜底后可据此判断是否还残留需人工处理的项。
     */
    fun allRecoveredSafe(verdicts: List<BlankVerdict>): Boolean {
        return verdicts.all { safe(it.recovered) }
    }

    /** 单个回收场景安全判定：石数非负；四个浮点非负、有限、未超封顶。 */
    internal fun safe(scene: BlankScene): Boolean {
        if (scene.stones < 0) {
            return false
        }
        val doubles = listOf(scene.water, scene.corridorLength, scene.depth, scene.stayMinutes)
        return doubles.all {
            !it.isNaN() && it >= 0.0 && it <= BlankConstants.HUGE_DOUBLE
        }
    }

    /** 缺陷率档位：0 无缺陷；(0, 0.2] 轻度；(0.2, 0.5] 中度；其余重度。 */
    fun defectBand(tally: BlankTally): String {
        val rate = tally.defectRate
        return when {
            rate <= 0.0 -> "无缺陷"
            rate <= 0.2 -> "轻度"
            rate <= 0.5 -> "中度"
            else -> "重度"
        }
    }

    /** 某类别是否全部为缺陷态：空列表返回 false，避免把无样本判成有风险。 */
    fun categoryAllDefective(verdicts: List<BlankVerdict>, code: Int): Boolean {
        val matched = verdicts.filter { it.code == code }
        return matched.isNotEmpty() && matched.all { it.isDefective }
    }

    /** 指定类别的缺陷条数：只统计该类别中标记为缺陷的结果；未命中回 0。 */
    fun defectiveCountOf(verdicts: List<BlankVerdict>, code: Int): Int {
        return verdicts.count { it.code == code && it.isDefective }
    }

    /** 安全回收条数：回收场景通过 safe 核对的条数；空列表为 0。 */
    fun safeCount(verdicts: List<BlankVerdict>): Int {
        return verdicts.count { safe(it.recovered) }
    }

    /** 兜底完成率：安全回收条数 / 总条数；空列表记 0。 */
    fun recoveryRate(verdicts: List<BlankVerdict>): Double {
        if (verdicts.isEmpty()) {
            return 0.0
        }
        return safeCount(verdicts).toDouble() / verdicts.size
    }
}
