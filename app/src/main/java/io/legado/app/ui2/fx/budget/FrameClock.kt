package io.legado.app.ui2.fx.budget

/**
 * 帧时钟抽象：唯一允许读取墙钟时间的入口。
 *
 * 生产用 [SystemFrameClock]；测试注入假时钟即可快进 / 回拨，不依赖真实休眠。
 * 业务代码禁止直接调用 `System.currentTimeMillis`，一律经此接口。
 */
fun interface FrameClock {

    /** 当前毫秒时间戳（ms），语义同 `System.currentTimeMillis`。 */
    fun nowMs(): Long
}

/** 生产默认时钟：本模块内唯一读取系统墙钟的位置。 */
object SystemFrameClock : FrameClock {
    override fun nowMs(): Long = System.currentTimeMillis()
}
