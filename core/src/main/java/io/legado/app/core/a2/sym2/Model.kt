package io.legado.app.core.a2.sym2

/**
 * 符号表三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：声明落在当前作用域、引用在同层命中，无兜底情形。
 * - [ASSUMED] 推定：引用未在内层命中，沿作用域栈回退到外层同名符号。
 * - [CLAMPED] 钳制：标识符名超出长度档位，截到上限长度后再入表。
 * - [INVALID] 非法：空名声明、同层重名冲突、引用完全未声明。
 */
enum class SymMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 符号类别体例。
 *
 * 为什么单列枚举：上层审计要区分变量 / 常量 / 函数 / 类型 / 形参的同名冲突，
 * 混在一个布尔标志里无法分桶统计。
 */
enum class SymbolKind2 { VAR, CONST, FUNC, TYPE, PARAM }

/**
 * 已入表符号的不可变画像。
 *
 * @param name 规范化后的标识符名
 * @param kind 符号类别
 * @param scopeDepth 声明所在作用域深度，0 为全局层
 * @param ordinal 入表序号（先声明者序号小）
 */
data class Symbol2(
    val name: String,
    val kind: SymbolKind2,
    val scopeDepth: Int,
    val ordinal: Int,
)

/**
 * 一次声明回执。
 *
 * @param symbol 入表符号；同层重名冲突时回写已存在的旧符号
 * @param mark 三态标记
 * @param note 判定说明（重名层级、截短原因等），便于上层对账
 */
data class Declare2(
    val symbol: Symbol2?,
    val mark: SymMark2,
    val note: String,
)

/**
 * 一次引用解析回执。
 *
 * @param symbol 命中符号；未声明时为 null
 * @param mark 三态标记
 * @param scopeDepth 命中的作用域深度；未命中为 -1
 * @param note 判定说明
 */
data class Resolve2(
    val symbol: Symbol2?,
    val mark: SymMark2,
    val scopeDepth: Int,
    val note: String,
)
