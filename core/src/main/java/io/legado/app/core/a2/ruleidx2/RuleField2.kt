package io.legado.app.core.a2.ruleidx2

/**
 * 字段归一与优先级钳制辅助件：倒排口径收口在此，索引件只做建表与仲裁。
 *
 * 为什么单拆：字段 / 取值的 trim 口径与优先级区间在 build、query、统计三处都要对齐；
 * 口径散点容易一处改成大小写敏感而其余漏改，故收口为纯函数辅助件。
 */
internal object RuleField2 {

    /** 字段 / 取值归一：去首尾空白；空串保持空串交由合法性判定。 */
    fun normalize(raw: String): String = raw.trim()

    /** 字段是否合法：归一后非空。 */
    fun isValidField(raw: String): Boolean = normalize(raw).isNotEmpty()

    /** 取值是否合法：归一后非空。 */
    fun isValidValue(raw: String): Boolean = normalize(raw).isNotEmpty()

    /**
     * 优先级钳制到 [0,100]。
     *
     * @return 生效优先级与是否发生钳制；未越界第二分量为 false。
     */
    fun clampPriority(p: Int): Pair<Int, Boolean> = when {
        p < 0 -> 0 to true
        p > 100 -> 100 to true
        else -> p to false
    }
}
