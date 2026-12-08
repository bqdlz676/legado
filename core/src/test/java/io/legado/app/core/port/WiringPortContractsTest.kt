package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 接线端口契约三件的假实现行为单测（纯 JVM，零平台 / ui 依赖）。
 *
 * 本组只钉内存 Fake 的确定性行为口径：事务回滚、版本冲突与回绕、朗读排队 /
 * 中断恢复 / 失败分类、焦点抢占 / 归还 / 调用序；不锁生产实现。每条断言都能
 * 失败，禁空断言。
 */
class WiringPortContractsTest {

    // ---- PersistencePort · InMemoryPersistence ----

    @Test
    fun `commit batch writes and load reads back with bumped version`() {
        // 依据：PersistencePort.commit / load —— 批量提交成功后每条版本号 +1
        val store = InMemoryPersistence()
        val mutations = listOf(Mutation("book/a", "第三回"), Mutation("book/b", "第四回"))

        val first = store.commit(mutations, emptyMap())
        assertEquals(true, first is PersistenceCommit.Committed)
        val firstVersions = (first as PersistenceCommit.Committed).newVersions
        assertEquals(1L, firstVersions["book/a"])
        assertEquals(1L, firstVersions["book/b"])
        assertEquals(2, store.load(listOf("book/a", "book/b")).size)

        val second = store.commit(
            listOf(Mutation("book/a", "第三回改")),
            mapOf("book/a" to 1L),
        )
        assertEquals(true, second is PersistenceCommit.Committed)
        assertEquals(2L, (second as PersistenceCommit.Committed).newVersions["book/a"])

        val reloaded = store.load(listOf("book/a")).first()
        assertEquals("第三回改", reloaded.value)
        assertEquals(2L, reloaded.version)
    }

    @Test
    fun `empty batch commit returns InvalidBatch and writes nothing`() {
        // 依据：PersistenceCommit.InvalidBatch —— 空批量提交整批拒绝
        val store = InMemoryPersistence()
        val result = store.commit(emptyList(), emptyMap())
        assertEquals(true, result is PersistenceCommit.InvalidBatch)
        assertEquals(0, store.listPrefix("").size)
    }

    @Test
    fun `hundred thousand keys batch commits loads and prefix lists`() {
        // 边界：超大批量 10 万键一次提交，事务内全成，前缀列举与批量读回等量
        val store = InMemoryPersistence()
        val mutations = (0 until 100_000).map { Mutation("bk/$it", "v$it") }

        val result = store.commit(mutations, emptyMap())
        assertEquals(true, result is PersistenceCommit.Committed)
        assertEquals(100_000, (result as PersistenceCommit.Committed).newVersions.size)
        assertEquals(100_000, store.listPrefix("bk/").size)
        assertEquals(100_000, store.load(mutations.map { it.key }).size)
    }

    @Test
    fun `injected transaction failure rolls back without partial write`() {
        // 依据：PersistenceCommit.WriteFailed —— 事务中途失败整体回滚，不落半条
        val store = InMemoryPersistence()
        store.seed("old/1", "存留", 3L)
        store.failNextCommit = true

        val result = store.commit(
            listOf(Mutation("old/1", "被改"), Mutation("new/2", "新写")),
            mapOf("old/1" to 3L),
        )
        assertEquals(true, result is PersistenceCommit.WriteFailed)

        val old = store.load(listOf("old/1")).first()
        assertEquals("存留", old.value)
        assertEquals(3L, old.version)
        assertEquals(0, store.load(listOf("new/2")).size)
    }

    @Test
    fun `version conflict returns Conflict and rolls back the batch`() {
        // 依据：PersistenceCommit.Conflict —— 期望版本不符整批回滚，不带入新值
        val store = InMemoryPersistence()
        store.seed("s/1", "原", 5L)

        val result = store.commit(listOf(Mutation("s/1", "新")), mapOf("s/1" to 4L))
        assertEquals(true, result is PersistenceCommit.Conflict)
        assertEquals(listOf("s/1"), (result as PersistenceCommit.Conflict).conflictingKeys)
        assertEquals("原", store.load(listOf("s/1")).first().value)
    }

