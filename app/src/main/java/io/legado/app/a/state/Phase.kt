package io.legado.app.a.state

/**
 * 五态加载阶段：Loading / Ready / Empty / Error / Stale。
 *
 * 为什么类名不用 `Phase`：开工前 grep 命中仓内既有 `enum class Phase`
 * （welcome / daynight2 / render 多处），按类名唯一规矩换名 `LoadStage`。
 *
 * 每个态附带可迁移目标集合 [targets]；是否放行由 Machine 按表裁决，
 * 本类只承载阶段身份与邻接表，不含迁移副作用。
 */
sealed class LoadStage {

    /** 首屏 / 首次加载中：可落到就绪、空结果或失败。 */
    data object Loading : LoadStage() {
        override val targets: Set<LoadStage> = setOf(Ready, Empty, Error)
    }

    /** 已有可用数据：可刷新转 Loading、过期转 Stale、清空转 Empty、出错转 Error。 */
    data object Ready : LoadStage() {
        override val targets: Set<LoadStage> = setOf(Loading, Stale, Empty, Error)
    }

    /** 无内容：可重新加载，加载中回 Loading，成功转 Ready，失败转 Error。 */
    data object Empty : LoadStage() {
        override val targets: Set<LoadStage> = setOf(Loading, Ready, Error)
    }

    /** 失败：重试后才可回 Ready（需显式 retry 标记）；否则只能先回 Loading 重拉。 */
    data object Error : LoadStage() {
        override val targets: Set<LoadStage> = setOf(Loading, Ready)
    }

    /** 数据陈旧：刷新成功回 Ready，刷新中回 Loading，刷新失败转 Error。 */
    data object Stale : LoadStage() {
        override val targets: Set<LoadStage> = setOf(Ready, Loading, Error)
    }

    /** 当前态合法可迁移到的目标集合；自环不算迁移。 */
    abstract val targets: Set<LoadStage>

    /** 目标是否在邻接表内。 */
    fun canReach(target: LoadStage): Boolean = target in targets
}
