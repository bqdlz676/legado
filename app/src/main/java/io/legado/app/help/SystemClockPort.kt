package io.legado.app.help

import io.legado.app.core.port.ClockPort

/**
 * [ClockPort] 的生产默认实现：直走平台系统时钟（epoch 毫秒）。
 *
 * 为什么不放 core：core 纯度口径要求 core 不直调 `System.currentTimeMillis()`
 * （见 `core/src/main/java/io/legado/app/core/schedule/ScheduleContract.kt` 时间源条款），
 * 以保持 core 在纯 JVM 环境可固定时钟测试；系统时钟属接线/平台层副作用，
 * 故默认实现落 app 侧。测试侧固定/可进退时钟在各单测内私有声明，参考
 * `core/src/test/java/io/legado/app/core/port/ClockPortTest.kt`。
 *
 * 等价口径：本实现返回值与被收敛前的 `System.currentTimeMillis()` 逐毫秒一致，
 * 窗口长度 / 过期时长 / 时间戳格式均不因本切换改变。
 */
object SystemClockPort : ClockPort {

    override fun nowMillis(): Long = System.currentTimeMillis()
}
