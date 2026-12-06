package io.legado.app.core.backup.model

/**
 * 一次备份的执行计划：待写条目列表 + 两个编排开关。
 *
 * @param entries 计划内条目；构造方已按路径去重、排序，本结构不再二次整理。
 * @param includeCovers 是否纳入封面条目；false 时条目列表里本就不应再有 Covers。
 * @param compress 接线层是否压缩；本结构只据此做体积估算，不自带压缩算法。
 */
data class BackupPlan(
    val entries: List<BackupEntry>,
    val includeCovers: Boolean,
    val compress: Boolean,
) {

    /**
     * 估算备份体积。
     *
     * 压缩开启时按 [COMPRESS_RATIO] 系数折算并向下取整；关闭时返回原始字节量。
     * 估算只用于超限守卫与进度展示，不代表落盘真实大小，禁把估算值当校验基线。
     */
    fun estimatedBytes(): Long {
        val raw = entries.sumOf { it.sizeBytes }
        return if (compress) (raw * COMPRESS_RATIO).toLong() else raw
    }

    companion object {
        /** 压缩估算系数：文本类内容压缩比的保守兜底值；改动只影响估算，不影响校验口径。 */
        const val COMPRESS_RATIO: Double = 0.6
    }
}
