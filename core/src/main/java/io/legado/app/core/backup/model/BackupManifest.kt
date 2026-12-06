package io.legado.app.core.backup.model

/**
 * 备份清单：一份备份包的元信息与全部条目，是恢复校验与恢复排序的期望基线。
 *
 * 为什么清单与条目分离：条目列表可能很长，清单头（版本、生成时间、应用版本）要能在
 * 不展开正文的情况下先读出来核对兼容性；纯数据结构，不碰时钟、不碰落盘。
 *
 * @param version 清单格式版本；恢复侧据此判断能否解析。
 * @param createdAtMs 生成时间戳（毫秒）；由接线层注入，本结构不读系统时钟。
 * @param appVersion 生成这份备份的应用版本号，仅留痕展示。
 * @param entries 清单内条目；顺序不参与语义，统计方法内部自行归组。
 */
data class BackupManifest(
    val version: Int,
    val createdAtMs: Long,
    val appVersion: String,
    val entries: List<BackupEntry>,
) {

    /** 清单内全部条目字节量之和；空清单返回 0。 */
    fun totalBytes(): Long = entries.sumOf { it.sizeBytes }

    /** 按类别归组计数：类别 → 条目数；未出现的类别不出现在结果里。 */
    fun byCategory(): Map<BackupCategory, Int> =
        entries.groupingBy { it.category }.eachCount()
}
