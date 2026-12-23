package io.legado.app.core.thememaplite.mode

/**
 * 模式覆盖门面：解析模式键 → 套该模式覆盖表 → 盖时间戳回执。
 *
 * 时间口径：nowMs 由上层入参透传，本件不读系统时钟；同 nowMs 两次解析逐字段一致。
 * 覆盖口径：只取本表内该模式已配键；未配键不在本件补色，交令牌层回退。
 */
object ModeResolver {

    /** 模式决议封闭三态，与 [ModeParse] 对应并补覆盖表与时间戳。 */
    sealed interface ModeOutcome {

        /** 识别成功：[overrides] 为该模式全量覆盖快照，[nowMs] 透传入参。 */
        data class Resolved(
            val mode: ThemeMode,
            val overrides: Map<String, Int>,
            val nowMs: Long,
        ) : ModeOutcome

        /** 缺失回落：落默认档，[reason] 说明缺项口径。 */
        data class FallbackDefault(val mode: ThemeMode, val reason: String, val nowMs: Long) : ModeOutcome

        /** 非法拒绝：[key] 原样留痕，不采用该键，落默认档仅作兜底标记。 */
        data class Rejected(val key: String, val reason: String, val nowMs: Long) : ModeOutcome
    }

    /**
     * 解析入口。
     *
     * @param modeKey 模式键；null / 空白回落默认，非空未知拒绝留痕
     * @param table 模式覆盖表
     * @param nowMs 时刻戳入参（毫秒），本件不取系统时钟
     */
    fun resolve(modeKey: String?, table: ModeOverrideTable, nowMs: Long): ModeOutcome {
        return when (val parse = ModeFallback.parse(modeKey)) {
            is ModeParse.Ok -> ModeOutcome.Resolved(
                mode = parse.mode,
                overrides = table.overrideMap(parse.mode),
                nowMs = nowMs,
            )
            is ModeParse.Missing -> ModeOutcome.FallbackDefault(
                mode = ThemeMode.DEFAULT,
                reason = parse.reason,
                nowMs = nowMs,
            )
            is ModeParse.Rejected -> ModeOutcome.Rejected(
                key = parse.key,
                reason = parse.reason,
                nowMs = nowMs,
            )
        }
    }
}
