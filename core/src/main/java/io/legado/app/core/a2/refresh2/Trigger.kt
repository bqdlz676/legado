package io.legado.app.core.a2.refresh2

/**
 * 刷新触发三型：定时轮询、读者手动下拉、App 回到前台。
 *
 * 为什么分三型而不是只记「触发了」：三种触发的刷新急切度不同——手动是读者当下
 * 就要新内容，前台是回到页面时补一次，定时是后台兜底；分层计数才看得出哪条路
 * 在重复打扰阅读。
 */
enum class TriggerType {
    PERIODIC,
    MANUAL,
    FOREGROUND,
}

/**
 * 单次触发回执：是否接收、是否被防抖丢弃、是否非法、解析出的触发型。
 *
 * @param accepted 通过防抖与类型校验、真正进入刷新队列
 * @param debounced 同章短时间内重复触发，丢弃不排队
 * @param invalid 未知触发型、章键为空或防抖窗口配置非法，忽略不留状态
 * @param type 解析出的触发型；非法时为 null
 */
data class TriggerOutcome(
    val accepted: Boolean,
    val debounced: Boolean,
    val invalid: Boolean,
    val type: TriggerType?,
    val chapterKey: String,
)

/**
 * 刷新触发判定：三型识别 + 同章短时防抖。
 *
 * 为什么防抖按章键而不是全局合并：不同章的刷新互不挤占，读者在 A 章手动刷、
 * 定时又去刷 B 章，两次都该放行；只有同一章的短时间重复才是噪声。
 *
 * 防抖窗口 ≤0 视为配置非法：没有窗口就构不成防抖器，全部触发按 invalid 忽略，
 * 比退化成「永不防抖」更安全，避免上层误以为限流生效。
 */
class TriggerDebouncer(private val debounceWindowMs: Long) {

    /** 章键 → 上次有效触发时间；防抖丢弃不回写，保留原始时间供下次比对。 */
    private val lastSeen = HashMap<String, Long>()

    /**
     * 提交一次触发。
     *
     * @param typeName 触发型名：periodic / manual / foreground；其余判 invalid
     * @param chapterKey 章的稳定标识；空白判 invalid
     * @param timestampMs 本次触发时间戳（毫秒）；与上次同章触发间隔小于窗口判 debounced
     */
    fun submit(typeName: String, chapterKey: String, timestampMs: Long): TriggerOutcome {
        if (debounceWindowMs <= 0L) {
            return invalid(chapterKey)
        }
        if (chapterKey.isBlank()) {
            return invalid(chapterKey)
        }

        val type = parseType(typeName) ?: return invalid(chapterKey)

        val previous = lastSeen[chapterKey]
        if (previous != null && timestampMs - previous >= 0L &&
            timestampMs - previous < debounceWindowMs
        ) {
            return TriggerOutcome(
                accepted = false,
                debounced = true,
                invalid = false,
                type = type,
                chapterKey = chapterKey,
            )
        }

        lastSeen[chapterKey] = timestampMs
        return TriggerOutcome(
            accepted = true,
            debounced = false,
            invalid = false,
            type = type,
            chapterKey = chapterKey,
        )
    }

    /** 类型名归一匹配：去空白转小写，只认三个规范型，其余一律非法。 */
    private fun parseType(typeName: String): TriggerType? = when (typeName.trim().lowercase()) {
        "periodic" -> TriggerType.PERIODIC
        "manual" -> TriggerType.MANUAL
        "foreground" -> TriggerType.FOREGROUND
        else -> null
    }

    /** 非法回执统一出口：不留状态、不进防抖表。 */
    private fun invalid(chapterKey: String): TriggerOutcome = TriggerOutcome(
        accepted = false,
        debounced = false,
        invalid = true,
        type = null,
        chapterKey = chapterKey,
    )
}
