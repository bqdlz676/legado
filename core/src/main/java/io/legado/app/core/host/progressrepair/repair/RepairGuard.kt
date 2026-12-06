package io.legado.app.core.host.progressrepair.repair

import io.legado.app.core.host.progressrepair.detect.ProgressSnapshot

/** 修复后自检结论封闭集合。 */
enum class GuardVerdict {
    /** 位置有效，可作为修复结果落表。 */
    OK,

    /** 章序被修成负数。 */
    CHAPTER_NEGATIVE,

    /** 章序超出已知总章数上界。 */
    CHAPTER_OUT_OF_RANGE,

    /** 字符下标为负。 */
    OFFSET_NEGATIVE,

    /** 字符下标超出章内已知上界。 */
    OFFSET_OUT_OF_RANGE,
}

/**
 * 修复后自检：不能把有效进度修成越界，不能把章序修成负。
 * 纯 JVM 判定，无 IO / 无系统钟。
 */
object RepairGuard {
    /**
     * 校验一条快照是否可作为修复结果。
     *
     * @param maxChapter 已知总章数上界；<0 表示上界未知，不校验章序上界。
     * @param maxOffset 章内下标上界；<0 表示上界未知，不校验下标上界。
     * 下界（负章 / 负下标）无论上界是否已知都必须拦截。
     */
    fun check(snapshot: ProgressSnapshot, maxChapter: Int, maxOffset: Int = -1): GuardVerdict {
        if (snapshot.chapter < 0) return GuardVerdict.CHAPTER_NEGATIVE
        if (maxChapter >= 0 && snapshot.chapter >= maxChapter) return GuardVerdict.CHAPTER_OUT_OF_RANGE
        if (snapshot.charOffset < 0) return GuardVerdict.OFFSET_NEGATIVE
        if (maxOffset >= 0 && snapshot.charOffset >= maxOffset) return GuardVerdict.OFFSET_OUT_OF_RANGE
        return GuardVerdict.OK
    }

    /** 自检通过的便捷判断；其余结论一律视为不可落表。 */
    fun isValid(snapshot: ProgressSnapshot, maxChapter: Int, maxOffset: Int = -1): Boolean =
        check(snapshot, maxChapter, maxOffset) == GuardVerdict.OK
}
