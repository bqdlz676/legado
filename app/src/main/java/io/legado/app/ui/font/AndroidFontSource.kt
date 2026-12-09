package io.legado.app.ui.font

/*
 * 〔冻结 2026-11-30 · U9 去视觉重做〕旧实现逻辑冻结：本单只加本注释、不改代码行为。
 * 本类是 FontSourcePort 的 Android 宿主实现；资产读取编排参照 core/port/FontSourcePort.kt，
 * 平台装配留视觉侧，后续迁移单再按端口接线。
 */

import android.content.Context
import io.legado.app.help.data.DataAssets

/**
 * [FontAssetSource] 的 Android 实现：经统一门面 [DataAssets] 读内置字体子集（包优先、内置回落）。
 * 全程不抛异常：读不到返回空集合 / null，由注册表走系统字体兜底，不出现空白页。
 */
internal class AndroidFontSource(context: Context) : FontAssetSource {

    // 形参 context 仅保留构造兼容（InkFontLoader 接线传参）；实际读取已收口到门面，不持有 AssetManager。

    override fun listAssets(dir: String): List<String> = runCatching {
        // 门面合并内置目录与已装包成员；目录不存在返空列表，注册表据此判 MissingAsset。
        DataAssets.list(dir).toList()
    }.getOrDefault(emptyList())

    override fun assetSize(assetPath: String): Long? = runCatching {
        // 子集 ≤ 200KB，流内 available 即全长；不用 openFd，避免压缩资产打不开。
        DataAssets.open(assetPath)?.use { it.available().toLong() }
    }.getOrNull()

    override fun openAsset(assetPath: String): ByteArray? = runCatching {
        // 缺件返 null；注册表按 LoadFailed 处理，上层回落系统字体。
        DataAssets.readBytes(assetPath)
    }.getOrNull()
}
