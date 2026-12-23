package io.legado.app.ui.map.guide

/**
 * MAP-GUIDE-01 · 通用地图 / 场景引导状态机（纯 JVM，平台无关）。
 *
 * 〔口径〕引导不侵入主渲染：本件只收「该不该出、出到哪一步、是否跳过 / 复位」的规则，
 * 引导层由壳层独立挂载。首次进入自动出现一次；用户主动打开可再次出现；可跳过，跳过后续不再出现；
 * 重装后可复位（清完成标志）。
 *
 * 〔持久化口〕完成 / 跳过标志由可注入 [GuideStore] 外接（偏好存储），状态机自身不读写 Android 类型，
 * 便于纯 JVM 单测替换内存桩。
 */
interface GuideStore {
    /** 该引导键是否已完成 / 跳过。 */
    fun isFinished(key: String): Boolean

    /** 标记完成或跳过。 */
    fun markFinished(key: String)

    /** 复位指定引导键（重装后用）。 */
    fun reset(key: String)

    /** 清空全部引导标志。 */
    fun resetAll()
}

/** 引导展示态。 */
enum class GuideState {
    /** 未到展示时机。 */
    HIDDEN,

    /** 正在展示。 */
    SHOWING,

    /** 已完成 / 跳过，不再自动出现。 */
    FINISHED,
}

class MapGuideStateMachine(
    private val store: GuideStore,
) {
    private var current: GuideState = GuideState.HIDDEN

    /**
     * 是否应展示引导。
     * @param key 引导场景键（地图 / 地球 / 星空 / 名著场景各一键）
     * @param openedManually 用户主动从菜单 / 按钮打开：已完成也允许再看一次
     */
    fun shouldShow(key: String, openedManually: Boolean): Boolean =
        openedManually || !store.isFinished(key)

    /** 进入展示。 */
    fun begin(key: String) {
        current = if (shouldShow(key, openedManually = false)) GuideState.SHOWING else GuideState.HIDDEN
    }

    /** 完成引导：落持久化，不再自动出现。 */
    fun complete(key: String) {
        store.markFinished(key)
        current = GuideState.FINISHED
    }

    /** 跳过引导：与完成同口径落持久化，后续不再自动出现。 */
    fun skip(key: String) = complete(key)

    /** 当前展示态只读。 */
    fun state(): GuideState = current

    /** 重装复位：清指定键（或全量），下次进入重新出现。 */
    fun reinstallReset(key: String? = null) {
        if (key == null) store.resetAll() else store.reset(key)
        current = GuideState.HIDDEN
    }
}
