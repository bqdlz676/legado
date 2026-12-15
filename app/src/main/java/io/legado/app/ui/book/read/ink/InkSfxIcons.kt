package io.legado.app.ui.book.read.ink

import io.legado.app.audio.SfxMode
import io.legado.app.ui.components.InkIconSet

/**
 * 阅读底栏音频三态 → 矢量图标映射（切片-24 `InkIconSet.AUDIO_STATES` 落点）。
 *
 * 为什么映射单独收成纯 JVM 对象：底栏 [InkBottomBar] 只负责把当前态交给 Compose 渲染，
 * 枚数与顺序的断言由普通 JVM 单测钉在本对象上，不依赖 Android runtime、不测像素。
 *
 * 语义对应（D27 §2.1 三态逐字口径，与 [SfxMode.entries] code 顺序同源）：
 *  - [SfxMode.ALL] 全响（音效 + BGM）→ [InkIconSet.AUDIO_ON]；
 *  - [SfxMode.SFX_ONLY] 仅音效（BGM 关）→ [InkIconSet.AUDIO_EFFECTS]；
 *  - [SfxMode.MUTED] 已静音（音效 / BGM 均不启）→ [InkIconSet.AUDIO_OFF]。
 */
object InkSfxIcons {

    /** 单态解析：未知枚举不可能出现（枚举封闭），分支不收尾兜底。 */
    fun iconFor(mode: SfxMode): Int = when (mode) {
        SfxMode.ALL -> InkIconSet.AUDIO_ON
        SfxMode.SFX_ONLY -> InkIconSet.AUDIO_EFFECTS
        SfxMode.MUTED -> InkIconSet.AUDIO_OFF
    }

    /** 三态按 code 顺序陈列的图标清单，供单测断言枚数与顺序与 [InkIconSet.AUDIO_STATES] 一致。 */
    val ordered: List<Int> = SfxMode.entries.map { iconFor(it) }
}
