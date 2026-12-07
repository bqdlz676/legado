package io.legado.app.core.a11yspeak.verbosity

/**
 * 朗读详略三档：简读（只报标题正文）/ 常读（加夹批）/ 全读（含引用页码）。
 *
 * 为什么固定三档：档位口径要与上层设置项一一对应；新增档位只改本枚举与档位画像表。
 */
enum class VerbosityLevel {
    /** 简读：最省播报时长，只留骨架内容。 */
    BRIEF,

    /** 常读：默认中档，骨架加夹批。 */
    STANDARD,

    /** 全读：全部角色成文，不做角色过滤。 */
    FULL,
}

/**
 * 档位解析结果（不可变）。
 *
 * @param level 解析后落定的档位。
 * @param fallback 输入是否走了兜底（null / 空白 / 未知 → 中档）；供留痕对账。
 */
data class ParsedLevel(
    val level: VerbosityLevel,
    val fallback: Boolean,
)

/**
 * 档位解析纯计算件：缺档 / 未知档一律回中档 [VerbosityLevel.STANDARD]。
 *
 * 为什么不抛异常：详略档位是用户可错选、可缺省的输入，兜底比崩溃可靠；
 * 兜底事实通过 [ParsedLevel.fallback] 透出，不让上层误判为显式选中。
 */
object VerbosityLevels {

    /**
     * 解析入口。
     *
     * 口径：大小写不敏感；`null`、空白、非枚举字面值均落中档并标 `fallback = true`。
     */
    fun parse(raw: String?): ParsedLevel = when (raw?.trim()?.uppercase()) {
        "BRIEF" -> ParsedLevel(VerbosityLevel.BRIEF, fallback = false)
        "STANDARD" -> ParsedLevel(VerbosityLevel.STANDARD, fallback = false)
        "FULL" -> ParsedLevel(VerbosityLevel.FULL, fallback = false)
        // 缺档回中档：不猜偏高档（全读），也不收窄到简读，保守取常读。
        else -> ParsedLevel(VerbosityLevel.STANDARD, fallback = true)
    }
}
