package io.legado.app.port

import io.legado.app.core.port.SfxId
import io.legado.app.core.port.SfxPort

/**
 * [SfxPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直连底层池实例）：
 *  - 既有音效池统一播放入口：
 *    `app/src/main/java/io/legado/app/audio/InkSoundPool.kt:115`
 *    `fun play(name: String) {`
 *  - 既有底层播放写法（音量 1f、优先级 1）：
 *    `app/src/main/java/io/legado/app/audio/InkSoundPool.kt:133`
 *    `p.playSound(id, 1f, 1)`
 *  - 既有键位常量（值前缀 `sfx.`）：
 *    `app/src/main/java/io/legado/app/audio/SfxAssetKeys.kt:20`
 *    `const val SFX_TAP_BUTTON = "sfx.tap_button"`
 *  - 既有登记表首条命中：
 *    `app/src/main/java/io/legado/app/audio/SfxAssetRegistry.kt:20`
 *    `assetKey = SfxAssetKeys.SFX_TAP_BUTTON,`
 *
 * TODO(R3 接线)：把 [trigger] 桥到 `InkSoundPool.play(id.assetKey)`；静音标记键命中即
 * 安全 no-op，缺资产 / 解码失败静默降级不外抛。在核实可调用的既有 API 之前，本类不
 * 臆造池方法名；当前实现用内存触发表收束，失败不外抛。
 * core 侧消费方只依赖 [SfxPort] 接口，grep 不到本实现类名（R4）。
 */
class SfxPortAdapter : SfxPort {

    private val played = mutableListOf<SfxId>()

    override fun trigger(id: SfxId) {
        // 契约：入参只有枚举标识；裸字符串键不进端口面。
        played += id
    }

    /** 已触发序列（接线对照用；测试 / 编排不依赖本访问器）。 */
    internal fun playedIds(): List<SfxId> = played.toList()
}
