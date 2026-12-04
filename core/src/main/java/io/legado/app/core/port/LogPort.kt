package io.legado.app.core.port

import io.legado.app.core.port.LogPort.Level
/**
 * 日志端口（副作用端口，实现可换）。
 *
 * 为什么需要它：core 器官排障需要留痕，但功能逻辑一旦直调平台日志 API，纯 JVM
 * 测试就会打到平台空实现上，也无法断言「某条警告是否被打出」。本端口把「记一条日志」
 * 抽象出去：生产实现接平台日志 / 崩溃上报，测试实现落到内存记录列表供断言。
 *
 * 谁消费它：core 内需要记录回退、跳过、失败收口路径的器官；消费方只打级别 + 标签 +
 * 消息，不持有日志框架。
 *
 * 边界：只打一行结构化记录，不带异常堆栈对象（堆栈由上层在生产实现里补充）；消息为
 * `null` 时实现层按空串处理，不抛异常。零平台包依赖（不引用任何平台 / ui 包）。
 */
interface LogPort {

    /** 日志级别封闭枚举；与平台 `Log` 级别对齐，但不引用平台类型。 */
    enum class Level { DEBUG, INFO, WARN, ERROR }

    /** 记一条日志；[tag] 用于归类来源模块，[message] 是可读说明。 */
    fun log(level: Level, tag: String, message: String)
}

/** 一条内存日志记录的纯数据快照；供假实现与断言使用。 */
data class LogEntry(val level: LogPort.Level, val tag: String, val message: String)

/**
 * 内存假实现：把日志追加到内部列表，供别的器官写单测时断言留痕。
 *
 * 为什么暴露不可变快照而不是内部列表：防止测试用例绕过接口直接改表，破坏「只经端口
 * 写入」的装配语义。
 */
class FakeLogPort : LogPort {

    private val records: MutableList<LogEntry> = mutableListOf()

    override fun log(level: LogPort.Level, tag: String, message: String) {
        records.add(LogEntry(level, tag, message))
    }

    /** 返回当前记录的不可变快照；无记录返回空列表。 */
    fun entries(): List<LogEntry> = records.toList()

    /** 清空记录；供用例之间隔离状态。 */
    fun clear() {
        records.clear()
    }
}
