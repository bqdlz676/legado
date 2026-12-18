package io.legado.app.ui.map.device

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * 图形接口分套键：材质包按本机 GL 接口取套位。
 *
 * 为什么只列两档：地图端现存落地口径为 GLES 系；Vulkan 后端在 high 档后端键出现，
 * 材质套位仍按接口选择，接口套位缺失时回落到通用材质包键。
 */
enum class GraphicsApi(val key: String) {

    /** OpenGL ES 3.x 套位。 */
    OGLES3("ogles3"),

    /** OpenGL ES 2.x 套位。 */
    OGLES2("ogles2");

    companion object {
        /** 按键取枚举；空 / 未知键回落 OGLES3 主套位。 */
        fun fromKey(key: String?): GraphicsApi {
            val normalized = key?.trim().orEmpty()
            return values().firstOrNull { it.key == normalized } ?: OGLES3
        }
    }
}

/**
 * 预加载策略：场景材质 / 地形块在进场前后的预热力度。
 *
 * 本件只携策略键值，预热调度由调度层消费，策略本身不读系统 API。
 */
enum class PreloadPolicy(val key: String) {

    /** 激进预热：high 档进场前预热材质与地形块。 */
    AGGRESSIVE("aggressive"),

    /** 均衡预热：balanced 档按视图需要预热。 */
    BALANCED("balanced"),

    /** 惰性预热：low 档只挂当前视图必需资产。 */
    LAZY("lazy");

    companion object {
        /** 按键取枚举；空 / 未知键回落 BALANCED，不猜激进或惰性。 */
        fun fromKey(key: String?): PreloadPolicy {
            val normalized = key?.trim().orEmpty()
            return values().firstOrNull { it.key == normalized } ?: BALANCED
        }
    }
}

/**
 * 非核心特效开关集合。
 *
 * 边界口径：本件只绑定阴影 / 体积雾 / Bloom / 点光源 / 反射五类非核心特效；
 * 地形网格、标签、路线等核心可见内容不在本策略内降级，档位表无权削减。
 */
data class TierEffects(
    /** 阴影投影开关。 */
    val shadow: Boolean,
    /** 体积雾开关。 */
    val volumetricFog: Boolean,
    /** Bloom 辉光开关。 */
    val bloom: Boolean,
    /** 点光源开关。 */
    val pointLights: Boolean,
    /** 屏幕反射开关。 */
    val reflections: Boolean,
)

/**
 * 单档位平台策略：后端键 / 材质包键 / 预加载策略 / 非核心特效开关。
 *
 * 不可变：字段全为 val；本件只做档位选择，不接 GL 管线、不直读系统渲染 API。
 */
data class TierStrategy(
    /** 档位键：low / balanced / high。 */
    val tier: String,
    /** 渲染后端键（gles / vulkan 等）；后端落地另立里程碑，本件只携键值。 */
    val renderBackend: String,
    /** 材质包键（已按图形接口分套选定）。 */
    val materialBundle: String,
    /** 预加载策略。 */
    val preload: PreloadPolicy,
    /** 非核心特效开关。 */
    val effects: TierEffects,
)

/**
 * 设备档位表运行期策略入口（MAP-ATLAS-01 底座）。
 *
 * 职责：读平台档位表原文，按请求档位与本机图形接口选定后端键 / 材质包键 /
 * 预加载策略 / 非核心特效开关；不静默削减核心画质，不保帧率靠减粒子。
 *
 * 回落链：请求档位 → 表内 default_tier 档 → [FALLBACK] 全量兜底。
 * 档位表缺失 / 空白 / 畸形 / 根非对象 / 无 tiers 表时整体回落 balanced 画像，
 * 不抛异常穿透装配链。
 *
 * 纯 JVM：不引用 Android 类型与 Compose 状态，可离线单测钉住回落口径。
 */
object PlatformTierPolicy {

    /** 平台配置资产路径（相对 assets 根）；运行期装配侧按此路径读取档位表。 */
    const val ASSET_PATH: String = "presets/platform/platform_configuration.json"

    /** 缺档位 / 表失败时回落的默认档位键。 */
    const val DEFAULT_TIER: String = "balanced"

    /** 兜底后端键：兼容基线后端。 */
    const val FALLBACK_BACKEND: String = "gles"

    /** 兜底材质包键：通用均衡包。 */
    const val FALLBACK_BUNDLE: String = "bundle_balanced"

