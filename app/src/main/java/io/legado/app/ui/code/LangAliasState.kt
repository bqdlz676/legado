package io.legado.app.ui.code

/**
 * 一条语言条目：原始标识经归一后落到的规范名，以及该规范名是否可走高亮着色。
 *
 * 为什么存在：别名表以「规范名 + 别名集合 + 是否可高亮」三元组登记，归一器只查表不
 * 拼字符串；`highlightable` 把「已知语言」与「已知但不高亮（如纯文本）」区分开，
 * 避免调用方把纯文本条目也送进高亮引擎。
 *
 * @property canonical 规范名（小写、稳定标识，作为高亮引擎 / 分词器的入参）。
 * @property aliases 别名集合，含规范名自身；查表时统一按小写命中。
 * @property highlightable 该规范名是否可高亮；纯文本类条目为 false。
 */
data class LangAliasEntry(
    val canonical: String,
    val aliases: Set<String>,
    val highlightable: Boolean,
)

/**
 * 归一拒绝原因枚举：非法 / 越界输入显式落分支，禁止静默吞成纯文本或猜一个语言。
 */
enum class AliasRejectReason {
    /** 标识超长：码元数超过 [AliasConfig.maxIdentifierChars]。 */
    TOO_LONG,

    /** 标识含非法字符：不在字母 / 数字 / 下划线 / 连字符 / 点 / 加号 / 井号允许集内。 */
    ILLEGAL_CHARACTER,
}

/**
 * 语言别名归一结果 sealed 状态：已归一 / 别名命中 / 回退纯文本 / 空标识推断 / 拒绝，
 * 五个分支各自携带原始标识、规范名或可读原因。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方不能拿到 `null` 或默认语言兜底；
 * 未知标识落 [FallbackPlainText] 并带原因，禁止静默当成纯文本高亮；空标识落
 * [EmptyIdentifier]，由上下文（代码块位置、相邻语言）另行推断，本件不猜具体语言。
 */
sealed interface LangAliasState {

    /**
     * 已归一：输入大小写折叠后与规范名一致，无需别名换算。
     *
     * @property canonical 规范名（小写）。
     * @property highlightable 是否可高亮，口径同 [LangAliasEntry.highlightable]。
     */
    data class Normalized(
        val canonical: String,
        val highlightable: Boolean,
    ) : LangAliasState

    /**
     * 别名命中：输入经别名表换算到规范名。
     *
     * @property raw 原始标识（已裁首尾空白，保留原始大小写）。
     * @property canonical 归一后的规范名（小写）。
     * @property highlightable 是否可高亮。
     */
    data class AliasHit(
        val raw: String,
        val canonical: String,
        val highlightable: Boolean,
    ) : LangAliasState

    /**
     * 回退纯文本：标识不在别名表内，整段按纯文本处理、不高亮；原因注明支持集口径。
     *
     * @property raw 原始标识（可能为 null）。
     * @property reason 回退原因与已知语言口径。
     */
    data class FallbackPlainText(
        val raw: String?,
        val reason: String,
    ) : LangAliasState

    /**
     * 空标识：输入为 null 或空白串，按上下文推断，本状态不携带具体语言猜测。
     *
     * @property reason 空标识原因与后续推断口径。
     */
    data class EmptyIdentifier(
        val reason: String,
    ) : LangAliasState

    /**
     * 拒绝：标识超长或含非法字符，不做归一、不进回退，交调用方报错或剔除。
     *
     * @property reason 拒绝类别。
     * @property detail 可读细节（实际长度 / 非法字符位置或取值），供接线层展示。
     */
    data class Rejected(
        val reason: AliasRejectReason,
        val detail: String,
    ) : LangAliasState
}

/**
 * 归一状态机事件：驱动 [LangAliasMachine] 在 [LangAliasState] 之间迁移。
 */
sealed interface LangAliasEvent {

    /**
     * 请求归一：携带待归一的原始标识（可能为 null）；机器按纯函数口径产出下一状态。
     *
     * @property raw 围栏信息串里的语言标识。
     */
    data class Resolve(
        val raw: String?,
    ) : LangAliasEvent

    /** 复位：回到空标识初始态，清空上一轮归一结果。 */
    object Reset : LangAliasEvent
}

/**
 * 归一阈值配置：所有数字常量集中在此，散落在归一器里的魔法数一律视为缺陷。
 *
 * @property maxIdentifierChars 语言标识码元数上限（UTF-16 代码单元，与 Kotlin `String.length` 同口径）。
 */
data class AliasConfig(
    val maxIdentifierChars: Int,
) {

    companion object {
        /**
         * 默认配置。
         *
         * 兜底口径（W21：规格切片未单列代码块围栏信息串长度上限，自报理由）：
         * [maxIdentifierChars] = 20。常见语言标识最长为 `objective-c`（11 码元），
         * 20 留出短别名与带版本号后缀（如 `json5`、`c++`）的余量；超过此长度基本属
         * 粘贴串 / 整段代码误入围栏信息串，应拒绝而非强行归一。规格若后续给出围栏
         * 信息串长度口径，本常量须同步一处。
         */
        val default: AliasConfig = AliasConfig(
            maxIdentifierChars = 20,
        )
    }
}
