package io.legado.app.core.port

/**
 * 通知端口（副作用端口，实现可换）。
 *
 * 为什么需要它：阅读提醒、排班到点、下载完成等需要发系统通知；功能逻辑一旦直调平台
 * `NotificationManager`，纯 JVM 测试无法断言「通知是否发出、内容是什么」。本端口把
 * 「按标识发一条通知 / 撤一条通知」抽象出去：生产实现接平台通知通道，测试实现落内存表。
 *
 * 谁消费它：core 内产生提醒类事件的编排器官；消费方只给标识、标题、正文，不持有渠道
 * 通道 ID、通知图标等外观与装配常量。
 *
 * 边界：只承载一条通知的标题与正文，不承载动作按钮、大图、渠道分组；`id` 重复为覆盖
 * 语义；发出失败返回 `false`，不抛异常。零平台包依赖（不引用任何平台 / ui 包）。
 */
interface NotificationPort {

    /**
     * 发一条通知（同标识覆盖旧通知）。
     *
     * @param id 通知标识；同标识重复调用为覆盖更新。
     * @param title 通知标题。
     * @param body 通知正文。
     * @return 发出成功返回 `true`；被实现层策略拒绝返回 `false`。
     */
    fun notify(id: String, title: String, body: String): Boolean

    /** 按标识撤通知；标识不存在时为静默空操作。 */
    fun cancel(id: String)
}

/** 一条内存通知记录的纯数据快照；供假实现与断言使用。 */
data class NotificationRecord(val title: String, val body: String)

/**
 * 内存假实现：标识 → 记录的内存表，供别的器官写单测时注入。
 *
 * 为什么暴露快照而不是内部表：测试只经端口方法增删记录，断言时读不可变视图，避免绕过
 * 装配语义直接改表。
 */
class FakeNotificationPort : NotificationPort {

    private val records: MutableMap<String, NotificationRecord> = LinkedHashMap()

    override fun notify(id: String, title: String, body: String): Boolean {
        if (id.isEmpty()) return false
        records[id] = NotificationRecord(title, body)
        return true
    }

    override fun cancel(id: String) {
        records.remove(id)
    }

    /** 返回当前全部通知的不可变快照；无通知返回空表。 */
    fun snapshot(): Map<String, NotificationRecord> = records.toMap()
}
