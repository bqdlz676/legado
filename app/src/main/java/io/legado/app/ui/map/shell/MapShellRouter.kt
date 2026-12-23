package io.legado.app.ui.map.shell

/**
 * MAP-EXIST-01 · 单壳四槽路由（纯 JVM，平台无关）。
 *
 * 〔单壳口径〕平面 / 球面 / 星空 / 回放四个视图同在 [MapShellActivity] 内切换，
 * 由本路由登记当前槽位与回退栈；壳层只按路由结果换内嵌 pane，不拉独立 PlaceMap / Globe / Sky /
 * Replay Activity。四槽之外的独立 Activity 拉起归 Manifest 注册与主控合并项，不在本路由内放行。
 *
 * 〔返回原阅读宿主〕栈空时 [back] 返回 null：宿主 finish 本壳回到阅读宿主；
 * 本路由不持有 Activity / Context，纯状态可测。
 */
enum class MapShellSlot {
    /** 平面墨卡托。 */
    PLANAR,

    /** 球面地球仪。 */
    GLOBE,

    /** 星空天球。 */
    SKY,

    /** 章节回放。 */
    REPLAY,
}

class MapShellRouter(
    initial: MapShellSlot = MapShellSlot.PLANAR,
) {
    private val backStack = ArrayDeque<MapShellSlot>()

    /** 当前槽位只读。 */
    var current: MapShellSlot = initial
        private set

    /** 进入某槽位：压栈，供返回逐级回退。 */
    fun enter(slot: MapShellSlot) {
        backStack.addLast(current)
        current = slot
    }

    /** 同壳切换槽位：不压栈（平级视图互切），不拉起独立 Activity。 */
    fun switch(slot: MapShellSlot) {
        current = slot
    }

    /**
     * 返回上一槽；栈空返回 null，由宿主 finish 回原阅读宿主。
     */
    fun back(): MapShellSlot? {
        if (backStack.isEmpty()) return null
        current = backStack.removeLast()
        return current
    }

    /** 是否已回到壳底（再返回即退出壳回阅读宿主）。 */
    fun atRoot(): Boolean = backStack.isEmpty()
}
