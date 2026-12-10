package io.legado.app.ui.file

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

/**
 * 字节大小纯函数换算器（功能内核，零 android / androidx import）。
 *
 * 职责边界：只做「数值 → 单位串」的换算与边界判定；不读文件系统（不取 `File.length()`）、
 * 不联网、不起线程、不就地改动入参。文件采集与展示接线归 `ui/file` 视图层，
 * 备份分卷归 `ui/backup/BackupShardPlanner`，下载队列归 `ui/download/DownloadQueuePlanner`，
 * 本件不复用也不反依赖其台账。
 *
 * 进位口径：逐级 1024 进位（二进制单位制），基准锚既有件
 * `app/src/main/java/io/legado/app/utils/ConvertExtensions.kt:27`（`KB = 1024`）；
 * 单位链止于 TB，上探落拒绝态。同一输入两次调用结果逐项一致（幂等）。
 */
object FileSizeFormatFormatter {

    /**
     * 进位基准：1024。
     *
     * 锚点：`app/src/main/java/io/legado/app/utils/ConvertExtensions.kt:27`
     * `const val KB: Long = 1024`；`:26` MB、`:25` GB 均为 1024 的整数次幂。
     */
    const val BASE: Long = 1024L

    /**
     * 保留小数位上限（兜底）。
     *
     * 兜底理由：既有件 `ConvertExtensions.kt:93` 用 `DecimalFormat("#,##0.##")` 写死两位，
     * 未留可调入口；本件保留位改为入参，上限取 4——文件大小按 1024 逐级放大，超过 4 位
     * 小数后末位已落在字节量级以下，不提供可读性增益，故不再上探。下限 0（只出整数）。
     */
    const val MAX_PRECISION: Int = 4

    /**
     * 换算主入口：负字节闸 → 零字节闸 → 保留位闸 → 单位选定 → 越界闸 → 出串。
     *
     * 任一闸不过即落对应 sealed 拒绝态，不再进入换算分支；通过后产出 [FileSizeFormatResult.Formatted]。
     */
    fun format(
        bytes: Long,
        precision: Int,
        locale: Locale,
    ): FileSizeFormatResult {
        if (bytes < 0) return FileSizeFormatResult.InvalidNegativeBytes(bytes = bytes)
        if (bytes == 0L) return FileSizeFormatResult.ZeroBytes(bytes = bytes)

        if (precision < 0) {
            return FileSizeFormatResult.InvalidPrecision(
                precision = precision,
                reason = "保留位为负：$precision；保留位须在 0..$MAX_PRECISION 之间",
            )
        }
        if (precision > MAX_PRECISION) {
            return FileSizeFormatResult.InvalidPrecision(
                precision = precision,
                reason = "保留位超上限：$precision；上限 $MAX_PRECISION（见 MAX_PRECISION 兜底理由）",
            )
        }

        val unit = selectUnit(bytes) ?: return FileSizeFormatResult.InvalidUnitOverflow(bytes = bytes)

        val nextDivisor = nextDivisorAfter(unit.divisor)
        if (nextDivisor == null) {
            return FileSizeFormatResult.InvalidOverflow(
                bytes = bytes,
                reason = "进位阈值再乘 $BASE 将超出 Long 表示范围，不回绕、不截位",
            )
        }
        if (unit == FileSizeUnit.TERABYTE && bytes >= nextDivisor) {
            return FileSizeFormatResult.InvalidUnitOverflow(bytes = bytes)
        }

        val exactBoundary = unit != FileSizeUnit.BYTE && bytes % unit.divisor == 0L
        val text = renderText(bytes = bytes, unit = unit, precision = precision, locale = locale)
        return FileSizeFormatResult.Formatted(
            bytes = bytes,
            unit = unit,
            text = text,
            isExactBoundary = exactBoundary,
            precision = precision,
        )
    }

    /** 请求对象入口：散参入口的封包形式，校验口径与 [format] 一致。 */
    fun format(request: FileSizeFormatRequest): FileSizeFormatResult =
        format(bytes = request.bytes, precision = request.precision, locale = request.locale)

    /**
     * 逐级选定单位：字节数达到下一档除数即上探，未达到则停留当前档。
     *
     * @return 选定单位；字节数已越出 TB 顶档时返回 `null`，交上层落 [FileSizeFormatResult.InvalidUnitOverflow]
     */
    private fun selectUnit(bytes: Long): FileSizeUnit? {
        var current = FileSizeUnit.BYTE
        for (next in FileSizeUnit.CHAIN.drop(1)) {
            if (bytes >= next.divisor) {
                current = next
            } else {
                break
            }
        }
        if (current == FileSizeUnit.TERABYTE) {
            val beyond = nextDivisorAfter(current.divisor) ?: return current
            if (bytes >= beyond) return null
        }
        return current
    }

    /**
     * 计算当前除数的下一档除数；倍增会溢出 Long 时返回 `null`（溢出闸，交 [FileSizeFormatResult.InvalidOverflow]）。
     *
     * 同包可见：单测直测溢出闸，不经过 Long 范围内不可达的死支路。
     */
    internal fun nextDivisorAfter(current: Long): Long? =
        if (current > Long.MAX_VALUE / BASE) null else current * BASE

    /** 出串：按保留位 HALF_UP 取整，去尾零，小数点符号取自显式入参 [locale]。 */
    private fun renderText(
        bytes: Long,
        unit: FileSizeUnit,
        precision: Int,
        locale: Locale,
    ): String {
        val scaled = BigDecimal(bytes)
            .divide(BigDecimal(unit.divisor), precision, RoundingMode.HALF_UP)
        val plain = if (scaled.compareTo(BigDecimal.ZERO) == 0) {
            "0"
        } else {
            scaled.stripTrailingZeros().toPlainString()
        }
        val separator = DecimalFormatSymbols.getInstance(locale).decimalSeparator
        val digits = if (plain.contains('.')) plain.replace('.', separator) else plain
        return "$digits ${unit.label}"
    }
}
