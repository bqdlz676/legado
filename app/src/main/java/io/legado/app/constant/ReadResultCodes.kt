package io.legado.app.constant

/**
 * 阅读链路跨页结果码（由旧横排阅读面 Companion 常量下沉到共享常量）。
 *
 * 旧横排阅读面下线后，结果码由详情页 / 漫画页链路自产自销，不再依赖旧 Activity。
 */
object ReadResultCodes {

    /** 书籍已被删除：详情页收到后回写 RESULT_OK 并关闭；漫画页据此回滚自身结果。 */
    const val RESULT_DELETED = 100
}
