package io.legado.app.core.sourcedeepen.version

/**
 * 版本解析状态三态；纯标签枚举，不散字符串。
 *
 * 为什么分三态：缺失（空串）与非法（形如 `1.2.abc`）置信度不同——缺失按最旧兜底，
 * 非法不参与新旧排名，回执必须把二者区分开，避免上层把坏串误判成旧版本。
 */
enum class ParseState {

    /** 三段（或不足三段）均为非负整数，可参与语义版本比较。 */
    OK,

    /** 原始串空白：视为缺失版本号，按最旧处理。 */
    MISSING,

    /** 含非数字段、空段或段数超限：兜底不抛，标记为不可比。 */
    INVALID,
}

/**
 * 解析后的语义版本号（纯 JVM 只读数据）。
 *
 * @param major 主版本号；状态非 OK 时恒为 0，仅作占位，不参与比较
 * @param minor 次版本号；缺段补 0
 * @param patch 修订号；缺段补 0
 * @param state 解析状态，见 [ParseState]
 * @param raw 触发解析的原始串，留痕回源用
 */
data class SemVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val state: ParseState,
    val raw: String,
)

/**
 * 新旧判定结果；相对左侧标签（a）表述。
 *
 * 为什么单列 UNCOMPARABLE：任一侧为非法串时不强行排名，避免把 `1.2.abc` 这类
 * 坏串错判成旧版或新版；不可比是显式结论，而不是静默相等。
 */
enum class CompareVerdict {

    /** 左侧版本高于右侧。 */
    NEWER,

    /** 左侧版本低于右侧。 */
    OLDER,

    /** 双侧同状态且数值相等（含双侧都缺失）。 */
    EQUAL,

    /** 任一侧非法：不参与排名，留痕后出不可比结论。 */
    UNCOMPARABLE,
}
