package io.legado.app.core.compute.card.watermark.mark

/**
 * 为什么需要它：水印在摘录卡上有三种落点——角标小印、整幅斜纹、底部署名条；
 * 后续留痕、平铺预算与署名版式都要先认类型再走各自策略。纯枚举，不持平台对象。
 */
enum class WatermarkKind {
    /** 角标署名：贴角小印，只占一个锚点格位。 */
    CornerStamp,

    /** 整幅斜纹：满版平铺的旋转重复格纹。 */
    DiagonalTile,

    /** 底部署名条：贴底通栏的作者 / 出处行。 */
    FooterSignature,
}
