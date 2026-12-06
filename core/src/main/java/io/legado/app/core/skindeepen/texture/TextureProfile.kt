package io.legado.app.core.skindeepen.texture

/**
 * 一张皮肤的材质叠加轮廓：三类材质参数 + 解析时刻戳，只读快照。
 *
 * @param skinId 皮肤标识；空白标识走兜底种子，[fallback] 标记本次是否兜底派生
 * @param resolvedAt 解析时刻，由调用方走入参 `nowMs: Long`；内核不读系统钟
 * @param fallback `true` 表示原标识空白、回落到默认种子；`false` 表示按原标识散列
 * @param params 三类材质参数，次序固定 [TextureKind.PAPER] / [TextureKind.SILK] / [TextureKind.INK]
 */
data class SkinTexture(
    val skinId: String,
    val resolvedAt: Long,
    val fallback: Boolean,
    val params: List<TextureParams>,
)

/**
 * 材质轮廓留痕：散列种子与类别计数可回源。
 *
 * 〔DUP 说明〕简单名 `Trace` 在 ramp / texture / audit 三包内各自声明，
 * 靠 FQN 隔离，包间互不 import；详见批单 §DUP。
 */
data class Trace(
    val seedChars: Int,
    val kindCount: Int,
    val fallback: Boolean,
)