    @Test
    fun `version wraps from max value back to zero`() {
        // 边界：版本号回绕 —— 长整型溢出按算术自然回绕到 0，不抛异常
        val store = InMemoryPersistence()
        store.seed("w/1", "顶", Long.MAX_VALUE)

        val result = store.commit(
            listOf(Mutation("w/1", "回绕")),
            mapOf("w/1" to Long.MAX_VALUE),
        )
        assertEquals(true, result is PersistenceCommit.Committed)
        val entry = store.load(listOf("w/1")).first()
        assertEquals(0L, entry.version)
        assertEquals("回绕", entry.value)
    }

    @Test
    fun `prefix listing scopes by prefix and empty prefix lists all`() {
        // 依据：PersistencePort.listPrefix —— 只列同前缀键；空前缀列全部
        val store = InMemoryPersistence()
        store.commit(
            listOf(Mutation("a/1", "x"), Mutation("a/2", "y"), Mutation("b/1", "z")),
            emptyMap(),
        )
        assertEquals(listOf("a/1", "a/2"), store.listPrefix("a/"))
        assertEquals(3, store.listPrefix("").size)
    }

    // ---- TtsPort · FakeTts ----

    @Test
    fun `enqueue accepted delivers queued progress and keeps rate`() {
        // 依据：TtsDispatch.Accepted + TtsProgress(QUEUED) —— 入队成功回排队序号
        val tts = FakeTts()
        val events = mutableListOf<TtsProgress>()
        tts.setProgressSink { events += it }

        val dispatch = tts.enqueue(SpeechSegment(0, "满庭芳", 0), 1.0)
        assertEquals(true, dispatch is TtsDispatch.Accepted)
        assertEquals(0, (dispatch as TtsDispatch.Accepted).queueIndex)
        assertEquals(1.0, tts.lastRate, 1e-9)
        assertEquals(1, events.size)
        assertEquals(SpeechState.QUEUED, events.first().state)
    }

    @Test
    fun `empty or blank text is rejected and not queued`() {
        // 边界：空文本朗读 —— 落 RejectedEmptyText，不进队列
        val tts = FakeTts()
        val blank = tts.enqueue(SpeechSegment(0, "   ", 0), 1.0)
        assertEquals(true, blank is TtsDispatch.RejectedEmptyText)
        val empty = tts.enqueue(SpeechSegment(1, "", 0), 1.0)
        assertEquals(true, empty is TtsDispatch.RejectedEmptyText)
    }

    @Test
    fun `rate out of range is rejected and rate stays untouched`() {
        // 边界：语速越界 —— 落 RejectedRateOutOfRange，装配倍率不被更新
        val tts = FakeTts()
        val low = tts.enqueue(SpeechSegment(0, "短句", 0), 0.2)
        assertEquals(true, low is TtsDispatch.RejectedRateOutOfRange)
        val high = tts.enqueue(SpeechSegment(1, "短句", 0), 3.0)
        assertEquals(true, high is TtsDispatch.RejectedRateOutOfRange)
        assertTrue(java.lang.Double.isNaN(tts.lastRate))
    }

    @Test
    fun `pause then resume emits paused and speaking progress`() {
        // 依据：TtsControlResult.Paused / Resumed —— 中断后可从偏移恢复
        val tts = FakeTts()
        val events = mutableListOf<TtsProgress>()
        tts.setProgressSink { events += it }
        tts.enqueue(SpeechSegment(0, "第一句", 0), 1.0)
        assertNotNull(tts.advance())

        val paused = tts.pause()
        assertEquals(true, paused is TtsControlResult.Paused)
        val resumed = tts.resume()
        assertEquals(true, resumed is TtsControlResult.Resumed)

        val states = events.map { it.state }
        assertTrue(states.contains(SpeechState.PAUSED))
        assertTrue(states.contains(SpeechState.SPEAKING))
    }

    @Test
    fun `done and failure classification are delivered as progress`() {
        // 依据：SpeechState.DONE / FAILED + TtsFailure 分类纯数据回执
        val tts = FakeTts()
        val events = mutableListOf<TtsProgress>()
        tts.setProgressSink { events += it }
        tts.enqueue(SpeechSegment(0, "成句", 0), 1.0)
        tts.advance()
        assertNotNull(tts.markDone())
        assertEquals(SpeechState.DONE, events.last().state)

        val failing = FakeTts()
        val failEvents = mutableListOf<TtsProgress>()
        failing.setProgressSink { failEvents += it }
        failing.enqueue(SpeechSegment(0, "坏句", 0), 1.0)
        failing.advance()
        assertNotNull(failing.failCurrent(TtsFailure.SYNTHESIS_ERROR))
        val failed = failEvents.last()
        assertEquals(SpeechState.FAILED, failed.state)
        assertEquals(TtsFailure.SYNTHESIS_ERROR, failed.failure)
    }

