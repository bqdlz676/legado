package io.legado.app.core.dict.ci

import java.nio.charset.StandardCharsets

/**
 * LDIC 二进制格式常量与头校验。
 *
 * 格式来源（以构建脚本为准，禁止凭猜改解析器）：
 * - 写入：`data_scripts/build_dict.py :: write_ldic`（:367-385）
 * - 解码同构：`data_scripts/build_dict.py :: read_ldic`（:347-365）
 * - 旧运行时读：`app/src/main/java/io/legado/app/help/CompactDict.kt`
 * - 格式逆向备案：`data_scripts/probe-zh-ci.py :: decode_ldic`（:56-78）
 *
 * 布局（大端；键按 UTF-16BE 码位序，与 String.compareTo 二分一致）：
 * - 偏移 0   4B  magic  ASCII `LDIC`
 * - 偏移 4   4B  int32BE count   词条总数
 * - 偏移 8   4B  int32BE idxOff  索引区起始偏移（当前脚本恒为 16）
 * - 偏移 12  4B  int32BE dataOff 数据区起始偏移（= 16 + count×4）
 * - 偏移 16  count×4B 索引区：count×int32BE，值为相对 dataOff 的偏移
 * - dataOff  末尾  数据区：每条 UTF-8 `key\trest\n`
 *
 * rest 槽位：`zh_ci.bin` = 释义\tsource\tconfidence；
 * `ci_pinyin.bin` = 拼音\tsource\tconfidence；`ci_prefix.txt` 为纯文本 `首字\t词1,词2…`。
 *
 * 【改动须同步 build 脚本】本件任何布局 / 字段调整，必须同步改
 * `build_dict.py::write_ldic` / `read_ldic` 与 `probe-zh-ci.py::decode_ldic`，
 * 单边改解析器会造成运行时与产物漂移。当前脚本未写独立版本字节，受理版本口径由
 * magic + 头不变量（count / idxOff / dataOff 合法、索引与数据区不越界）共同承担；
 * 后续脚本若增版本槽，须在此读取并与 [FORMAT_VERSION] 比对，不符落 [HeaderCheck.UnsupportedFormat]。
 */
object CiFormat {

    /** 格式魔数（ASCII 4 字节）。 */
    const val MAGIC: String = "LDIC"

    /** 本内核受理的布局版本；脚本增不兼容改动时在此升版。 */
    const val FORMAT_VERSION: Int = 1

    /** 头固定字节数：magic(4) + count(4) + idxOff(4) + dataOff(4)。 */
    const val HEADER_BYTES: Int = 16

    /** 单个 int32 大端字段字节数；索引条目同为 4B。 */
    const val INT32_BYTES: Int = 4

    /** 记录内字段分隔符；记录结束符。 */
    const val FIELD_SEP: Char = '\t'
    const val RECORD_SEP: Char = '\n'

    /** 解码后的头字段快照。 */
    data class Header(
        val count: Int,
        val idxOff: Int,
        val dataOff: Int,
    )

    /** 头校验结论：受理通过；格式不支持（不抛异常，由上层记降级留痕）。 */
    sealed interface HeaderCheck {

        /** 头合法，附解码后的 [Header]。 */
        data class Ok(val header: Header) : HeaderCheck

        /** 格式不支持：魔数不符 / 头字段非法 / 索引或数据区越界；[reason] 供体检页回源。 */
        data class UnsupportedFormat(val reason: String) : HeaderCheck
    }

    /**
     * 校验字节blob 头并解出 [Header]。
     *
     * 不抛异常：长度不足、魔数不符、不变量非法、区域越界一律返 [HeaderCheck.UnsupportedFormat]；
     * 只有通过全部不变量才返 [HeaderCheck.Ok]。
     */
    fun check(blob: ByteArray): HeaderCheck {
        if (blob.size < HEADER_BYTES) {
            return HeaderCheck.UnsupportedFormat("头不足 $HEADER_BYTES 字节（实测 ${blob.size}）")
        }
        val magic = String(blob, 0, MAGIC.length, StandardCharsets.US_ASCII)
        if (magic != MAGIC) {
            return HeaderCheck.UnsupportedFormat("magic 不符：$magic ≠ $MAGIC")
        }
        val count = beInt(blob, 4)
        val idxOff = beInt(blob, 8)
        val dataOff = beInt(blob, 12)
        if (count <= 0) return HeaderCheck.UnsupportedFormat("头字段非法：count=$count")
        if (idxOff <= 0) return HeaderCheck.UnsupportedFormat("头字段非法：idxOff=$idxOff")
        if (dataOff <= idxOff) {
            return HeaderCheck.UnsupportedFormat("头字段非法：dataOff=$dataOff ≤ idxOff=$idxOff")
        }
        // 索引区末端按 Long 算：count×4 在 Int 内回绕会把越界闸误放行，对齐 TerrariumTile 像素数 Long 比较口径。
        val indexEnd = idxOff.toLong() + count.toLong() * INT32_BYTES
        if (indexEnd > blob.size) {
            return HeaderCheck.UnsupportedFormat("索引区越界：indexEnd=$indexEnd > blob=${blob.size}")
        }
        if (dataOff > blob.size) {
            return HeaderCheck.UnsupportedFormat("数据区越界：dataOff=$dataOff > blob=${blob.size}")
        }
        return HeaderCheck.Ok(Header(count, idxOff, dataOff))
    }

    /** 读大端 int32；调用方须保证 [offset] 起 4 字节在 blob 内（头校验已收口）。 */
    internal fun beInt(blob: ByteArray, offset: Int): Int =
        (blob[offset].toInt() and 0xFF shl 24) or
            (blob[offset + 1].toInt() and 0xFF shl 16) or
            (blob[offset + 2].toInt() and 0xFF shl 8) or
            (blob[offset + 3].toInt() and 0xFF)
}
