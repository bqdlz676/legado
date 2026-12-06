package io.legado.app.core.host.shelfsort

/**
 * 排序键位：书名 / 最近阅读 / 阅读进度 / 体积。
 *
 * 键位收口在功能侧；视觉层只发 [SortEvent.SetKey]，不得自行拼比较规则。
 */
enum class SortKey {

    NAME,
    RECENT_READ,
    PROGRESS,
    SIZE,
}

/** 排序方向：升序 / 降序；缺失字段永远排末尾，不受方向影响。 */
enum class SortOrder {

    ASC,
    DESC,
}

/**
 * 可排序书架记录（排序状态机输入）。
 *
 * @param id 书唯一标识
 * @param name 书名；NAME 键按 code point 逐字比较
 * @param lastReadAt 最近阅读时间戳；null 表示缺失，排末尾
 * @param progress 阅读进度 0..1；null 表示缺失；越界值钳到 [0,1]
 * @param sizeBytes 体积字节；null 表示缺失，排末尾
 */
data class SortableBook(
    val id: String,
    val name: String,
    val lastReadAt: Long?,
    val progress: Float?,
    val sizeBytes: Long?,
)

/** 当前排序配置：键位 + 方向，不可变快照片段。 */
data class SortState(
    val key: SortKey,
    val order: SortOrder,
)

/**
 * 排序状态机输入事件封闭集合。
 */
sealed interface SortEvent {

    /** 数据就绪：替换内部全量书籍列表。 */
    data class DataReady(
        val books: List<SortableBook>,
    ) : SortEvent

    /** 数据缺失：进入 Failed 态，携带可读原因。 */
    data class DataMissing(
        val reason: String,
    ) : SortEvent

    /** 切换排序键位；最近阅读默认降序，其余键位默认升序。 */
    data class SetKey(
        val key: SortKey,
    ) : SortEvent

    /** 只翻转方向，不改键位。 */
    data object ToggleOrder : SortEvent

    /** 复位：NAME + ASC，已加载书籍保留。 */
    data object Reset : SortEvent
}
