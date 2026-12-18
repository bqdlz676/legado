package io.legado.app.ui.map.chapter

/**
 * 活动包持久化端口。
 *
 * 实现可换内存 / 本地配置：本层只定义读写口径，坏数据由宿主恢复闸判别回落，
 * 不靠存储实现兜底；读写异常在宿主侧收口，不向挂载链抛穿透。
 */
interface ChapterPackStore {

    /**
     * 读活动包 id 列表。
     *
     * @return 活动 id 列表；无记录返回 null。写坏 / 读不出由实现返 null，宿主据此回落只含内置。
     */
    fun loadActiveIds(): List<String>?

    /** 写活动包 id 列表；实现应自行收口 IO 异常，不抛给调用侧。 */
    fun saveActiveIds(ids: List<String>)
}

/**
 * 内存存储实现：测试与默认宿主用，进程内有效，不落盘。
 *
 * 为什么默认内存：章节包挂载状态的持久化迁移属可选增强，纯 JVM 核心先把状态机闭环；
 * 端口留好，后续接本地配置时不必改 Host 状态流转。
 */
class InMemoryChapterPackStore : ChapterPackStore {

    private var ids: List<String>? = null

    override fun loadActiveIds(): List<String>? = ids

    override fun saveActiveIds(ids: List<String>) {
        this.ids = ids.toList()
    }
}
