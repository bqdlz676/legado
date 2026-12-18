package io.legado.app.ui.map.sandbox

/**
 * 沙盘场景标量快照（纯 JVM，不可变）。
 *
 * 为什么是标量 + id 而不是「场景对象」：每帧新建一个场景对象意味着每帧都在给 GC 交垃圾，
 * 60fps 下就是一秒 60 个对象；而渲染真正需要的只有这几个数。六字段口径来自
 * `docs/规格-名著沙盘空间-v2.md` §五，增删字段要先改规格。
 *
 * 字段含义：
 * - `sceneId`：场景实例号，切换书籍 / 重进沙盘时递增，供动画判断「是否换场」；
 * - `bookKey`：四部之一，字符串本身不可变、共享同一个实例，不产生分配；
 * - `camX/camY/camZoom`：相机标量；
 * - `progress`：0..1 的入画进度（进场动画用）；
 * - `selectedNodeId`：当前选中，无选中为 null。
 */
data class SandboxFrameSnapshot(
    val sceneId: Long = 0L,
    val bookKey: String = "",
    val camX: Float = 0f,
    val camY: Float = 0f,
    val camZoom: Float = 1f,
    val progress: Float = 0f,
    val selectedNodeId: String? = null,
) {
    /** 派生：是否在进场动画中。 */
    val settling: Boolean get() = progress < 1f

    /** 派生：是否换过场（两层快照的 sceneId 不同）。 */
    fun changedSceneFrom(prev: SandboxFrameSnapshot?): Boolean =
        prev == null || prev.sceneId != sceneId || prev.bookKey != bookKey
}

/**
 * 快照复用器：每帧只改标量，不新建列表、不新建场景对象。
 *
 * 用法：持有一个实例，每帧 `fill(...)` 后 `toSnapshot()` 得到不可变快照交给绘制层；
 * 若绘制层需要「上一帧」做插值，再留一个 `toSnapshot()` 的结果即可，两个对象是常数级。
 *
 * 为什么不直接用 data class 的 copy：copy 每帧也会产一个对象，且调用点要写全参数；
 * 复用器把「可变中间态」和「不可变快照」分开，改字段的意图也更清楚。
 */
class SandboxFrameSnapshotBuilder {

    private var sceneId: Long = 0L
    private var bookKey: String = ""
    private var camX: Float = 0f
    private var camY: Float = 0f
    private var camZoom: Float = 1f
    private var progress: Float = 0f
    private var selectedNodeId: String? = null

    fun scene(id: Long, key: String): SandboxFrameSnapshotBuilder = apply {
        sceneId = id
        bookKey = key
    }

    fun camera(x: Float, y: Float, zoom: Float): SandboxFrameSnapshotBuilder = apply {
        camX = x
        camY = y
        camZoom = zoom
    }

    fun progress(p: Float): SandboxFrameSnapshotBuilder = apply {
        progress = p.coerceIn(0f, 1f)
    }

    fun selected(id: String?): SandboxFrameSnapshotBuilder = apply {
        selectedNodeId = id
    }

    fun toSnapshot(): SandboxFrameSnapshot = SandboxFrameSnapshot(
        sceneId = sceneId,
        bookKey = bookKey,
        camX = camX,
        camY = camY,
        camZoom = camZoom,
        progress = progress,
        selectedNodeId = selectedNodeId,
    )
}
