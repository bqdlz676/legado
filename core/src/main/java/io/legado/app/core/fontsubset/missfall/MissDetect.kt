package io.legado.app.core.fontsubset.missfall

/**
 * 缺字检测：码位集对照覆盖表，挑出未覆盖码位（纯 JVM，确定性）。
 *
 * 〔规则〕
 *  - 覆盖表按码位集合判定；检测不读时钟、不打日志、不引入随机源。
 *  - 未覆盖清单保持输入次序；升序归并由裁决件负责，本件只做集合划分。
 *  - 空码位集不由本件判非法；调用门面先做空集闸，本件报告 allMissing 恒为假。
 */
object MissDetect {

    /**
     * 检测回执（不可变）。
     *
     * @property covered 被覆盖的码位，保持输入次序。
     * @property missing 未覆盖的码位，保持输入次序。
     * @property missingCount 未覆盖个数，恒等于 [missing] 长度。
     * @property allMissing 非空输入且零覆盖时为真；空输入不为真。
     */
    data class MissReport(
        val covered: List<Int>,
        val missing: List<Int>,
        val missingCount: Int,
        val allMissing: Boolean,
    )

    /** 对照覆盖表划分命中 / 未命中；两次同输入结果逐位一致。 */
    fun detect(codepoints: List<Int>, covered: Set<Int>): MissReport {
        val hit = codepoints.filter { it in covered }
        val miss = codepoints.filterNot { it in covered }
        return MissReport(
            covered = hit,
            missing = miss,
            missingCount = miss.size,
            allMissing = codepoints.isNotEmpty() && hit.isEmpty(),
        )
    }
}
