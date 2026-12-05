package io.legado.app.core.a2.attrs2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：键值切分、引号包裹与转义还原均无兜底情形。
 * - [ASSUMED] 推定：裸记号无 `=` 按布尔属性落空值；未知转义序列字面保留。
 * - [CLAMPED] 钳制：属性引号到串尾未闭合，取值夹回串尾边界。
 * - [INVALID] 非法：空键、整串空白无可切分属性。
 */
enum class Attrs2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单条属性回执。
 *
 * @param key 属性名
 * @param value 解码后属性值（引号已去包裹、转义已还原）
 * @param quoted 原始值是否被成对引号包裹
 * @param duplicate 同名键是否为重复出现（末次写入 map）
 * @param mark 三态标记
 */
data class Attr2(
    val key: String,
    val value: String,
    val quoted: Boolean,
    val duplicate: Boolean,
    val mark: Attrs2Mark2,
)

/**
 * 属性串回执（只读）。
 *
 * @param entries 属性条目列表（保留每次出现，重复键不合并条目）
 * @param map 末次写入口径的键值映射
 * @param duplicateKeys 重复键名单（按第二次出现顺序，去重）
 * @param emptyKeys 空值键名单（值为空串）
 * @param mark 三态标记
 */
data class Attrs2Result2(
    val entries: List<Attr2>,
    val map: Map<String, String>,
    val duplicateKeys: List<String>,
    val emptyKeys: List<String>,
    val mark: Attrs2Mark2,
)