    /**
     * 全量兜底策略：档位表缺失 / 畸形 / 档位找不到时整体回落 balanced 档画像，
     * 不静默削核心画质；非核心特效按 balanced 行口径取值。
     */
    val FALLBACK: TierStrategy = TierStrategy(
        tier = DEFAULT_TIER,
        renderBackend = FALLBACK_BACKEND,
        materialBundle = FALLBACK_BUNDLE,
        preload = PreloadPolicy.BALANCED,
        effects = TierEffects(
            shadow = true,
            volumetricFog = true,
            bloom = false,
            pointLights = true,
            reflections = false,
        ),
    )

    /**
     * 解析档位表并选定策略。
     *
     * @param json 档位表原文；null 视同缺件
     * @param tier 请求档位键；null / 空白走表内 default_tier
     * @param api 本机图形接口，用于材质包 ogles3 / ogles2 分套选择
     * @return 选定档位策略；任何解析失败回落 [FALLBACK]
     */
    fun resolve(
        json: String?,
        tier: String? = null,
        api: GraphicsApi = GraphicsApi.OGLES3,
    ): TierStrategy {
        val root = runCatching {
            JsonParser.parseString(json.orEmpty()).takeIf { it.isJsonObject }?.asJsonObject
        }.getOrNull() ?: return FALLBACK

        val tiers = root.getAsJsonObject("tiers") ?: return FALLBACK
        val defaultTier = readString(root, "default_tier").ifEmpty { DEFAULT_TIER }
        val requested = tier?.trim().orEmpty()

        // 请求档行：仅当 tier 非空且在 tiers 表中命中时才取该行；未命中为 null。
        val requestedRow = if (requested.isNotEmpty()) tiers.getAsJsonObject(requested) else null
        val picked = requestedRow ?: tiers.getAsJsonObject(defaultTier) ?: return FALLBACK

        // 标签必须跟随实际生效的行：请求档命中时用 requested；未命中回落到默认行时，
        // 后端 / 材质包 / 预加载 / 特效开关也全部来自默认行，tier 标签须随行一起回落，
        // 否则标签与画像错配（例如未知档位被标成请求键，却套 balanced 画像）。
        val pickedKey = if (requestedRow != null) requested else defaultTier
        return parseTier(picked, pickedKey, api)
    }

    /** 解析单档位对象；逐字段缺失回落默认，单字段类型错误不连坐整档。 */
    private fun parseTier(obj: JsonObject, tierKey: String, api: GraphicsApi): TierStrategy {
        val backend = readString(obj, "render_backend").ifEmpty { FALLBACK_BACKEND }
        val bundle = resolveBundle(obj, api)
        val preload = PreloadPolicy.fromKey(readString(obj, "preload"))
        val effects = TierEffects(
            shadow = readBool(obj, "shadow", FALLBACK.effects.shadow),
            volumetricFog = readBool(obj, "volumetric_fog", FALLBACK.effects.volumetricFog),
            bloom = readBool(obj, "bloom", FALLBACK.effects.bloom),
            pointLights = readBool(obj, "point_lights", FALLBACK.effects.pointLights),
            reflections = readBool(obj, "reflections", FALLBACK.effects.reflections),
        )
        return TierStrategy(
            tier = tierKey,
            renderBackend = backend,
            materialBundle = bundle,
            preload = preload,
            effects = effects,
        )
    }

    /**
     * 材质包分套选择：优先 material_bundles 内按图形接口的套位；
     * 套位缺失 / 空值回落旧键 material_bundle；再缺回落 [FALLBACK_BUNDLE]。
     */
    private fun resolveBundle(obj: JsonObject, api: GraphicsApi): String {
        val bundles = obj.getAsJsonObject("material_bundles")
        val apiBundle = bundles?.let { readString(it, api.key) }.orEmpty()
        if (apiBundle.isNotEmpty()) return apiBundle
        return readString(obj, "material_bundle").ifEmpty { FALLBACK_BUNDLE }
    }

    /** 取字符串原值；非字符串 / 缺失返空串，由调用方回落默认。 */
    private fun readString(obj: JsonObject, key: String): String =
        runCatching {
            obj.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()
        }.getOrElse { "" }

    /** 取布尔原值；非布尔 / 缺失回落 [default]。 */
    private fun readBool(obj: JsonObject, key: String, default: Boolean): Boolean =
        runCatching {
            obj.get(key)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: default
        }.getOrElse { default }
}
