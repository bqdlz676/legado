package io.legado.app.utils.canvasrecorder

import androidx.annotation.CallSuper
import java.util.concurrent.atomic.AtomicLong

abstract class BaseCanvasRecorder : CanvasRecorder {

    private val state = CanvasRecorderState()

    override fun invalidate() {
        state.invalidate()
    }

    @CallSuper
    override fun recycle() {
        state.invalidate()
    }

    protected fun markRecordingStarted() {
        state.markRecordingStarted()
    }

    @CallSuper
    override fun endRecording() {
        state.markRecordingFinished()
    }

    override fun isDirty(): Boolean {
        return state.isDirty()
    }

    override fun isLocked(): Boolean {
        return false
    }

    /** 是否需要重录：脏且未锁定才录，锁定期间不打断正在进行的录制。 */
    override fun needRecord(): Boolean {
        return isDirty() && !isLocked()
    }

}

/**
 * 录制脏标状态机；用版本号比对而不是布尔脏标。
 * 为什么用版本号：录制中途来的失效不能被结束动作误清，版本对齐才能区分「本轮已出图」与「之后又失效」。
 */
internal class CanvasRecorderState {

    private val invalidationVersion = AtomicLong()

    @Volatile
    private var recordingVersion = Long.MIN_VALUE

    @Volatile
    private var renderedVersion = Long.MIN_VALUE

    /** 失效版本号自增；旧快照据此作废，不必遍历引用方。 */
    fun invalidate() {
        invalidationVersion.incrementAndGet()
    }

    /** 记下当前失效版本作为本次录制基线，中途失效会抬高基线之外的版本号。 */
    fun markRecordingStarted() {
        recordingVersion = invalidationVersion.get()
    }

    /** 渲染版本对齐录制基线，标记本轮已出图。 */
    fun markRecordingFinished() {
        renderedVersion = recordingVersion
    }

    /** 渲染版本与失效版本不一致即脏：之后又被失效过，或本轮尚未出图。 */
    fun isDirty(): Boolean {
        return renderedVersion != invalidationVersion.get()
    }
}
