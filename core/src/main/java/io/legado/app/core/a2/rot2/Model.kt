package io.legado.app.core.a2.rot2

/**
 * 文本置换三态标记（包内自声明，不跨包引用）：
 * - PLAIN：列转置 / 行轮转 / 可逆性自校验正常完成，无推定、钳制、非法情形。
 * - ASSUMED：空输入推定态；空串回执留空串基线，不冒充有效置换结果。
 * - CLAMPED：越界钳制态；列数超出文本长度口径、位移未按行取模，按长度 / 取模后落结果。
 * - INVALID：非法条目态；列数非正等参数不可解析，回执占位不参与回环。
 */
enum class RotMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 行轮转方向：LEFT 左移（首字符移到末尾）；RIGHT 右移（尾字符移到开头）。 */
enum class RotDir2 { LEFT, RIGHT }

/** 一次列转置回执：置换后文本 + 三态标记。 */
data class Transpose2Result(val text: String, val mark: RotMark2)

/** 一次行轮转回执：轮转后文本 + 三态标记。 */
data class RowRotate2Result(val text: String, val mark: RotMark2)

/** 可逆性自校验回执：回环是否还原原文 + 三态标记。 */
data class Roundtrip2Report(val ok: Boolean, val mark: RotMark2)
