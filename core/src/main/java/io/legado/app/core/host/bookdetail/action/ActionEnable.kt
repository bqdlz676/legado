package io.legado.app.core.host.bookdetail.action

import io.legado.app.core.host.bookdetail.model.BookFlags

/**
 * 动作不可用原因码。每个被挡回的动作必带其一，便于回放与界面提示收口。
 */
enum class ReasonCode {
    /** 已在书架，加入书架不可用。 */
    ALREADY_IN_SHELF,

    /** 不在书架，移出 / 删除不可用。 */
    NOT_IN_SHELF,

    /** 无阅读进度，继续阅读不可用。 */
    NO_PROGRESS,

    /** 已读完，开始 / 继续阅读不可用。 */
    ALREADY_FINISHED,

    /** 已有阅读进度，应走继续阅读，开始阅读不可用。 */
    PROGRESS_EXISTS,

    /** 本地缓存书无远端书源，换源不可用。 */
    LOCAL_ONLY,
}

/**
 * 动作可用性判定入参（本包自声明，不引用 compose 的进度快照）。
 *
 * @property hasProgress 是否存在有效阅读进度。
 */
data class ActionProgress(val hasProgress: Boolean)

/**
 * 按 [BookFlags] 与进度算每个动作是否可用。
 *
 * 为什么判定纯函数化：不碰宿主状态、不读钟、不发 IO；同一组入参恒出同一组结果，
 * 方便单测逐动作对原因码。
 */
class ActionEnable {

    /**
     * 评估全部六个动作。返回顺序与 [ActionKind] 声明顺序一致。
     *
     * 判据：
     * ① 加入书架：不在书架才可用；已在书架回 [ReasonCode.ALREADY_IN_SHELF]。
     * ② 移出书架：在书架才可用；不在回 [ReasonCode.NOT_IN_SHELF]。
     * ③ 开始阅读：未读完且无进度才可用；已读完回 [ReasonCode.ALREADY_FINISHED]，
     *    有进度回 [ReasonCode.PROGRESS_EXISTS]（引导走继续阅读）。
     * ④ 继续阅读：有进度且未读完才可用；无进度回 [ReasonCode.NO_PROGRESS]，
     *    已读完回 [ReasonCode.ALREADY_FINISHED]。
     * ⑤ 换源：非本地缓存才可用；本地缓存回 [ReasonCode.LOCAL_ONLY]。
     * ⑥ 删除：在书架或本地缓存才可用；都不满足回 [ReasonCode.NOT_IN_SHELF]。
     */
    fun evaluate(flags: BookFlags, progress: ActionProgress): List<DetailAction> {
        val add = DetailAction(
            ActionKind.ADD_TO_SHELF,
            enabled = !flags.inShelf,
            reason = if (flags.inShelf) ReasonCode.ALREADY_IN_SHELF else null,
        )
        val remove = DetailAction(
            ActionKind.REMOVE_FROM_SHELF,
            enabled = flags.inShelf,
            reason = if (!flags.inShelf) ReasonCode.NOT_IN_SHELF else null,
        )
        val start = DetailAction(
            ActionKind.START_READ,
            enabled = !flags.finished && !progress.hasProgress,
            reason = when {
                flags.finished -> ReasonCode.ALREADY_FINISHED
                progress.hasProgress -> ReasonCode.PROGRESS_EXISTS
                else -> null
            },
        )
        val continueRead = DetailAction(
            ActionKind.CONTINUE_READ,
            enabled = progress.hasProgress && !flags.finished,
            reason = when {
                !progress.hasProgress -> ReasonCode.NO_PROGRESS
                flags.finished -> ReasonCode.ALREADY_FINISHED
                else -> null
            },
        )
        val switch = DetailAction(
            ActionKind.SWITCH_SOURCE,
            enabled = !flags.localCached,
            reason = if (flags.localCached) ReasonCode.LOCAL_ONLY else null,
        )
        val delete = DetailAction(
            ActionKind.DELETE,
            enabled = flags.inShelf || flags.localCached,
            reason = if (!flags.inShelf && !flags.localCached) ReasonCode.NOT_IN_SHELF else null,
        )
        return listOf(add, remove, start, continueRead, switch, delete)
    }
}
