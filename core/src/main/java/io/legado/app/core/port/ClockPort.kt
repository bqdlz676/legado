package io.legado.app.core.port

/**
 * Port 类接口（副作用端口，实现可换）。
 *
 * 归属理由：时间源是跨平台副作用——功能单元一旦直调 System.currentTimeMillis()
 * 就无法在纯 JVM 测试里固定时钟。本端口把「取当前时刻」抽象出去：生产实现走
 * 平台时钟，测试实现走内存固定值。符合规范 §1.3「Port 是可接的前提」。
 */
interface ClockPort {
    /** 当前时刻（epoch 毫秒）；测试实现返回固定值。 */
    fun nowMillis(): Long
}
