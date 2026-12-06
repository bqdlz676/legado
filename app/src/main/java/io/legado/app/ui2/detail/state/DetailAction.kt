package io.legado.app.ui2.detail.state

/**
 * 详情页可派发动作：阅读 / 续读 / 入架 / 出架 / 分享 / 编辑信息。
 * 全部为单例事件，不携带载荷；具体跳转由上层接线层消费。
 */
sealed interface DetailAction {

    /** 从头开始阅读（未读书或读完重读）。 */
    data object Read : DetailAction

    /** 从上次读到的章节继续。 */
    data object Continue : DetailAction

    /** 加入书架。 */
    data object AddShelf : DetailAction

    /** 移出书架。 */
    data object RemoveShelf : DetailAction

    /** 分享书籍信息。 */
    data object Share : DetailAction

    /** 编辑书名 / 作者 / 简介等元信息。 */
    data object EditMeta : DetailAction
}

/** 动作 → 按钮中文文案；六动作全分支，新增动作必须在此补文案，不留默认空串。 */
fun actionLabel(action: DetailAction): String = when (action) {
    DetailAction.Read -> "开始阅读"
    DetailAction.Continue -> "继续阅读"
    DetailAction.AddShelf -> "加入书架"
    DetailAction.RemoveShelf -> "移出书架"
    DetailAction.Share -> "分享"
    DetailAction.EditMeta -> "编辑信息"
}

/**
 * 动作可用性纯门控：[inShelf] 表示当前是否已在书架。
 *  - 入架键仅在未入架时可用；出架键仅在已入架时可用；
 *  - 阅读 / 分享 / 编辑信息不受书架状态影响，恒可用。
 * 不可用时渲染层置灰但不隐藏，避免按钮布局跳动。
 */
fun actionEnabled(action: DetailAction, inShelf: Boolean): Boolean = when (action) {
    DetailAction.AddShelf -> !inShelf
    DetailAction.RemoveShelf -> inShelf
    DetailAction.Read, DetailAction.Continue, DetailAction.Share, DetailAction.EditMeta -> true
}

/** 按阅读状态选主按钮动作：未读走开始阅读，在读 / 已读完走继续阅读。 */
fun primaryActionFor(status: ReadStatus): DetailAction = when (status) {
    ReadStatus.Unread -> DetailAction.Read
    ReadStatus.Reading -> DetailAction.Continue
    ReadStatus.Finished -> DetailAction.Continue
}

/** 主按钮文案：由 [primaryActionFor] 推出，与按钮动作保持同一套文案表。 */
fun primaryLabelFor(status: ReadStatus): String = actionLabel(primaryActionFor(status))
