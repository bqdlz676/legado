package io.legado.app.core.heatcal.day

/**
 * 日序稳定键：把日序序列化为可持久化、可比对的字符串标识。
 */
object DayKey {

    /**
     * 输出 "D+12345" 形式的稳定键；负日序同样唯一可还原。
     * 前缀固定，便于在本地存储 / 配置里识别热力日键，不依赖时间格式化 API。
     */
    fun of(dayIndex: Long): String = "D+$dayIndex"
}
