package io.legado.app.core.host.frostglass

/**
 * 磨砂毛玻璃纯数据模型（东方美学 · 暖金辉光 · 磨砂质感）。
 *
 * 本包解决的问题：把壳层下发的磨砂档位 / 自定义外观规格 / 设备模糊能力归一成纯 JVM
 * 不可变快照；内置档位规格、越界钳制、低端机降档、能力回落规则收口在 Host。不持有
 * UI / 平台类型，独立声明自己的事件、标记与状态枚举，不引用其他 host 包（siblingFree）。
 * 数值口径保守：模糊半径、染色透明度与饱和度都收在省电省内存的窄域内。
 */

/** 玻璃磨砂档位：NONE 通透不磨 / LIGHT 轻磨 / MEDIUM 中磨 / HEAVY 重磨。 */
enum class GlassMode {
    NONE,
    LIGHT,
    MEDIUM,
    HEAVY,
}

/**
 * 玻璃外观规格（不可变，外部只读）。
 *
 * @property blurRadiusDp 模糊半径（dp），合法域 [0, 32]。
 * @property tintAlpha 染色透明度，合法域 [0, 0.5]。
 * @property saturate 饱和度倍率，合法域 [1, 1.5]。
 * @property borderAlpha 描边透明度（本包不做钳制，由壳层取色口径约束）。
 */
data class GlassSpec(
    val blurRadiusDp: Float,
    val tintAlpha: Float,
    val saturate: Float,
    val borderAlpha: Float,
)

/**
 * 玻璃视图快照（不可变）。
 *
 * @property mode 当前磨砂档位。
 * @property spec 生效外观规格。
 * @property supported 设备是否支持模糊；false 时一律回落通透态。
 */
data class GlassState(
    val mode: GlassMode,
    val spec: GlassSpec,
    val supported: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [FrostGlassHost]。 */
sealed interface FrostGlassEvent {
    /** 切到指定磨砂档位。 */
    data class SetMode(val mode: GlassMode) : FrostGlassEvent

    /** 下发自定义外观规格（覆盖当前档位内置规格，档位保持不变）。 */
    data class SetSpec(val spec: GlassSpec) : FrostGlassEvent

    /** 上报设备模糊能力是否可用。 */
    data class SetSupported(val on: Boolean) : FrostGlassEvent

    /** 复位到未初始化态。 */
    data object Reset : FrostGlassEvent
}

/** 本包内收口标记：常规接受 / 被拒 / 非法输入 / 覆盖内置 / 能力回落 / 越界钳制 / 自动降档 / 命中缓存。 */
enum class FrostGlassMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** Failed 下被挡回的动作（空态可再携入覆盖）。 */
    REJECTED,

    /** 非法输入（非有限浮点等），状态不变并进 Failed。 */
    INVALID,

    /** 自定义规格覆盖了档位内置规格。 */
    OVERRIDDEN,

    /** 设备不支持模糊，回落通透态。 */
    FALLBACK,

    /** 规格字段越界被钳在合法域内。 */
    CLAMPED,

    /** 低端机按模糊半径自动降一档。 */
    AUTODOWN,

    /** 切回档位时直接命中已缓存的自定义规格。 */
    CACHED,
}

/** 宿主四态：Ready / Degraded（有 fallback / autoDown）/ Empty（未设模式）/ Failed（携带 reason）。 */
enum class FrostGlassStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
