package io.legado.app.core.a2.urlpart2

/**
 * URL 部件三态标记（包内自声明，不跨包引用）：
 * - PLAIN：scheme / host / port / path / query 切分与编码还原直出。
 * - ASSUMED：首尾空白推定剥离，或百分号编码残缺按字面保留；原值留痕在 raw。
 * - CLAMPED：端口号越出 0..65535 区间，收口到上界后继续。
 * - INVALID：缺 scheme 分隔、scheme 非法、主机为空、端口非数字等不可解析口径。
 */
enum class UrlPart2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 非法字符留痕：源串下标与字符本体。
 * 为什么带下标：上层校对链路要能回到原文定位误识别位，只记字符种类无法回源。
 */
data class UrlIllegalChar2(val index: Int, val ch: Char)

/**
 * URL 部件回执（只读，纯计算产物；不引 java.net，纯字符扫描）。
 *
 * @property raw 输入原文
 * @property scheme 协议名（小写）；非法态为 null
 * @property host 主机名（小写）；无主机段为 null
 * @property port 端口号；缺省与默认端口省略态为 null
 * @property portOmitted 端口是否按默认省略（含未显式给端口）
 * @property path 路径段（未解码原样）
 * @property query 查询串；null 记无 query
 * @property fragment 片段标识；null 记无 fragment
 * @property decodedPath 路径百分号编码还原结果；非法态为 null
 * @property reencoded 还原后再编码的规范形态；非法态为 null
 * @property illegalChars 非法字符下标留痕；空列表记无非法字符
 * @property mark 三态标记
 * @property issue 失败 / 推定说明，仅留痕不参与计算
 */
data class UrlParts2(
    val raw: String,
    val scheme: String?,
    val host: String?,
    val port: Int?,
    val portOmitted: Boolean,
    val path: String,
    val query: String?,
    val fragment: String?,
    val decodedPath: String?,
    val reencoded: String?,
    val illegalChars: List<UrlIllegalChar2>,
    val mark: UrlPart2Mark2,
    val issue: String?,
)
