package io.legado.app.ui.file

import java.util.Locale

/**
 * 落文 · 字节数到可读单位串的换算状态机（纯 Kotlin，零 android / androidx 依赖）。
 *
 * 为什么独立成件：换算口径（进位基准 / 单位链 / 保留位 / 边界态）与展示接线拆开，
 * 状态类型先钉死，格式化器只消费本件；后续接 Compose 层或换单位制（十进制千进）都不动类型面。
 *
 * 语义边界（六类，全部在类型层显式表达，禁 `null`、禁静默降级、禁空白态）：
 * 1. 负字节（异常数据）→ [FileSizeFormatResult.InvalidNegativeBytes]，拒入不按零兜底；
 * 2. 零字节 → [FileSizeFormatResult.ZeroBytes]，确定序，不出带单位的占位串；
 * 3. 恰好等于进位边界（所选单位除数的整数倍、无余数）→ [FileSizeFormatResult.Formatted]
 *    内 `isExactBoundary = true`，确定序，不四舍五入造小数；
 * 4. 保留位为负（或超出上限）→ [FileSizeFormatResult.InvalidPrecision]，整请求拒绝；
 * 5. 单位越界（超出 TB 一档，本件单位链不再上探）→ [FileSizeFormatResult.InvalidUnitOverflow]；
 * 6. 超大值溢出 Long（内部进位阈值倍增会超出 Long 表示范围）→
 *    [FileSizeFormatResult.InvalidOverflow]，不回绕成负数、不截位。
 *
 * 纯度承诺：只做数值与字符串换算；不读文件系统、不碰 Android API、不就地改动入参；
 * 区域设置（小数点 / 分隔符号）由调用方显式注入 [Locale]，不取平台默认值。
 */

/**
 * 进位单位链：字节 → KB → MB → GB → TB，逐级 1024 进位。
 *
 * 常量锚点（既有件 `app/src/main/java/io/legado/app/utils/ConvertExtensions.kt`）：
 * - `:27` `const val KB: Long = 1024`；
 * - `:26` `const val MB: Long = 1048576`；
 * - `:25` `const val GB: Long = 1073741824`；
 * - `:89` 既有单位表 `arrayOf("b", "kb", "M", "G", "T")` 止于 T，本件单位链同序同止。
 *
 * 字节档（divisor = 1）为兜底：既有件未单列字节除数常量，按「1 字节 = 1」恒等关系取 1。
 *
 * @param divisor 换算到本单位所需除的字节除数；本单位串为 `bytes / divisor`
 * @param label 单位文本；本件统一大写首字母（B/KB/MB/GB/TB），与既有件大小写不一的
 *   `kb/M/G/T` 展示口径不同，分域说明见交付报告冲突矩阵
 */
enum class FileSizeUnit(
    val divisor: Long,
    val label: String,
) {

    /** 字节档：`bytes < 1024` 时停留本档，除数 1。 */
    BYTE(1L, "B"),

    /** 千字节档：除数 1024（锚 `ConvertExtensions.kt:27`）。 */
    KILOBYTE(1024L, "KB"),

    /** 兆字节档：除数 1_048_576（锚 `ConvertExtensions.kt:26`）。 */
    MEGABYTE(1_048_576L, "MB"),

    /** 吉字节档：除数 1_073_741_824（锚 `ConvertExtensions.kt:25`）。 */
    GIGABYTE(1_073_741_824L, "GB"),

    /** 太字节档：单位链顶档；再上一档越界，落 [FileSizeFormatResult.InvalidUnitOverflow]。 */
    TERABYTE(1_099_511_627_776L, "TB"),
    ;

    companion object {
        /** 单位链顺序表；规划器按此表逐级上探，越界判定以表尾为顶。 */
        val CHAIN: List<FileSizeUnit> = entries.toList()
    }
}

/**
 * 换算请求：字节数 + 保留小数位 + 区域设置，三者均由调用方显式给出。
 *
 * @param bytes 待换算字节数；负数属异常数据，格式化器拒入
 * @param precision 保留小数位；`0` 表示只出整数；负数或超 [FileSizeFormatFormatter.MAX_PRECISION]
 *   属非法请求
 * @param locale 区域设置；决定小数点符号，格式化器不读取平台默认 Locale
 */
data class FileSizeFormatRequest(
    val bytes: Long,
    val precision: Int,
    val locale: Locale,
)

/**
 * 字节大小换算的封闭结论：成功出串与各类边界态互斥；可空判断在类型层显式表达，
 * 调用方必须穷尽分支，不允许取默认值兜底。
 */
sealed interface FileSizeFormatResult {

    /**
     * 换算成功：已选定单位并产出可读串。
     *
     * @param bytes 原始字节数（原值保留备查）
     * @param unit 选定的进位单位
     * @param text 产出的单位串（数值 + 空格 + 单位标签）
     * @param isExactBoundary 命中进位边界：`bytes` 为所选单位除数的整数倍、无余数；
     *   为 `true` 时数值恰为整数，不四舍五入造小数
     * @param precision 实际生效的保留小数位
     */
    data class Formatted(
        val bytes: Long,
        val unit: FileSizeUnit,
        val text: String,
        val isExactBoundary: Boolean,
        val precision: Int,
    ) : FileSizeFormatResult

    /**
     * 零字节：确定序；不出 `0 B` 之外的占位态，不挂单位。
     *
     * @param bytes 实际零值（恒为 0，保留字段以便上层核对入参）
     */
    data class ZeroBytes(val bytes: Long) : FileSizeFormatResult

    /**
     * 负字节：异常数据；整请求拒绝，不按零大小兜底、不取绝对值。
     *
     * @param bytes 实际负字节值（原值保留备查）
     */
    data class InvalidNegativeBytes(val bytes: Long) : FileSizeFormatResult

    /**
     * 保留位非法：负数或超出上限；属请求配置错误，待修正后可重试。
     *
     * @param precision 实际收到的保留位值
     * @param reason 非法原因（中文短句，可直接展示给上层核对）
     */
    data class InvalidPrecision(val precision: Int, val reason: String) :
        FileSizeFormatResult

    /**
     * 单位越界：字节数已超出单位链顶档 TB 之上一档；本件不上探 PB/EB，整请求拒绝。
     *
     * @param bytes 实际字节数
     */
    data class InvalidUnitOverflow(val bytes: Long) : FileSizeFormatResult

    /**
     * 超大值溢出 Long：内部进位阈值倍增会超出 Long 表示范围；不回绕成负数、不截位。
     *
     * @param bytes 触发溢出判定的字节数
     * @param reason 溢出原因（中文短句，可直接展示给上层核对）
     */
    data class InvalidOverflow(val bytes: Long, val reason: String) :
        FileSizeFormatResult
}
