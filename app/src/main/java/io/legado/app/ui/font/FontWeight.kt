package io.legado.app.ui.font

/**
 * 字重层级与角色 → 字重映射（B-S2，纯 Kotlin，平台无关，普通 JVM 单测可直驱）。
 *
 * 规格锚点：`docs/落文-规格切片/切片-14-字体系统.md:7`
 *  - 标题：思源宋体 SemiBold；注音小字：Noto Sans SC Light；
 *  - 正文宋体 / 数字 Inter / 等宽 JetBrains Mono：Regular。
 *
 * 〔单源口径〕字重层级与数字 token 只在本件声明；角色 → 字重映射只在 [FontRoleWeightMap]
 * 一张表落定。消费方不许另写裸字重数值，也不许在本层引用 Android / Compose 平台字重类型；
 * 平台 `Typeface` / `FontWeight` 适配归接线层。
 *
 * 〔边界〕token 区间 [MIN_TOKEN, MAX_TOKEN]；区间外的数字不映射到任何层级，
 * [fromToken] 返回 `null`，不按最近层级静默兜底。
 */
enum class FontWeightLevel(
    /** 字重数字 token（与平台字重口径同向：300 / 400 / 600 / 700）。 */
    val token: Int,
    /** 规格原文标签，留痕给断言与日志。 */
    val specLabel: String,
) {

    /** 注音小字：Noto Sans SC Light（300）。 */
    LIGHT(300, "Light 注音小字"),

    /** 正文 / 数字 / 等宽：Regular（400）。 */
    REGULAR(400, "Regular 正文 / 数字 / 等宽"),

    /** 标题：思源宋体 SemiBold（600）。 */
    SEMI_BOLD(600, "SemiBold 标题"),

    /** 系统兜底加粗：子集缺失由 Paint / Typeface 合成粗重时对齐（700）。 */
    BOLD(700, "Bold 系统兜底加粗");

    companion object {

        /** 字重 token 合法下界（Light）。 */
        const val MIN_TOKEN: Int = 300

        /** 字重 token 合法上界（Bold）。 */
        const val MAX_TOKEN: Int = 700

        /**
         * 按 token 反查层级；无匹配返回 `null`，不做就近归并。
         * @param token 字重数字 token；须落在 [MIN_TOKEN, MAX_TOKEN] 且为已登记层级。
         */
        fun fromToken(token: Int): FontWeightLevel? =
            entries.firstOrNull { it.token == token }
    }
}

/**
 * 角色 → 字重唯一映射表（单源）。
 *
 * 新增 [FontRole] 角色时必须在本表补一行；漏配编译期即由穷尽 [when] 暴露，
 * 不在消费方临时判裸数值。
 */
object FontRoleWeightMap {

    /** 取角色声明字重；穷尽分支覆盖全部既有角色。 */
    fun weightOf(role: FontRole): FontWeightLevel = when (role) {
        FontRole.BODY_SERIF -> FontWeightLevel.REGULAR
        FontRole.TITLE_SERIF -> FontWeightLevel.SEMI_BOLD
        FontRole.LABEL_SANS -> FontWeightLevel.LIGHT
        FontRole.NUMBER_TABULAR -> FontWeightLevel.REGULAR
        FontRole.MONO -> FontWeightLevel.REGULAR
    }

    /** 取角色字重数字 token；便捷收口，等价 `weightOf(role).token`。 */
    fun tokenOf(role: FontRole): Int = weightOf(role).token
}
