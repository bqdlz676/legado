package io.legado.app.ui.map.build.kit

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 特征种类（MAP-BUILD-01）：植被 / 灯火 / 石桥 / 建筑密度。
 *
 * 规则与模型分离：本枚举只进规则表；模型模板见 [FeatureModel]，放置结果见
 * [FeatureInstance]，三者互不持有对方可变状态。
 */
enum class FeatureKind(
    /** wire 键：规则与资产清单里种类字段的小写蛇形写法。 */
    val wire: String,
    /** 中文标签，供宿主侧直显。 */
    val label: String,
) {
    VEGETATION("vegetation", "植被"),
    LIGHT("light", "灯火"),
    STONE_BRIDGE("stone_bridge", "石桥"),
    BUILDING_DENSITY("building_density", "建筑密度");

    companion object {
        /** 按 wire 键解析；认不出回落 null，由规则集剔除并留痕。 */
        fun fromWire(raw: String?): FeatureKind? =
            entries.firstOrNull { it.wire == raw?.trim()?.lowercase() }
    }
}

/**
 * 单条特征放置规则（规则数据对象，纯不可变）。
 *
 * @param minSpacing 同种类特征在区块网格上的最小曼哈顿间距（格）。
 * @param maxPerChunk 单块内该种类特征数量上限。
 * @param weight 权重 / 优先级，排序权重降序；同权重按种类 wire 升序稳定。
 * @param seasonMask 季节位掩码：第 ordinal 位为 1 表示该季节生效；0 位掩码表示四季通用。
 */
data class FeatureRule(
    val kind: FeatureKind,
    val minSpacing: Int,
    val maxPerChunk: Int,
    val weight: Int,
    val seasonMask: Int,
)

/**
 * 特征模型模板（模型侧独立数据）：规则表只引用种类，不挂模型字段；宿主渲染时
 * 按种类取模板。模板与规则分离，换皮 / 换包不改规则表。
 */
data class FeatureModel(
    /** 模型模板键，实例引用此键。 */
    val key: String,
    /** 所属特征种类。 */
    val kind: FeatureKind,
    /** 模型缩放系数，宿主侧乘到网格尺寸上。 */
    val scale: Double,
)

/**
 * 放置结果实例（features 侧独立记录）：引用模型键与区块内坐标，不含渲染状态。
 */
data class FeatureInstance(
    /** 稳定 id：种类加块坐标加序号，存档可回源。 */
    val id: String,
    /** 所属特征种类。 */
    val kind: FeatureKind,
    /** 引用的模型模板键。 */
    val modelKey: String,
    /** 块内横向坐标（格）。 */
    val x: Int,
    /** 块内纵向坐标（格）。 */
    val z: Int,
    /** 落库时的权重，排序依据。 */
    val weight: Int,
)

/**
 * 规则集：规则列表加解析健康度标记。
 *
 * @param degraded 解析是否走过兜底（坏 JSON / 根节点错位 / 全规则失效）；宿主据此留痕。
 * @param warnings 逐条解析告警（未知枚举 / 字段错位），不抛到 UI。
 */
data class FeatureRuleSet(
    val rules: List<FeatureRule>,
    val degraded: Boolean,
    val warnings: List<String>,
) {
    companion object {
        /** 内置默认规则集：四季通用，间距 / 上限取保守档，断网 / 坏包时回落用。 */
        fun defaults(): FeatureRuleSet = FeatureRuleSet(
            rules = listOf(
                FeatureRule(FeatureKind.VEGETATION, minSpacing = 3, maxPerChunk = 6, weight = 4, seasonMask = 0),
                FeatureRule(FeatureKind.LIGHT, minSpacing = 2, maxPerChunk = 4, weight = 3, seasonMask = 0),
                FeatureRule(FeatureKind.STONE_BRIDGE, minSpacing = 5, maxPerChunk = 1, weight = 2, seasonMask = 0),
                FeatureRule(FeatureKind.BUILDING_DENSITY, minSpacing = 1, maxPerChunk = 8, weight = 1, seasonMask = 0),
            ),
            degraded = false,
            warnings = emptyList(),
        )

        /**
         * 从 JSON 解析规则集（Gson，纯 JVM）；永不抛异常。
         * 坏 JSON / 根节点非对象 → 回落 [defaults] 并置 degraded；缺字段给保守默认；
         * 未知种类枚举 → 该条剔除并记 warning，其余规则照常入库。
         */
        fun parse(json: String?): FeatureRuleSet {
            if (json.isNullOrBlank()) {
                return defaults().copy(degraded = true, warnings = listOf("规则 JSON 为空"))
            }
            val root = try {
                JsonParser.parseString(json)
            } catch (t: Throwable) {
                return defaults().copy(degraded = true, warnings = listOf("JSON 解析失败：${t.javaClass.simpleName}"))
            }
            if (root == null || !root.isJsonObject) {
                return defaults().copy(degraded = true, warnings = listOf("规则根节点不是对象"))
            }
            val obj = root.asJsonObject
            val arr = if (obj.has("rules") && obj.get("rules").isJsonArray) {
                obj.getAsJsonArray("rules")
            } else {
                null
            }
            if (arr == null) {
                return defaults().copy(degraded = true, warnings = listOf("rules 数组缺失或类型错位"))
            }
            val rules = mutableListOf<FeatureRule>()
            val warnings = mutableListOf<String>()
            arr.forEach { el ->
                if (el == null || !el.isJsonObject) {
                    warnings.add("规则条目不是对象，已跳过")
                    return@forEach
                }
                val o = el.asJsonObject
                val rawKind = o.get("kind")?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.lowercase()
                val kind = FeatureKind.fromWire(rawKind)
                if (kind == null) {
                    warnings.add("未知特征种类，规则已剔除：${rawKind ?: "null"}")
                    return@forEach
                }
                val spacing = intOr(o, "minSpacing", 1)
                val cap = intOr(o, "maxPerChunk", 4)
                val weight = intOr(o, "weight", 1)
                val mask = intOr(o, "seasonMask", 0)
                rules.add(
                    FeatureRule(
                        kind = kind,
                        minSpacing = spacing.coerceAtLeast(0),
                        maxPerChunk = cap.coerceAtLeast(0),
                        weight = weight.coerceAtLeast(0),
                        seasonMask = mask,
                    ),
                )
            }
            if (rules.isEmpty()) {
                return defaults().copy(
                    degraded = true,
                    warnings = warnings + "无有效规则，回落内置默认",
                )
            }
            return FeatureRuleSet(rules = rules, degraded = false, warnings = warnings)
        }

        /** 数值字段读取：缺失 / 类型错位 / 解析失败回落默认值，不抛穿透。 */
        private fun intOr(o: JsonObject, key: String, fallback: Int): Int {
            val v = o.get(key) ?: return fallback
            return try {
                if (v.isJsonPrimitive) v.asInt else fallback
            } catch (_: Throwable) {
                fallback
            }
        }
    }
}
