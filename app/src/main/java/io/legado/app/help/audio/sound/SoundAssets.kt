package io.legado.app.help.audio.sound

/** 单个音效资产规格（资源命名契约与缺口清单共用）。 */
data class SoundAssetSpec(
    val effect: SoundEffect,
    val rawResourceName: String,
    val durationMs: Int,
)

/**
 * 资源命名契约：`app/src/main/res/raw/<rawResourceName>.<ext>`，
 * 资源名与 [SoundEffect.rawResourceName] 一一对应。
 *
 * 本包只登记契约与缺口，**不生成任何音频文件**（F-36 音源：自编 MIDI + FreePats 民乐 +
 * VSCO 管弦 + 自录翻纸声，公版无版权；音效包总体积 <2MB）。
 */
object SoundAssets {

    /** 可发声事件对应的全部预期资产；显式无声事件不占资产。 */
    fun expectedAssets(): List<SoundAssetSpec> =
        SoundEffect.entries
            .filter { it.audible }
            .map { SoundAssetSpec(it, it.rawResourceName ?: error("可发声条目 ${it.effect} 缺资源名"), it.durationMs) }

    /** 尚未落地的资产缺口清单（当前 `res/raw/` 下无任何 `ink_*` 采样）。 */
    fun missingAssets(): List<SoundAssetSpec> = expectedAssets()

    /** 事件 → raw 资源名；无声事件返回 null。 */
    fun rawResourceName(effect: SoundEffect): String? = effect.rawResourceName
}
