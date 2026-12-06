package io.legado.app.core.novelty.curio.name

/**
 * 器物名校验闸：在折叠后的规范串上判空 / 长短 / 非法符号（纯规则，零平台依赖）。
 *
 * 为什么独立成件：折叠只管字形清洗，校验只管边界口径；两件分开，上层既可只清洗
 * （预计算指纹）也可清洗 + 校验（入库前把关），职责不重叠。本件不抛异常、不返 `null`，
 * 所有边界落封闭 [Gate] 分支交上层穷尽处理。
 */
object NameValidator {

    /**
     * 校验闸封闭结果：通过 / 空名 / 过短 / 过长 / 非法符号五态，穷尽无遗漏。
     *
     * 为什么 sealed：边界不写进类型就一定会漏成 `null` 或静默降级；上层按分支穷尽处理。
     */
    sealed class Gate {

        /** 通过：规范串长度落在 [NameCleaner.MIN_NAME_LENGTH]..[NameCleaner.MAX_NAME_LENGTH]。 */
        data class Ok(val length: Int) : Gate()

        /** 空名：折叠后串长为 0；不产规范名。 */
        object Empty : Gate()

        /** 过短：规范串短于 [NameCleaner.MIN_NAME_LENGTH]（下限调整后才有非空短名态）。 */
        data class TooShort(val length: Int) : Gate()

        /** 过长：规范串长于 [NameCleaner.MAX_NAME_LENGTH]；不静默截断，交上层改名或拒录。 */
        data class TooLong(val length: Int) : Gate()

        /** 非法符号：规范串残留非字母 / 数字字符（直调本闸绕过清洗时才可能命中）。 */
        data class IllegalSymbol(val cleaned: String) : Gate()
    }

    /**
     * 对折叠后的规范串过闸。
     *
     * 校验顺序：空名 → 非法符号 → 过短 → 过长 → 通过。前置闸在前，任一命中即返回，
     * 不继续往下比长度。纯函数、确定性；同一串两次调用结论逐字段一致。
     *
     * @param cleaned [NameCleaner.fold] 产出的规范串；也允许直调方手拼串过闸。
     */
    fun gate(cleaned: String): Gate {
        if (cleaned.isEmpty()) return Gate.Empty
        // 非法符号先于长度判：残留符号的串即使够长也不应当成专名入库。
        val hasIllegal = cleaned.any { !it.isLetterOrDigit() }
        if (hasIllegal) return Gate.IllegalSymbol(cleaned)
        if (cleaned.length < NameCleaner.MIN_NAME_LENGTH) return Gate.TooShort(cleaned.length)
        if (cleaned.length > NameCleaner.MAX_NAME_LENGTH) return Gate.TooLong(cleaned.length)
        return Gate.Ok(cleaned.length)
    }
}
