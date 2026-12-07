package io.legado.app.core.thememaplite.mode

/**
 * 模式解析封闭三态：识别成功 / 缺失回落 / 非法拒绝。
 *
 * 三态分开而不是合并成一个布尔回执：缺失（用户没选）与非法（给了个错键）
 * 在上层 UI 提示与埋点上口径不同——前者静默落默认，后者必须留痕告警。
 */
sealed interface ModeParse {

    /** 键名识别成功：[mode] 为解析出的模式。 */
    data class Ok(val mode: ThemeMode) : ModeParse

    /** 缺失（null / 空白串）：回落默认档，[reason] 说明缺项口径。 */
    data class Missing(val reason: String) : ModeParse

    /** 非法（非空未知键）：拒绝采用，[key] 原样留痕，[reason] 说明不在三档内。 */
    data class Rejected(val key: String, val reason: String) : ModeParse
}

/**
 * 模式缺失回默认 / 非法拒绝留痕内核。
 *
 * 口径：null 或空白串 = 模式缺失；非空但不识别 = 非法模式。
 * 纯函数：同入参两次解析逐字段一致；不读时钟、不持可变状态、不抛异常。
 */
object ModeFallback {

    /**
     * 解析模式键。
     * @param raw 模式键；null / 空白落 [ModeParse.Missing]；非空未知落 [ModeParse.Rejected]
     */
    fun parse(raw: String?): ModeParse {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) {
            return ModeParse.Missing(reason = "模式缺失：空串；回落默认日读档，不猜近邻模式")
        }
        val parsed = ThemeMode.fromKey(text)
        return if (parsed != null) {
            ModeParse.Ok(parsed)
        } else {
            ModeParse.Rejected(
                key = text,
                reason = "非法模式：`$text` 不在 日 / 夜 / 护眼 三档内；拒绝采用，回落默认档并留痕",
            )
        }
    }
}
