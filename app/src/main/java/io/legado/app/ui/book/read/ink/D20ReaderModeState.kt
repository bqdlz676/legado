package io.legado.app.ui.book.read.ink

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * D20 古今排版模式 · 壳层状态（交付 1 接线）。
 *
 * 职责：持有横排开关状态、派生基线预设 [ReaderPreset]，并在切排前后保留阅读位置快照。
 * 偏好读写不落在本类：构造灌入 [onPersistEnabled] 回调，由宿主控制器接偏好端口；
 * 本类为纯状态 + 纯判定，可离线 JVM 单测。
 *
 * 位置保留口径（「切排后不丢当前阅读位置」）：
 *  - 阅读位置真值唯一在 `ReadBook`（章序号 / 章内偏移 / 页序号），本类只记一份壳层快照；
 *  - [toggle] 翻转方向时不清空 [position]，回位由宿主按快照回源 ReadBook；
 *  - 本类不改引擎签名、不直接换 PageDelegate，横排委托切换由宿主引擎通道承担。
 *
 * 预设取值单源：[ReaderPresets.byScript]，本类不另造字号 / 行距 / 列距数值。
 */
class D20ReaderModeState(
    initialEnabled: Boolean,
    private val onPersistEnabled: (Boolean) -> Unit = {},
) {
    private var enabled by mutableStateOf(initialEnabled)

    /** 当前预设：由基线 [ReaderPresets] 装配；缺省为现代横排，竖排是可切换支线。 */
    val preset: ReaderPreset
        get() = ReaderPresets.byScript(
            if (enabled) ReaderScript.ModernHorizontal else ReaderScript.ClassicalVertical,
        )

    val isHorizontal: Boolean get() = preset.isHorizontal

    /** 切排前记录的阅读位置；`null` = 尚无位置快照。 */
    var position by mutableStateOf<ReadingPosition?>(null)
        private set

    /** 宿主从 ReadBook 回源后灌入当前位置；负值由 ReadBook 夹取，本处只记录快照。 */
    fun updatePosition(chapterIndex: Int, chapterPos: Int, pageIndex: Int) {
        position = ReadingPosition(chapterIndex, chapterPos, pageIndex)
    }

    /** 翻转古 / 今模式；位置原样保留，持久化交宿主回调落偏好。返回翻转后的预设。 */
    fun toggle(): ReaderPreset {
        enabled = !enabled
        onPersistEnabled(enabled)
        return preset
    }

    /** 进程重建后用快照恢复位置记录；`null` 清空快照，不抛异常。 */
    fun restorePosition(pos: ReadingPosition?) {
        position = pos
    }
}

/**
 * 阅读位置快照（章序号 / 章内偏移 / 页序号）。
 * 与 `ReadBook.durChapterIndex` / `durChapterPos` / `durPageIndex` 同口径，仅作壳层保留记录。
 */
data class ReadingPosition(
    val chapterIndex: Int,
    val chapterPos: Int,
    val pageIndex: Int,
)
