package io.legado.app.utils.canvasrecorder

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 画布录制脏标记状态机契约守卫。
 *
 * 守的边界：全新状态为干净；录制周期内出现失效就保持脏，必须等下一次完整的「开始—结束」周期才清干净；
 * 标记按开始 / 结束成对收口，中途失效不能被一次结束抹掉。
 */
class CanvasRecorderStateTest {

    @Test
    fun `fresh state is clean`() {
        assertFalse(CanvasRecorderState().isDirty())
    }

    @Test
    fun `invalidation during recording remains dirty`() {
        val state = CanvasRecorderState()

        state.markRecordingStarted()
        state.markRecordingFinished()
        assertFalse(state.isDirty())

        state.invalidate()
        state.markRecordingStarted()
        state.invalidate()
        state.markRecordingFinished()
        assertTrue(state.isDirty())

        state.markRecordingStarted()
        state.markRecordingFinished()
        assertFalse(state.isDirty())
    }
}
