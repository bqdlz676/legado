package io.legado.app.core.skindeepen.texture

/**
 * 叠加材质三类：纸纹 / 绢纹 / 墨晕；枚举即类别档位，不携带渲染资源引用。
 *
 * 〔为什么枚举收口〕类别集合固定三类，新增材质先扩枚举，避免上层用裸字符串比较
 * 产生拼写漂移；纯 JVM 枚举，不引平台 drawable / 资源 id。
 */
enum class TextureKind {

    /** 纸纹：纤维颗粒最疏，透明度最低，作阅读底纹不抢字。 */
    PAPER,

    /** 绢纹：经纬交织细密，颗粒居中，用于面板 / 卡片饰面。 */
    SILK,

    /** 墨晕：边缘洇染弥散，颗粒最强，用于强调块 / 印章落印。 */
    INK,
    ;

    companion object {
        /**
         * 按键名反查枚举；未知键返回 `null`，由上层落兜底口径，不抛异常、不猜最近档。
         * 比对忽略大小写，与配置文件写入口径解耦。
         */
        fun fromKey(key: String?): TextureKind? =
            values().firstOrNull { it.name.equals(key?.trim(), ignoreCase = true) }
    }
}

/**
 * 一类材质的叠加参数快照：透明度与颗粒强度均在 [0,1]。
 *
 * @param kind 材质类别，回源对照 [TextureKind]
 * @param opacity 叠加透明度 0..1：0 完全不可见，1 完全盖住下层
 * @param grain 颗粒强度 0..1：0 平滑无颗粒，1 颗粒最显
 * @param seedKey 派生本参数所用的 skin 标识回源串，便于核对确定性散列来源
 */
data class TextureParams(
    val kind: TextureKind,
    val opacity: Double,
    val grain: Double,
    val seedKey: String,
)
