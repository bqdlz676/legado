package io.legado.app.ui2.reading.state

import io.legado.app.core.host.readprogress.ProgressState
import io.legado.app.core.host.readprogress.VolumePlan

/**
 * 落文 · 在读进度 app 面门面（纯 JVM，可单测）。
 *
 * 分卷计划 → 总进度 / 剩余页 / 分卷进度的计算规则收口在 core [ReadProgressHost]，
 * 经 [ReadProgressBridge] 转发；本对象不重复实现第二份。进度展示文案（百分比格式化）
 * 仍由 `formatProgress` 在壳层完成，core 只出 0f..1f 的进度标量。
 */
object ReadProgress {

    /**
     * 起一个计划会话桥（无状态装配，每次调用独立）；壳层可在会话内多次 [ReadProgressBridge.update]。
     *
     * @param volumes 分卷计划；空清单表示未设计划，进 Empty 态。
     */
    fun plan(volumes: List<VolumePlan>): ReadProgressBridge {
        val bridge = ReadProgressBridge()
        bridge.setPlan(volumes)
        return bridge
    }

    /**
     * 一次计算：用分卷计划播种桥，再上报当前章 / 页，返回进度快照。
     *
     * @param volumes 分卷计划；空清单表示未设计划。
     * @param chapterIndex 全局章下标（0 基）；越界由 Host 钳到末章。
     * @param pageInChapter 章内页下标（0 基）；越界由 Host 钳到末页。
     */
    fun compute(
        volumes: List<VolumePlan>,
        chapterIndex: Int,
        pageInChapter: Int,
    ): ProgressState {
        val bridge = plan(volumes)
        return bridge.update(chapterIndex, pageInChapter)
    }
}
