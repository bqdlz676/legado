package io.legado.app.core.a2.sort2

/**
 * 键序校验结论。
 *
 * @param keys 校验通过后的有效键序列
 * @param valid 键序组合是否可用
 * @param reason 非法原因留痕；有效时为空串
 */
data class OrderSpec(
    val keys: List<SortKey>,
    val valid: Boolean,
    val reason: String,
)

/**
 * 键序解析支路：校验空键表与重名键，排序器只接收通过校验的键序。
 *
 * 为什么校验独立成件：排序器主链路负责比较与落位，键序合法性是另一类规则；拆开后
 * 增补校验口径（如键名空白）不必改动比较器实现。
 */
object OrderResolver {

    /**
     * 解析键序列：空表判非法；同名键重复判非法；其余原样放行。
     */
    fun resolve(keys: List<SortKey>): OrderSpec {
        if (keys.isEmpty()) {
            return OrderSpec(emptyList(), valid = false, reason = "键表为空")
        }
        val names = keys.map { it.name }
        if (names.distinct().size != names.size) {
            return OrderSpec(keys, valid = false, reason = "存在重名排序键")
        }
        if (names.any { it.isBlank() }) {
            return OrderSpec(keys, valid = false, reason = "存在空白键名")
        }
        return OrderSpec(keys, valid = true, reason = "")
    }
}
