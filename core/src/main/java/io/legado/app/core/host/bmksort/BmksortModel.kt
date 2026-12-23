package io.legado.app.core.host.bmksort

/**
 * 书签条目：id 唯一标识，chapter 为章节序号，offset 为段内字符偏移。
 * 为什么用整数：core 层不依赖平台，排序只比较位置，不涉及时间与文件。
 */
data class BmksortEntry(
    val id: Int,
    val chapter: Int,
    val offset: Int
)

/**
 * 排序结果四态，禁 null 兜底。
 * Ready 正常；Degraded 条目超上限被截；Empty 无书签；Failed 入参非法。
 */
sealed class BmksortResult {
    data class Ready(
        val order: List<Int>,
        val duplicates: List<Int>,
        val wasUnsorted: Boolean,
        val moved: Int
    ) : BmksortResult()

    data class Degraded(
        val order: List<Int>,
        val culled: Int
    ) : BmksortResult()

    data class Empty(
        val reasonKey: String
    ) : BmksortResult()

    data class Failed(
        val code: Int,
        val reasonKey: String
    ) : BmksortResult()
}

/** 排序单个条目的位置键，便于比较时避免重复取字段。 */
data class BmksortKey(
    val chapter: Int,
    val offset: Int,
    val id: Int
)
