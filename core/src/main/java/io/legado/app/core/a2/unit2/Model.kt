package io.legado.app.core.a2.unit2

/**
 * 单位换算三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：同制现代单位换算，系数与精度档位均无兜底。
 * - [ASSUMED] 推定：年代未明或古今混算，换算系数按通行教材口径推定。
 * - [CLAMPED] 钳制：换算量纲为负或结果越界，钳到合法边界。
 * - [INVALID] 非法：单位未收录、两类量纲互算、输入非有限数。
 */
enum class UnitMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 量纲体例：长度 / 重量 / 容量。
 */
enum class UnitKind2 { LENGTH, WEIGHT, CAPACITY }

/**
 * 年代口径：现代制 / 古制 / 未注明。
 */
enum class Era2 { MODERN, ANCIENT, UNKNOWN }

/**
 * 精度档位：粗算 2 位小数 / 常算 4 位 / 精算 8 位。
 */
enum class Precision2(val decimals: Int) {
    ROUGH(2),
    NORMAL(4),
    FINE(8),
}

/**
 * 单位定义（不可变画像）。
 *
 * @param symbol 规范名
 * @param kind 量纲
 * @param era 年代口径
 * @param factorToBase 折到本量纲基准单位的系数（长度基准米、重量基准克、容量基准升）
 * @param aliases 别名 / 符号写法
 */
data class UnitDef2(
    val symbol: String,
    val kind: UnitKind2,
    val era: Era2,
    val factorToBase: Double,
    val aliases: List<String>,
)

/**
 * 换算回执。
 *
 * @param value 换算结果（按精度档位修约）
 * @param kind 量纲
 * @param from 源单位规范名
 * @param to 目标单位规范名
 * @param mark 三态标记
 * @param assumedEra 推定所依据的年代口径；无推定为 null
 * @param note 判定说明
 */
data class ConvResult2(
    val value: Double,
    val kind: UnitKind2,
    val from: String,
    val to: String,
    val mark: UnitMark2,
    val assumedEra: Era2?,
    val note: String,
)
