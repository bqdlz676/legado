package io.legado.app.core.port

/**
 * 书架宿主状态接缝端口（FU-209：出书目 + 排序 + 过滤宿主快照）。
 *
 * 为什么需要它：书架宿主状态此前散在 ViewModel / Compose 件内，排序与过滤口径内联在装载
 * 流程里，纯 JVM 单测无法钉住「同值书目按加入时间稳定落位、过滤 / 排序枚举可被替换」。本
 * 端口把「书架宿主快照」抽象出去：生产实现桥到既有书架装载件，测试实现落内存登记表。
 *
 * 排序稳定口径：排序键相同的书目，按加入时间 [ShelfBookRef.addedAt] 升序兜底；加入时间
 * 仍相同再按 [ShelfBookRef.id] 定序，禁止排序结果随遍历序漂移。纯排序规则集中在
 * [ShelfOrder]，便于单测逐例核对。
 *
 * 边界口径：书目为空时返回空列表宿主快照，不伪造书目；过滤 / 排序枚举不可受理时由调用方
 * 回落默认值，本端口不返回 `null`、不抛异常穿透。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包，不接触 Room 实体 / 数据库句柄）。
 */
interface ShelfPort {

    /**
     * 当前书架宿主快照；不可变。实现不得抛异常。
     *
     * @return 书目列表 + 当前排序 + 当前过滤条件。
     */
    fun hostState(): ShelfHostState
}

/**
 * 书架宿主状态纯数据 DTO。
 *
 * @property books 当前书目快照；不可变副本。
 * @property sort 当前排序口径。
 * @property filter 当前过滤口径。
 */
data class ShelfHostState(
    val books: List<ShelfBookRef>,
    val sort: ShelfSort,
    val filter: ShelfFilter,
)

/**
 * 书架书目条目纯数据引用。
 *
 * @property id 稳定标识；禁止携带平台 URI / 数据库行句柄。
 * @property title 书架展示标题。
 * @property author 作者名；缺失留空串。
 * @property addedAt 加入书架时间（epoch 毫秒）；同值排序的兜底次序键。
 */
data class ShelfBookRef(
    val id: String,
    val title: String,
    val author: String,
    val addedAt: Long,
)

/** 排序口径枚举；只收名，不携比较器实现。 */
enum class ShelfSort {
    /** 按加入时间最早在前。 */
    ADDED_ASC,

    /** 按加入时间最近在前。 */
    ADDED_DESC,

    /** 按标题升序。 */
    TITLE_ASC,

    /** 按标题降序。 */
    TITLE_DESC,
}

/** 过滤口径枚举；只收名，不携过滤条件值。 */
enum class ShelfFilter {
    /** 全部书目。 */
    ALL,

    /** 未读。 */
    UNREAD,

    /** 阅读中。 */
    IN_PROGRESS,

    /** 已读完。 */
    FINISHED,
}

/**
 * 书架书目稳定排序纯函数集合（纯 JVM，无副作用）。
 *
 * 稳定口径：主排序键相同的条目，按 [ShelfBookRef.addedAt] 升序兜底；加入时间仍相同再按
 * [ShelfBookRef.id] 定序。比较器单一来源，禁止在调用方另写一份副本。
 */
object ShelfOrder {

    /**
     * 按给定排序口径返回新书目列表；不改动入参列表。
     *
     * @param books 待排序书目。
     * @param sort 排序口径；见 [ShelfSort]。
     */
    fun stableSort(books: List<ShelfBookRef>, sort: ShelfSort): List<ShelfBookRef> {
        val comparator = when (sort) {
            ShelfSort.ADDED_ASC -> compareBy<ShelfBookRef> { it.addedAt }.thenBy { it.id }
            ShelfSort.ADDED_DESC -> compareByDescending<ShelfBookRef> { it.addedAt }.thenBy { it.id }
            ShelfSort.TITLE_ASC ->
                compareBy<ShelfBookRef> { it.title }.thenBy { it.addedAt }.thenBy { it.id }
            ShelfSort.TITLE_DESC ->
                compareByDescending<ShelfBookRef> { it.title }.thenBy { it.addedAt }.thenBy { it.id }
        }
        return books.sortedWith(comparator)
    }
}
