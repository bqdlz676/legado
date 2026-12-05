package io.legado.app.core.a2.sym2

/**
 * 单个作用域帧（辅助件）。
 *
 * 为什么帧与表分开：作用域进 / 出栈只动这一帧的声明映射，符号表内核不直接持有
 * 可变 map 细节；帧内声明按入表顺序留存，供画像件对账声明序号。
 *
 * @param depth 帧深度，0 为全局帧
 */
class Scope2(val depth: Int) {

    private val declarations = LinkedHashMap<String, Symbol2>()

    /** 帧内按名查表；未命中返回 null。 */
    fun lookup(name: String): Symbol2? = declarations[name]

    /** 帧内登记一个符号；返回旧值（同层重名时非 null）。 */
    fun put(symbol: Symbol2): Symbol2? = declarations.put(symbol.name, symbol)

    /** 帧内已声明符号的只读视图，按入表顺序。 */
    fun symbols(): List<Symbol2> = declarations.values.toList()

    /** 帧内声明个数。 */
    fun size(): Int = declarations.size
}
