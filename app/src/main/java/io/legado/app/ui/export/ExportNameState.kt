package io.legado.app.ui.export

/**
 * 导出文件名裁决模型：期望文件名经过非法字符校验、扩展名切分与重名避让后的封闭结论。
 *
 * 为什么存在：落盘层在写文件前必须先拿到一个「已避开已占用名、不含非法字符」的确定名；
 * 把裁决输入口径与裁决结论（[ExportNameVerdict]）钉成不可变纯数据，接线层只读结论、
 * 不就地改名表。本件不 import 平台 / 视图类型，可在纯 JVM 下单测。
 */

/**
 * 裁决拒绝原因；每个分支对应一类显式边界，禁止用 null 或静默降级兜底。
 */
enum class ExportNameRejectReason {
    /** 期望名归一化后为空串或纯空白；不产出可用名。 */
    EMPTY_NAME,

    /** 期望名含文件系统非法字符或控制字符（`\ / : * ? " < > |` 及码位 0–31、127）。 */
    ILLEGAL_CHARACTER,

    /** 扩展名段长度超过 [ExportNameResolver.MAX_EXTENSION_LENGTH]。 */
    EXTENSION_TOO_LONG,

    /** 序号 2 到 [ExportNameResolver.MAX_SUFFIX] 全部被占用，无可避让序号。 */
    SUFFIX_EXHAUSTED,

    /** 已占名集合内混入空串 / 纯空白名；输入表本身畸形，整次裁决拒绝。 */
    OCCUPIED_INVALID,
}

/**
 * 解析后的文件名两段：主干与扩展名。
 *
 * @property stem 文件名主干（最后一个扩展名点之前的部分；前导点开头的点文件无扩展名）。
 * @property extension 扩展名段（不含点；无扩展名时为空串）。
 */
data class ExportNameParts(
    val stem: String,
    val extension: String,
)

/**
 * 文件名裁决封闭结论：可用名，或五类失败态互斥；禁 null、禁默认值兜底、禁静默降级。
 */
sealed interface ExportNameVerdict {

    /**
     * 裁决成功：给定名可用，或已追加最小可用序号避让。
     *
     * @property fullName 最终落盘用全名（含扩展名）；主干与扩展名回见 [parts]。
     * @property parts 解析后的主干与扩展名。
     * @property suffixNo 实际序号；未避让为 1，重名避让为 2、3… 起的最小可用值。
     */
    data class Available(
        val fullName: String,
        val parts: ExportNameParts,
        val suffixNo: Int,
    ) : ExportNameVerdict

    /** 期望名为空 / 纯空白；上层走空名提示，不得解释为可用名。 */
    data class EmptyName(val reason: String) : ExportNameVerdict

    /** 期望名含非法字符或控制符；[reason] 说明命中类别，本器不做字符替换。 */
    data class IllegalCharacter(val reason: String) : ExportNameVerdict

    /** 扩展名段超长；[reason] 给出现长与上限。 */
    data class ExtensionTooLong(val reason: String) : ExportNameVerdict

    /** 序号避让到顶仍被占；[reason] 说明上限值。 */
    data class SuffixExhausted(val reason: String) : ExportNameVerdict

    /** 已占名集合畸形（含空串 / 纯空白）；[reason] 说明畸形条目类别。 */
    data class OccupiedInvalid(val reason: String) : ExportNameVerdict
}
