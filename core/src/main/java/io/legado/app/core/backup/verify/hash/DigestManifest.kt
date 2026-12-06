package io.legado.app.core.backup.verify.hash

/**
 * 条目路径 → 摘要的不可变清单（校验期望基线）。
 *
 * 为什么不可变：清单是恢复校验的期望侧，校验过程中不得被就地改写；重复路径在构造期
 * 一次性判定并留痕，校验阶段只做查询，不再做去重裁决。
 *
 * @param entries 路径到摘要的映射；摘要为构造期算定的字节快照，调用方不得回改数组。
 * @param duplicatePaths 源记录里出现两次及以上的路径；重复路径保留先出现的那条摘要。
 */
class DigestManifest private constructor(
    private val entries: Map<String, ByteArray>,
    val duplicatePaths: Set<String>,
) {

    /** 清单内路径数。 */
    fun size(): Int = entries.size

    /** 路径是否登记在册。 */
    fun contains(path: String): Boolean = entries.containsKey(path)

    /** 取路径摘要副本；未登记返回 null。返回拷贝，外部改不到清单内字节。 */
    fun digestOf(path: String): ByteArray? = entries[path]?.copyOf()

    /** 全部登记路径（顺序不参与语义）。 */
    fun paths(): Set<String> = entries.keys

    companion object {

        /**
         * 由记录清单构造不可变清单。
         *
         * 重复路径口径：同路径后到的记录被忽略，先出现的摘要入册；重复路径名收集进
         * [DigestManifest.duplicatePaths] 供接线层提示「清单本身有重名」，不静默吞掉。
         */
        fun build(records: List<Pair<String, ByteArray>>): DigestManifest {
            val map = LinkedHashMap<String, ByteArray>()
            val dupes = mutableSetOf<String>()
            for ((path, digest) in records) {
                if (path in map) {
                    dupes += path
                } else {
                    map[path] = digest.copyOf()
                }
            }
            return DigestManifest(map, dupes)
        }
    }
}
