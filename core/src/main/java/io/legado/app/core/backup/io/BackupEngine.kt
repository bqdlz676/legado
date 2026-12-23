package io.legado.app.core.backup.io

import io.legado.app.core.backup.model.BackupPlan
import io.legado.app.core.backup.model.crc32

/**
 * 备份 / 恢复编排引擎：把计划逐条交给读写端口，单条失败不中断整轮，失败留痕可查。
 *
 * 引擎本身不持有任何存储实现：写与读分别经 [BackupWriter]、[BackupReader] 注入，
 * 因此本类可在纯 JVM 下用假端口完成全部单测；压缩、序列化、落盘路径都在端口实现侧。
 *
 * @param writer 写端口，由接线层提供。
 * @param reader 读端口，由接线层提供。
 */
class BackupEngine(
    private val writer: BackupWriter,
    private val reader: BackupReader,
) {

    /** 本轮引擎生命周期内累计的失败记录：路径 → 失败原因（中文短句）。 */
    private val recordedFailures = mutableListOf<Pair<String, String>>()

    /**
     * 执行备份：按计划逐条取载荷并写入端口。
     *
     * 单条失败只记到 [failures]，不中断后续条目；返回成功写入条数。
     *
     * @param plan 备份计划。
     * @param payload 路径 → 原始字节；计划条目缺载荷时记失败，不抛异常。
     * @return 成功写入的条目数。
     */
    fun run(plan: BackupPlan, payload: Map<String, ByteArray>): Int {
        var written = 0
        for (entry in plan.entries) {
            val bytes = payload[entry.path]
            if (bytes == null) {
                recordedFailures += entry.path to "载荷缺失"
                continue
            }
            if (writer.write(entry.path, bytes)) {
                written++
            } else {
                recordedFailures += entry.path to "写端口返回失败"
            }
        }
        return written
    }

    /**
     * 执行恢复：按给定顺序逐条读回并校验 CRC，失败计数、不中断。
     *
     * @param order 恢复路径顺序，由恢复编排器产出。
     * @param expected 路径 → 期望校验值；缺省或为未校验标记（-1）的条目只查读到与否。
     * @return 校验通过、成功恢复的条目数。
     */
    fun restore(order: List<String>, expected: Map<String, Long>): Int {
        var restored = 0
        for (path in order) {
            val bytes = reader.read(path)
            if (bytes == null) {
                recordedFailures += path to "读端口返回空"
                continue
            }
            val expect = expected[path]
            if (expect != null && expect >= 0L && crc32(bytes) != expect) {
                recordedFailures += path to "校验值不符"
                continue
            }
            restored++
        }
        return restored
    }

    /** 累计失败记录（路径, 原因），按发生先后排列；只读副本，外部改不动内部列表。 */
    fun failures(): List<Pair<String, String>> = recordedFailures.toList()
}
