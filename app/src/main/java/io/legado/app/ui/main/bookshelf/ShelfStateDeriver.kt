package io.legado.app.ui.main.bookshelf

/**
 * 书架加载阶段（与六态正交）：只表达「这一次数据读取走到哪」，不表达网络与内容多少。
 *
 * 为什么单独抽阶段：旧实现把「读取阶段」和「网络可用」混在一处 if 里，数据库流每发射一次
 * 才重算一次网络，断网 / 恢复不触发重算，书架态因此长期停在错的一档。拆成
 * 「阶段 × 有无书 × 有无网」三个真源后，任一路变化都能重算同一结果。
 */
enum class ShelfLoadPhase {
    /** 首帧 / 重试中：还不知道有没有书（有旧内容时保留内容态，不闪骨架）。 */
    LOADING,

    /** 已成功读到一版数据（可能为空库）。 */
    LOADED,

    /** 读取抛错：可重试。 */
    ERROR,

    /** 偏好 / 权限 / 存储未就绪：不可用态。 */
    DISABLED,
}

/**
 * 书架六态唯一推导入口（纯 JVM，无 Android 依赖，可直接单测）。
 *
 * 优先级口径（为什么这么排）：
 *  - 出错 / 不可用最优先：数据都没读到，谈空架或离线都是误导；
 *  - 空库优先于离线：断网时的空书架若报「离线」，用户会以为有缓存没显示；
 *    报空架才给出「去导入 / 去发现」的可行动出口（离线提示由画面层另挂一条提示带）；
 *  - 有书 + 断网 → 离线：列表照常可读本地缓存，只是不可联网更新；
 *  - 有书 + 联网 → 内容。
 */
object ShelfStateDeriver {

    fun derive(
        bookCount: Int,
        networkAvailable: Boolean,
        phase: ShelfLoadPhase,
    ): ShelfState = when (phase) {
        ShelfLoadPhase.ERROR -> ShelfState.ERROR
        ShelfLoadPhase.DISABLED -> ShelfState.DISABLED
        // 加载中但有旧内容：保留内容，避免刷新时整屏闪骨架（旧壳「保留已有内容」口径）。
        ShelfLoadPhase.LOADING -> if (bookCount > 0) ShelfState.CONTENT else ShelfState.INIT_LOADING
        ShelfLoadPhase.LOADED -> when {
            bookCount <= 0 -> ShelfState.EMPTY
            networkAvailable -> ShelfState.CONTENT
            else -> ShelfState.OFFLINE
        }
    }
}
