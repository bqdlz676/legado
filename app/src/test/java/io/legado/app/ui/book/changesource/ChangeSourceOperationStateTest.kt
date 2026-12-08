package io.legado.app.ui.book.changesource

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 落文 · 换源操作状态机单测（纯 JVM）：手工操作 / 任务准备 / 测量刷新的现行性判定，
 * 旧任务不可消费更新的待办刷新，停止后待办刷新与准备状态一并失效；非空守卫按返回值口径保留。
 */
class ChangeSourceOperationStateTest {

    @Test
    fun `manual operation invalidates an older measurement refresh`() {
        val state = ChangeSourceOperationState()
        val measurement = state.reserveMeasurementRefresh(true, true)!!
        val manual = state.reserveOperation()

        assertFalse(state.runIfCurrent(measurement) {})
        assertEquals(true, state.runIfCurrent(manual) {})
    }

    @Test
    fun `pending refresh waits until preparation finishes`() {
        val state = ChangeSourceOperationState()
        val operation = state.reserveOperation()
        state.startTaskIfCurrent(operation) {}

        assertNull(state.reserveMeasurementRefresh(true, true))
        assertNull(state.finishTask(operation))
        assertNotNull(state.finishPreparation(operation))
        assertNull(state.finishTask(operation))
    }

    @Test
    fun `older task completion cannot consume a newer pending refresh`() {
        val state = ChangeSourceOperationState()
        val older = state.reserveOperation()
        state.startTaskIfCurrent(older) {}
        state.finishPreparation(older)
        val newer = state.reserveOperation()

        assertNull(state.reserveMeasurementRefresh(true, true))
        assertEquals(true, state.startTaskIfCurrent(newer) {})
        assertNull(state.finishPreparation(newer))
        assertNull(state.finishTask(older))
        assertEquals(true, state.hasPendingMeasurementRefresh())
        assertNotNull(state.finishTask(newer))
    }

    @Test
    fun `pending refresh waits for every reserved preparation`() {
        val state = ChangeSourceOperationState()
        val older = state.reserveOperation()
        val newer = state.reserveOperation()

        assertNull(state.reserveMeasurementRefresh(true, true))
        assertNull(state.finishPreparation(newer))
        assertNotNull(state.finishPreparation(older))
    }

    @Test
    fun `stop invalidates a consumed pending refresh`() {
        val state = ChangeSourceOperationState()
        val operation = state.reserveOperation()
        state.startTaskIfCurrent(operation) {}
        state.finishPreparation(operation)
        state.reserveMeasurementRefresh(true, true)
        val refresh = state.finishTask(operation)!!

        state.cancel {}

        assertFalse(state.runIfCurrent(refresh) {})
    }

    @Test
    fun `stopping invalidates preparation and clears pending refresh`() {
        val state = ChangeSourceOperationState()
        val operation = state.reserveOperation()
        state.reserveMeasurementRefresh(true, true)

        state.cancel {}

        assertFalse(state.runIfCurrent(operation) {})
        assertFalse(state.hasPendingMeasurementRefresh())
        assertFalse(state.isRunning())
    }
}
