package io.legado.app.core.host.card

/**
 * D29 卡片外观槽位声明（外部可注入；core 只命名槽位与取值范围语义，不持有任何具体值）。
 *
 * 〔边界口径〕本文件不出现任何色值、dp 数值、字体族、颗粒贴图或绘制调用；枚举 / 数据类
 * 只是槽位名与档位语义。具体取哪套颜色、圆角几 dp、阴影多高、颗粒强度多少，由视觉侧
 * （或外部使用者）实现 [CardAppearanceProvider] 注入。core main 侧零 android / androidx import。
 */

/** 底面外观族语义名；不绑定具体色值，具体底色由实现方按档位注入。 */
enum class FillKind {
    /** 纸白类浅底（旧 cardPaper 槽位）。 */
    Paper,

    /** 中性着色浅底（按需 tint 的变体槽位）。 */
    Tinted,

    /** 暗色底（旧分享卡 Dark 变体槽位）。 */
    Dark,

    /** 护眼米绿底（旧分享卡 EyeCare 变体槽位）。 */
    EyeCare,

    /** 宣纸暖米底（旧分享卡 Rice 变体槽位）。 */
    Rice,

    /** 透明底（无底面槽位，如无框设置行）。 */
    Transparent,
}

/** 阴影层级档位名；不持有 elevation dp 数值，只表达「无 / 低 / 常 / 抬升 / 下压」五档语义。 */
enum class ShadowTier {
    /** 无投影（禁用态 / 无框行 / 浮层例外）。 */
    None,

    /** 低层级投影（轻抬档）。 */
    Low,

    /** 常态投影档位。 */
    Default,

    /** 抬升投影档位（悬浮 / 可强调）。 */
    Elevated,

    /** 下压投影档位（按压瞬时）。 */
    Pressed,
}

/** 圆角档位名；不持有 dp 数值，只表达轮廓软硬语义。 */
enum class RadiusLevel {
    /** 直角。 */
    Sharp,

    /** 弱圆角。 */
    Soft,

    /** 常规圆角（旧 16dp 卡面槽位）。 */
    Round,

    /** 胶囊 / 全圆角（旧空态按钮 20dp 胶囊槽位）。 */
    Pill,
}

/** 间距档位名；不持有 dp 数值，只表达疏密语义。 */
enum class SpacingLevel {
    /** 紧凑（行内密集标注）。 */
    Compact,

    /** 常规（卡片栅格气口）。 */
    Normal,

    /** 宽松（空态居中堆叠）。 */
    Loose,
}

/**
 * 颗粒材质槽位。
 * @param enabled 是否叠加材质颗粒；false 时强度区间无意义
 * @param intensityRange 颗粒强度语义区间 0f（不可见）..1f（峰值）；null = 本槽位不约束强度，由实现方自定
 */
data class GrainSlot(
    val enabled: Boolean,
    val intensityRange: ClosedRange<Float>?,
)

/**
 * 外观槽位注入接口：外部使用者实现本接口，把自选的配色 / 阴影 / 圆角 / 间距 / 颗粒
 * 组合接到卡片内核；core 只按 [CardHostContract.CardInteraction] 状态查询槽位档位。
 *
 * 实现约束：方法返回值不得携带平台类型（android.graphics.Color / androidx Dp 等）；
 * 需要具体数值的视觉层在自己的实现类里完成档位 → 数值 / 色值的映射。
 */
interface CardAppearanceProvider {

    /** 底面槽位：按当前交互态返回外观族语义名。 */
    fun backgroundFill(state: CardHostContract.CardInteraction): FillKind

    /** 阴影层级槽位：按当前交互态返回投影档位。 */
    fun shadowTier(state: CardHostContract.CardInteraction): ShadowTier

    /** 圆角槽位：返回轮廓档位（状态无关，整卡统一）。 */
    fun cornerRadius(): RadiusLevel

    /** 间距槽位：返回疏密档位（状态无关）。 */
    fun spacing(): SpacingLevel

    /** 颗粒槽位：返回是否叠加材质颗粒与强度语义区间。 */
    fun grain(): GrainSlot
}

/**
 * Noop 占位实现：装配缺失时返回最低档中性槽位，供视觉侧按「未配置」兜底，不崩。
 * 本类不给任何具体色值 / 数值，仅让接口在缺省装配下有确定返回。
 */
class NoopCardAppearanceProvider : CardAppearanceProvider {
    override fun backgroundFill(state: CardHostContract.CardInteraction): FillKind = FillKind.Transparent
    override fun shadowTier(state: CardHostContract.CardInteraction): ShadowTier = ShadowTier.None
    override fun cornerRadius(): RadiusLevel = RadiusLevel.Soft
    override fun spacing(): SpacingLevel = SpacingLevel.Normal
    override fun grain(): GrainSlot = GrainSlot(enabled = false, intensityRange = null)
}