    @Test
    fun `pause and resume on idle return Idle without fabricating state`() {
        // 边界：从未持有朗读 —— 暂停 / 恢复均空操作，落 Idle
        val tts = FakeTts()
        assertEquals(true, tts.pause() is TtsControlResult.Idle)
        assertEquals(true, tts.resume() is TtsControlResult.Idle)
    }

    // ---- AudioFocusPort · RecordingAudioFocus ----

    @Test
    fun `request grants focus and current holder tracks`() {
        // 依据：FocusResult.Granted + currentHolder —— 申请成功持有者可查
        val focus = RecordingAudioFocus()
        val result = focus.request("reader", FocusStrategy.PAUSE)
        assertEquals(true, result is FocusResult.Granted)
        assertEquals("reader", focus.currentHolder())
    }

    @Test
    fun `duplicate request by same holder returns AlreadyHeld`() {
        // 边界：重复申请焦点 —— 不抢占自己，落 AlreadyHeld
        val focus = RecordingAudioFocus()
        focus.request("reader", FocusStrategy.PAUSE)
        val again = focus.request("reader", FocusStrategy.DUCK)
        assertEquals(true, again is FocusResult.AlreadyHeld)
        assertEquals("reader", focus.currentHolder())
    }

    @Test
    fun `second request preempts first with recorded downgrade strategy`() {
        // 依据：FocusEvent.Preempted —— 被抢占方按其登记的 PAUSE / DUCK 降级
        val focus = RecordingAudioFocus()
        val events = mutableListOf<FocusEvent>()
        focus.setFocusSink { events += it }
        focus.request("reader", FocusStrategy.PAUSE)

        val second = focus.request("alarm", FocusStrategy.DUCK)
        assertEquals(true, second is FocusResult.Granted)
        assertEquals("alarm", focus.currentHolder())

        val preempted = events.first()
        assertEquals(true, preempted is FocusEvent.Preempted)
        assertEquals("reader", (preempted as FocusEvent.Preempted).holder)
        assertEquals(FocusStrategy.PAUSE, preempted.strategy)
    }

    @Test
    fun `release by never held holder returns Rejected and holder stays null`() {
        // 边界：从未持有就让出 —— 落 Rejected，不抛异常、不改持有者
        val focus = RecordingAudioFocus()
        val result = focus.release("ghost")
        assertEquals(true, result is FocusResult.Rejected)
        assertNull(focus.currentHolder())
    }

    @Test
    fun `release hands focus back to waiting holder with Regained event`() {
        // 依据：FocusEvent.Regained —— 抢占方结束后被抢占方重新拿回焦点续播
        val focus = RecordingAudioFocus()
        val events = mutableListOf<FocusEvent>()
        focus.setFocusSink { events += it }
        focus.request("reader", FocusStrategy.PAUSE)
        focus.request("alarm", FocusStrategy.DUCK)

        val released = focus.release("alarm")
        assertEquals(true, released is FocusResult.Released)
        assertEquals("reader", focus.currentHolder())

        val regained = events.last()
        assertEquals(true, regained is FocusEvent.Regained)
        assertEquals("reader", (regained as FocusEvent.Regained).holder)
    }

    @Test
    fun `call log records request and release in order`() {
        // 依据：FocusCall 调用序 —— 录音式假实现按发生先后留痕
        val focus = RecordingAudioFocus()
        focus.request("a", FocusStrategy.DUCK)
        focus.release("a")

        val calls = focus.calls
        assertEquals(2, calls.size)
        assertEquals(FocusCall("request", "a"), calls[0])
        assertEquals(FocusCall("release", "a"), calls[1])
    }

    @Test
    fun `blank holder request is rejected and holds nothing`() {
        // 边界：空标识申请 —— 落 Rejected，焦点仍无人持有
        val focus = RecordingAudioFocus()
        val result = focus.request("", FocusStrategy.PAUSE)
        assertEquals(true, result is FocusResult.Rejected)
        assertNull(focus.currentHolder())
    }
}
