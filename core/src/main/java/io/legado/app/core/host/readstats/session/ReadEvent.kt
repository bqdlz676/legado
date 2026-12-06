package io.legado.app.core.host.readstats.session

/**
 * 翻页/阅读事件输入模型：为什么单独成件——会话分段器与速度估计都要消费同一串事件，
 * 把时刻、章号、字符偏移三处字段稳定在一处定义，避免两个口径各自解析事件、字段漂移。
 *
 * 纯度约束：时刻一律由上层事件携带入参注入，本件不读系统钟、不碰 IO、不引随机；
 * 同一串事件反复切分结论恒定，可离线回放与单测复现。
 *
 * @param atMs 事件时刻（epoch 毫秒，非负由调用方保证）。
 * @param chapterIndex 落点章号；相邻事件章号不同即判章节切换边界。
 * @param positionChars 全书字符偏移（非负）；相邻事件的差值即本段前进或回读字数。
 */
data class ReadEvent(
    val atMs: Long,
    val chapterIndex: Int,
    val positionChars: Int,
)
