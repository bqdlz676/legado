package io.legado.app.core.backup.verify.index

/**
 * 可检索备份条目（不可变纯数据）。
 *
 * 与 model 包条目的分工：model 条目按路径描述备份包内单个文件；本件按「书」归拢一次
 * 备份的检索面——书 id、书名、章数、产生时刻、分卷号、大小，供索引层按书与时间反查
 * 历史备份。本件不持摘要、不碰落盘、不读时钟。
 *
 * @param bookId 书唯一标识；同书多次备份共享同一 id。
 * @param title 书名；检索展示与同名兜底排序使用。
 * @param chapterCount 章节数；负数不是合法章数，由上游保证 ≥ 0。
 * @param createdAtMs 产生时刻（毫秒）；由接线层注入，本结构不读系统时钟。
 * @param volumeIndex 分卷号；0 表示未分卷，≥1 为卷次序号。
 * @param sizeBytes 条目字节量；负数不是合法体积，由上游保证 ≥ 0。
 */
data class BackupEntry(
    val bookId: String,
    val title: String,
    val chapterCount: Int,
    val createdAtMs: Long,
    val volumeIndex: Int,
    val sizeBytes: Long,
) {

    /** 字段自洽：id 与书名非空白，章数 / 分卷号 / 体积非负。 */
    fun isValid(): Boolean =
        bookId.isNotBlank() && title.isNotBlank() &&
            chapterCount >= 0 && volumeIndex >= 0 && sizeBytes >= 0
}
