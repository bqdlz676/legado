package io.legado.app.core.host.lockblank

/**
 * 回字锁纹·空态主机。
 *
 * 判别三种空态：外框为零、内框非法、环宽为零，各配文案键与建议。
 *
 * 排版约定：
 * 1. 判别顺序：先拦负值，再依次查外框为零、内框越界、环宽为零。
 * 2. 内框非法指 inner > outer；内框为负已先归失败，不在空态重复。
 * 3. 文案键只给键名，不取字；建议随键一并回传，禁 null 兜底。
 * 4. 纯 JVM，无平台依赖与协程；时间由 nowMs 入参携带，不读系统时钟。
 */
class LockblankHost {

    /** 依据模型输入判别空态，返回四态之一。 */
    fun resolve(model: LockblankModel): LockblankState {
        if (model.outer < 0) {
            return LockblankState.Failed("外框边长不能为负：outer=${model.outer}")
        }
        if (model.inner < 0) {
            return LockblankState.Failed("内框边长不能为负：inner=${model.inner}")
        }
        if (model.ringWidth < 0) {
            return LockblankState.Failed("环宽不能为负：ringWidth=${model.ringWidth}")
        }

        if (model.outer == 0) {
            return LockblankState.Empty(
                copyKey = "lock.blank.outside.zero",
                suggestion = "请先设定外框边长，回字纹方可围版",
                reason = "外框为零，环框无外沿可依"
            )
        }
        if (model.inner > model.outer) {
            return LockblankState.Empty(
                copyKey = "lock.blank.inner.illegal",
                suggestion = "内框须落在外框以内，请调小内框边长",
                reason = "内框越出外框：inner=${model.inner} > outer=${model.outer}"
            )
        }
        if (model.ringWidth == 0) {
            return LockblankState.Empty(
                copyKey = "lock.blank.ring.zero",
                suggestion = "环宽须为正整数，请加宽边道",
                reason = "环宽为零，边道无宽可压"
            )
        }

        val stats = LockblankStats(
            copyKey = "lock.blank.ready",
            suggestion = "外内框与环宽齐备，回字纹可正常落版",
            outer = model.outer,
            inner = model.inner,
            ringWidth = model.ringWidth
        )
        return LockblankState.Ready(stats)
    }
}
