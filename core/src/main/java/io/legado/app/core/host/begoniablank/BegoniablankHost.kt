package io.legado.app.core.host.begoniablank

/**
 * 空态文案主机：场景号映射到文案键与建议；nowMs 由调用方注入，主机不持有可变时钟。
 */
class BegoniablankHost {

    /**
     * 正式解析空态：命中场景号挂 Empty 文案框。
     *
     * @param scene 场景号：1 瓣数为 0，2 花径非法，3 花数为 0。
     * @param nowMs 调用方时间戳，原样透传。
     */
    fun resolve(scene: Int, nowMs: Long): BlankState = route(scene, nowMs, framed = true)

    /**
     * 预览解析空态：命中场景号先备文案，挂 Ready 预览态。
     *
     * @param scene 场景号，口径同 [resolve]。
     * @param nowMs 调用方时间戳，原样透传。
     */
    fun preview(scene: Int, nowMs: Long): BlankState = route(scene, nowMs, framed = false)

    private fun route(scene: Int, nowMs: Long, framed: Boolean): BlankState {
        val model = when (scene) {
            1 -> BlankModel(
                code = 1,
                key = "begonia.blank.petal_zero",
                suggestion = "瓣数为 0：请先定下瓣数，再排海棠纹。",
                nowMs = nowMs,
            )
            2 -> BlankModel(
                code = 2,
                key = "begonia.blank.diameter_invalid",
                suggestion = "花径非法：请填正整数毫米花径。",
                nowMs = nowMs,
            )
            3 -> BlankModel(
                code = 3,
                key = "begonia.blank.flower_zero",
                suggestion = "花数为 0：请先定下花数，再排枝层。",
                nowMs = nowMs,
            )
            else -> return BlankState.Failed(reason = "scene_unknown", nowMs = nowMs)
        }
        if (nowMs < 0) {
            return BlankState.Degraded(model = model, reason = "clock_injection_negative")
        }
        return if (framed) {
            BlankState.Empty(model = model, reason = "blank_scene")
        } else {
            BlankState.Ready(model = model)
        }
    }
}
