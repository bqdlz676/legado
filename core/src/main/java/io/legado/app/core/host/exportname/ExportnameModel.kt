package io.legado.app.core.host.exportname

/**
 * 批注划线导出 · 文件名生成模型（书名 + 日期序号 + 后缀；非法字符替换与长度截断）。
 * 纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明请求、结果与动作集合，
 * 不引用其他 host 包。
 */

/**
 * 文件名生成请求。
 *
 * @property bookTitle 原始书名。
 * @property nowMs 生成时刻（epoch 毫秒，纯入参；不读系统钟）。
 * @property sequence 当日导出序号（非负整数）。
 * @property suffix 文件后缀名；空白落默认后缀。
 */
data class NameRequest(
    val bookTitle: String,
    val nowMs: Long,
    val sequence: Int,
    val suffix: String,
)

/**
 * 文件名生成结果快照（不可变，外部只读）。
 *
 * @property fileName 最终落盘文件名（不含目录）。
 * @property sanitizedTitle 清洗截断后的书名段。
 * @property sequence 实际写入文件名的序号。
 * @property truncated 书名段是否因超长被截断。
 * @property fallback 清洗后书名为空、是否启用兜底书名。
 */
data class NameResult(
    val fileName: String,
    val sanitizedTitle: String,
    val sequence: Int,
    val truncated: Boolean,
    val fallback: Boolean,
)

/** 事件封闭集合：视觉侧发动作，命名规则收口在 [ExportnameHost]。 */
sealed interface NameEvent {

    /** 按请求装配一个导出文件名。 */
    data class Compose(val request: NameRequest) : NameEvent

    /** 数据源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : NameEvent

    /** 复位：清空命名结果。 */
    data object Reset : NameEvent
}

/** 处置标记：PLAIN 规整；SANITIZED 非法字符已替换；TRUNCATED 书名已截断；FALLBACK 启用兜底书名；INVALID 请求非法。 */
enum class NameVerdict { PLAIN, SANITIZED, TRUNCATED, FALLBACK, INVALID }

/** 宿主四态：Ready 规整出名；Degraded 经清洗 / 截断 / 兜底；Empty 未出名；Failed 数据源缺失。 */
enum class NameStage { Ready, Degraded, Empty, Failed }

/** 文件名中必须替换的非法字符集合。 */
const val ILLEGAL_FILE_CHARS: String = "/\\:*?\"<>|"

/** 书名段最大长度（字符数）；超出部分截断。 */
const val MAX_TITLE_LEN: Int = 40

/** 后缀空白时的默认后缀。 */
const val DEFAULT_SUFFIX: String = "txt"

/** 清洗后书名为空时的兜底书名。 */
const val FALLBACK_TITLE: String = "未命名"
