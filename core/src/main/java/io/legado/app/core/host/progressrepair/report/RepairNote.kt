package io.legado.app.core.host.progressrepair.report

import io.legado.app.core.host.progressrepair.detect.AnomalyKind
import io.legado.app.core.host.progressrepair.repair.RepairOption

/**
 * 面向用户的短句解释：说明为什么回退 / 采取了什么处置。
 * 所有产出文本非空、非空白，禁止空串；不暴露内部阈值与字段名。
 */
object RepairNote {

    /** 按异常类别 + 档位拼一句用户可读说明。 */
    fun explain(kind: AnomalyKind, option: RepairOption): String {
        val head = when (kind) {
            AnomalyKind.CHAPTER_BACKWARD -> "读到的位置比之前靠后"
            AnomalyKind.INDEX_OUT_OF_RANGE -> "读到的位置超出有效范围"
            AnomalyKind.STALLED -> "长时间停在同一位置"
            AnomalyKind.CHAPTER_SHRINK -> "目录章节数变少了"
        }
        val tail = when (option) {
            RepairOption.KEEP_OLD -> "已保留原来的进度，不回退"
            RepairOption.ADOPT_NEW -> "已采用更新的记录刷新进度"
            RepairOption.MIDDLE -> "已在新旧进度之间取折中位置"
        }
        return "$head，$tail"
    }

    /** 兜底短句：异常类别 / 档位都无法归属时使用，保证非空。 */
    fun fallback(): String = "进度记录异常，已保留当前进度，请稍后复核"
}
