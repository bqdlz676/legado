package io.legado.app.core.notes.tag.index

/**
 * 词云条目：标签 + 使用次数 + 字号档（1..5）。
 *
 * @property tag 标签归并键；展示写法由上层按别名表回映，本层只出计数与档位。
 * @property count 使用次数。
 * @property tier 字号档 1（最小）..5（最大）。
 */
data class CloudItem(
    val tag: String,
    val count: Int,
    val tier: Int,
)

/**
 * 按使用次数排字号档：阈值含等号，次数为 0 的标签不出词云。
 *
 * 〔档位口径〕≥80 档 5，≥40 档 4，≥20 档 3，≥10 档 2，≥1 档 1；边界值按高档
 * 计入（含等号）。排序先按次数降序，次数并列按标签键升序，保证同输入可复现。
 */
object TagCloud {

    /** 档位下限阈值：索引 i 对应次数 ≥ [THRESHOLDS][i] 取档 [i + 2]，档 1 兜底。 */
    private val THRESHOLDS = listOf(
        80 to 5,
        40 to 4,
        20 to 3,
        10 to 2,
    )

    /** 由索引出词云；空索引返回空表，不抛除零。 */
    fun of(index: TagIndex): List<CloudItem> {
        return index.entries.map { (tag, entry) ->
            CloudItem(tag = tag, count = entry.count, tier = tier(entry.count))
        }.filter { it.count > 0 }
            .sortedWith(compareByDescending<CloudItem> { it.count }.thenBy { it.tag })
    }

    /** 次数定档；0 与负数返回 0（不出词云），正数按阈值落 1..5。 */
    fun tier(count: Int): Int {
        if (count <= 0) return 0
        THRESHOLDS.firstOrNull { count >= it.first }?.let { return it.second }
        return 1
    }
}
