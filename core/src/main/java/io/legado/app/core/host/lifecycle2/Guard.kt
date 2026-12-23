package io.legado.app.core.host.lifecycle2

/**
 * 迁移守卫回执：结果阶、是否被拒、被拒原因。
 *
 * @param next 迁移后的阶；被拒时保持原阶
 * @param rejected 是否被判非法迁移拦截
 * @param reason 拒绝原因；合法迁移为 null
 */
data class Guard2Result(
    val next: Stage2,
    val rejected: Boolean,
    val reason: String?,
)

/**
 * 迁移守卫：非法迁移保持原阶并标 rejected，不抛异常；DESTROYED 为终态不可离开。
 *
 * 口径与兜底：
 * - 任何非法事件都不冒泡异常，调用方按 next 与 rejected 对账。
 * - 同阶往返（from == to）视为空迁移，标 rejected 不动状态。
 * - 终态拦截优先于迁移表：DESTROYED 发出的任何事件一律驳回。
 */
class Guard2 {

    /**
     * 判定一次迁移。
     *
     * @param from 当前阶
     * @param to 目标阶
     * @return 守卫回执；被拒时 next == from
     */
    fun transition(from: Stage2, to: Stage2): Guard2Result {
        if (from == Stage2.DESTROYED) {
            return Guard2Result(from, rejected = true, reason = "DESTROYED 为终态，不可离开")
        }
        if (from == to) {
            return Guard2Result(from, rejected = true, reason = "迁移目标与当前阶相同")
        }
        if (Stage2.legal(from, to)) {
            return Guard2Result(to, rejected = false, reason = null)
        }
        return Guard2Result(from, rejected = true, reason = "非法迁移：$from → $to")
    }
}
