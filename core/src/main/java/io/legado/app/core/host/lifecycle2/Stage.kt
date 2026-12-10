package io.legado.app.core.host.lifecycle2

/**
 * 宿主生命周期五阶：创建 → 启动 → 恢复 → 暂停 → 销毁。
 *
 * 阶序约定：CREATED 已建未上屏；STARTED 已上屏未获焦；RESUMED 前台获焦；
 * PAUSED 失焦留屏；DESTROYED 终态，资源已回收，不可离开。
 */
enum class Stage2 {

    CREATED, STARTED, RESUMED, PAUSED, DESTROYED;

    companion object {

        /** 合法迁移表：from → 允许到达的阶；DESTROYED 为空表（终态不可离开）。 */
        private val LEGAL: Map<Stage2, Set<Stage2>> = mapOf(
            CREATED to setOf(STARTED, DESTROYED),
            STARTED to setOf(RESUMED, CREATED, DESTROYED),
            RESUMED to setOf(PAUSED, DESTROYED),
            PAUSED to setOf(RESUMED, STARTED, DESTROYED),
            DESTROYED to emptySet(),
        )

        /** from → to 是否构成合法迁移。 */
        fun legal(from: Stage2, to: Stage2): Boolean = LEGAL[from]?.contains(to) == true

        /** from 可到达的阶集合（表内只读视图，调用方改不动原表）；缺表回落空集。 */
        fun allowed(from: Stage2): Set<Stage2> = LEGAL[from] ?: emptySet()
    }
}
