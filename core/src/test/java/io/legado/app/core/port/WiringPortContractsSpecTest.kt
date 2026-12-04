package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三接缝「调用方可依赖什么」契约单测（纯 JVM，零平台 / ui 依赖）。
 *
 * 与既有 [WiringPortContractsTest] 分工：那组钉内存假实现的内部行为口径（回绕、超大批
 * 量、调用序留痕）；本组从调用方视角钉死契约面——入参允许怎么喂、回执允许取哪些分支、
 * 哪些行为禁止依赖。每条用例标注「改坏哪条契约口径会让它红」。
 *
 * 覆盖接缝：[PersistencePort] / [TtsPort] / [AudioFocusPort]；假实现复用
 * [InMemoryPersistence] / [FakeTts] / [RecordingAudioFocus]，不另造等价抽象。
 */
class WiringPortContractsSpecTest {

    // ── PersistencePort：批量事务持久化 ──

    /**
     * 允许依赖：批量读按入参顺序回读存在条目；缺失键不补默认值、不占位返回。
     * 禁止依赖：读回结果含缺失键占位；结果顺序被端口重排。
     */
    @Test
    fun `load returns only present keys in request order without defaults`() {
        // 红点：缺失键被补默认条目，或回读顺序不随入参，断言会红。
        val store = InMemoryPersistence()
        store.commit(
            listOf(Mutation("a/1", "甲"), Mutation("a/2", "乙")),
            emptyMap(),
        )

        val loaded = store.load(listOf("a/2", "missing/9", "a/1"))
        assertEquals(2, loaded.size)
        assertEquals("a/2", loaded[0].key)
        assertEquals("乙", loaded[0].value)
        assertEquals("a/1", loaded[1].key)
        assertEquals("甲", loaded[1].value)
    }

    /**
     * 允许依赖：新键首存版本 1；现存键提交成功版本 +1；值可按键读回。
     * 禁止依赖：同键重复提交版本不递增；提交后读不到刚写入的值。
     */
    @Test
    fun `commit writes value and bumps version on success`() {
        // 红点：成功提交版本不递增，或回读值被旧值覆盖，断言会红。
        val store = InMemoryPersistence()

        val first = store.commit(listOf(Mutation("bk/1", "第三回")), emptyMap())
        assertTrue(first is PersistenceCommit.Committed)
        assertEquals(1L, (first as PersistenceCommit.Committed).newVersions["bk/1"])

        val second = store.commit(
            listOf(Mutation("bk/1", "第三回改")),
            mapOf("bk/1" to 1L),
        )
        assertTrue(second is PersistenceCommit.Committed)
        assertEquals(2L, (second as PersistenceCommit.Committed).newVersions["bk/1"])

        val entry = store.load(listOf("bk/1")).first()
        assertEquals("第三回改", entry.value)
        assertEquals(2L, entry.version)
    }

    /**
     * 允许依赖：空批量、含空键条目整批落 [PersistenceCommit.InvalidBatch]，不落半条。
     * 禁止依赖：空批静默成功；空键被 trim 后照写；非法批混入其他条目落库。
     */
    @Test
    fun `empty batch and blank key are rejected as InvalidBatch`() {
        // 红点：空批 / 空键被静默写入，或拒绝后残留半条，断言会红。
        val store = InMemoryPersistence()

        val empty = store.commit(emptyList(), emptyMap())
        assertTrue(empty is PersistenceCommit.InvalidBatch)
        assertTrue(store.listPrefix("").isEmpty())

        val blankKey = store.commit(
            listOf(Mutation("", "裸键"), Mutation("keep/1", "存留")),
            emptyMap(),
        )
        assertTrue(blankKey is PersistenceCommit.InvalidBatch)
        assertTrue(store.load(listOf("keep/1")).isEmpty())
    }

    /**
     * 允许依赖：乐观锁期望版本不符落 [PersistenceCommit.Conflict]，整批回滚；
     * 冲突键清单可回查；同批新键也不得半写入。
     * 禁止依赖：冲突后旧值被部分覆盖；冲突回执不带冲突键。
     */
    @Test
    fun `version conflict rolls back the whole batch without partial write`() {
        // 红点：冲突后旧值被改、兄弟新键落库，或冲突键清单缺失，断言会红。
        val store = InMemoryPersistence()
        store.seed("s/1", "原", 5L)

        val result = store.commit(
            listOf(Mutation("s/1", "新"), Mutation("s/2", "兄弟")),
            mapOf("s/1" to 4L),
        )
        assertTrue(result is PersistenceCommit.Conflict)
        assertEquals(listOf("s/1"), (result as PersistenceCommit.Conflict).conflictingKeys)
        assertEquals("原", store.load(listOf("s/1")).first().value)
        assertTrue(store.load(listOf("s/2")).isEmpty())
    }

    /**
     * 允许依赖：注入事务中途失败落 [PersistenceCommit.WriteFailed]，整批回滚；
     * 失败夹具只吃一次，下次提交恢复正常；回执原因不带平台异常对象。
     * 禁止依赖：失败后旧值被改；失败标记持续生效压住后续提交。
     */
    @Test
    fun `injected failure rolls back once and consumes the fail flag`() {
        // 红点：失败回滚落了半条，或失败标记未被消耗导致下次仍失败，断言会红。
        val store = InMemoryPersistence()
        store.seed("old/1", "存留", 3L)
        store.failNextCommit = true

        val failed = store.commit(
            listOf(Mutation("old/1", "被改"), Mutation("new/2", "新写")),
            mapOf("old/1" to 3L),
        )
        assertTrue(failed is PersistenceCommit.WriteFailed)
        assertTrue((failed as PersistenceCommit.WriteFailed).reason.isNotBlank())
        assertEquals("存留", store.load(listOf("old/1")).first().value)
        assertTrue(store.load(listOf("new/2")).isEmpty())

        val recovered = store.commit(listOf(Mutation("new/2", "新写")), emptyMap())
        assertTrue(recovered is PersistenceCommit.Committed)
    }

    /**
     * 允许依赖：新键被期望以正版本号覆盖（实际版本 0）落 [PersistenceCommit.Conflict]；
     * 未在期望表里登记的键不校验版本。
     */
    @Test
    fun `new key with positive expected version conflicts while unregistered key passes`() {
        // 红点：新键期望版本未挡下，或登记校验误伤未登记键，断言会红。
        val store = InMemoryPersistence()

        val freshWithVersion = store.commit(
            listOf(Mutation("n/1", "新")),
            mapOf("n/1" to 7L),
        )
        assertTrue(freshWithVersion is PersistenceCommit.Conflict)

        val unregistered = store.commit(
            listOf(Mutation("n/2", "未登记")),
            mapOf("n/1" to 0L),
        )
        assertTrue(unregistered is PersistenceCommit.Committed)
    }

    /**
     * 允许依赖：空前缀列举全部；前缀只收同槽键；无命中返空表；返回键有序。
     * 禁止依赖：列举结果含跨前缀键；无命中返回 null。
     */
    @Test
    fun `listPrefix scopes by prefix with empty prefix listing all and sorted order`() {
        // 红点：前缀串域、无命中返 null、结果乱序，断言会红。
        val store = InMemoryPersistence()
        store.commit(
            listOf(
                Mutation("a/1", "x"),
                Mutation("a/2", "y"),
                Mutation("b/1", "z"),
            ),
            emptyMap(),
        )
        assertEquals(listOf("a/1", "a/2"), store.listPrefix("a/"))
        assertEquals(3, store.listPrefix("").size)
        assertTrue(store.listPrefix("z/").isEmpty())
    }

    // ── TtsPort：朗读队列与控制 ──

    /**
     * 允许依赖：入队成功回执 [TtsDispatch.Accepted.queueIndex] 为入队前队列长度，
     * 依次递增；QUEUED 回执随入队顺序投递。
     * 禁止依赖：序号跨段复用；回执顺序与入队顺序倒置。
     */
    @Test
    fun `enqueue accepted queue index increments in enqueue order`() {
        // 红点：排队序号不复用 / 不递增，或 QUEUED 回执乱序，断言会红。
        val tts = FakeTts()
        val events = mutableListOf<TtsProgress>()
        tts.setProgressSink { events += it }

        repeat(3) { i ->
            val dispatch = tts.enqueue(SpeechSegment(i, "片段$i", i * 10), 1.0)
            assertTrue(dispatch is TtsDispatch.Accepted)
            assertEquals(i, (dispatch as TtsDispatch.Accepted).queueIndex)
        }
        assertEquals(3, events.size)
        assertEquals(listOf(0, 1, 2), events.map { it.segmentSeq })
    }

    /**
     * 允许依赖：开始（SPEAKING）→ 暂停（PAUSED）→ 恢复（SPEAKING）回执严格按序；
     * 暂停停在当前片段偏移，可经恢复续读。
     * 禁止依赖：控制回执跳出状态机顺序；暂停 / 恢复伪造出未入队片段。
     */
    @Test
    fun `start pause resume deliver progress in strict state order`() {
        // 红点：状态回执顺序错位，或暂停 / 恢复伪造片段，断言会红。
        val tts = FakeTts()
        val events = mutableListOf<TtsProgress>()
        tts.setProgressSink { events += it }
        tts.enqueue(SpeechSegment(0, "第一句", 0), 1.0)

        assertNotNull(tts.advance())
        assertTrue(tts.pause() is TtsControlResult.Paused)
        assertTrue(tts.resume() is TtsControlResult.Resumed)

        assertEquals(
            listOf(SpeechState.QUEUED, SpeechState.SPEAKING, SpeechState.PAUSED, SpeechState.SPEAKING),
            events.map { it.state },
        )
    }

    /**
     * 允许依赖：空闲态暂停 / 恢复落 [TtsControlResult.Idle] 空操作；
     * 重复暂停、重复恢复幂等——回执类型不变、不抛异常、不伪造新片段。
     * 禁止依赖：空闲控制假装产生了暂停 / 恢复；重复控制重复造状态。
     */
    @Test
    fun `repeated pause resume are idempotent and idle stays idle`() {
        // 红点：空闲态返回非 Idle，或重复控制抛异常 / 伪造片段，断言会红。
        val idle = FakeTts()
        assertTrue(idle.pause() is TtsControlResult.Idle)
        assertTrue(idle.resume() is TtsControlResult.Idle)

        val tts = FakeTts()
        tts.enqueue(SpeechSegment(0, "成句", 0), 1.0)
        assertNotNull(tts.advance())

        assertTrue(tts.pause() is TtsControlResult.Paused)
        assertTrue(tts.pause() is TtsControlResult.Paused)
        assertTrue(tts.resume() is TtsControlResult.Resumed)
        assertTrue(tts.resume() is TtsControlResult.Resumed)
    }

    /**
     * 允许依赖：空串 / 全空白文本落 [TtsDispatch.RejectedEmptyText]；倍率越界落
     * [TtsDispatch.RejectedRateOutOfRange]；边界 0.5 / 2.0 合法可入队；越界拒收不更新装配倍率。
     * 禁止依赖：空白文本进队列；越界倍率改写最近合法倍率；端口抛平台异常穿透。
     */
    @Test
    fun `empty blank text and out of range rate are rejected by sealed dispatch`() {
        // 红点：空白 / 越界被放行，或越界后 lastRate 被改写，断言会红。
        val tts = FakeTts()

        assertTrue(tts.enqueue(SpeechSegment(0, "", 0), 1.0) is TtsDispatch.RejectedEmptyText)
        assertTrue(tts.enqueue(SpeechSegment(1, "   ", 0), 1.0) is TtsDispatch.RejectedEmptyText)
        assertTrue(tts.enqueue(SpeechSegment(2, "短句", 0), 0.4) is TtsDispatch.RejectedRateOutOfRange)
        assertTrue(tts.enqueue(SpeechSegment(3, "短句", 0), 2.1) is TtsDispatch.RejectedRateOutOfRange)
        assertTrue(java.lang.Double.isNaN(tts.lastRate))

        val lower = tts.enqueue(SpeechSegment(4, "下限", 0), FakeTts.RATE_MIN)
        val upper = tts.enqueue(SpeechSegment(5, "上限", 0), FakeTts.RATE_MAX)
        assertTrue(lower is TtsDispatch.Accepted)
        assertTrue(upper is TtsDispatch.Accepted)
        assertEquals(FakeTts.RATE_MAX, tts.lastRate, 1e-9)
    }

    /**
     * 允许依赖：朗读失败以 [TtsProgress] 纯数据回执收口，失败分类枚举化；
     * 回执不夹带平台语音句柄 / 异常对象。
     * 禁止依赖：失败抛异常穿透调用方；失败回执带平台类型。
     */
    @Test
    fun `failure classification travels as pure data progress`() {
        // 红点：失败未挂到当前片段，或失败分类丢失 / 非纯数据，断言会红。
        val tts = FakeTts()
        val events = mutableListOf<TtsProgress>()
        tts.setProgressSink { events += it }
        tts.enqueue(SpeechSegment(0, "坏句", 0), 1.0)
        tts.advance()

        val failed = tts.failCurrent(TtsFailure.OUTPUT_UNAVAILABLE)
        assertNotNull(failed)
        assertEquals(SpeechState.FAILED, failed!!.state)
        assertEquals(TtsFailure.OUTPUT_UNAVAILABLE, failed.failure)
        assertEquals(TtsFailure.OUTPUT_UNAVAILABLE, events.last().failure)
    }

    // ── AudioFocusPort：音频焦点申请 / 放弃 ──

    /**
     * 允许依赖：申请成功落 [FocusResult.Granted]，持有者可查；配对放弃落
     * [FocusResult.Released]，放弃后焦点无人持有；让出事件可回查。
     * 禁止依赖：未持有也能让出成功；放弃后持有者残留。
     */
    @Test
    fun `grant release pairing clears holder to null`() {
        // 红点：放弃后持有者残留，或让出未出 Released 回执 / 事件，断言会红。
        val focus = RecordingAudioFocus()
        val events = mutableListOf<FocusEvent>()
        focus.setFocusSink { events += it }

        val granted = focus.request("reader", FocusStrategy.PAUSE)
        assertTrue(granted is FocusResult.Granted)
        assertEquals("reader", focus.currentHolder())

        val released = focus.release("reader")
        assertTrue(released is FocusResult.Released)
        assertNull(focus.currentHolder())
        assertTrue(events.last() is FocusEvent.Released)
    }

    /**
     * 允许依赖：同一持有者重复申请落 [FocusResult.AlreadyHeld]，不抢占自己、不发抢占事件。
     * 禁止依赖：重复申请重置持有者策略；自抢占产生 Preempted 回执。
     */
    @Test
    fun `duplicate request same holder is AlreadyHeld without self preempt`() {
        // 红点：重复申请被当成新抢占，或发出 Preempted 事件，断言会红。
        val focus = RecordingAudioFocus()
        val events = mutableListOf<FocusEvent>()
        focus.setFocusSink { events += it }

        focus.request("reader", FocusStrategy.PAUSE)
        val again = focus.request("reader", FocusStrategy.DUCK)
        assertTrue(again is FocusResult.AlreadyHeld)
        assertEquals("reader", focus.currentHolder())
        assertTrue(events.none { it is FocusEvent.Preempted })
    }

    /**
     * 允许依赖：空标识申请、未持有让出均落 [FocusResult.Rejected]，不抛异常、不改持有者。
     * 禁止依赖：空标识拿到焦点；陌生人清空当前持有者。
     */
    @Test
    fun `blank holder request and stranger release are rejected`() {
        // 红点：空标识 / 陌生人让出被放行，或改动了持有者，断言会红。
        val focus = RecordingAudioFocus()

        assertTrue(focus.request("", FocusStrategy.PAUSE) is FocusResult.Rejected)
        assertNull(focus.currentHolder())

        focus.request("reader", FocusStrategy.PAUSE)
        assertTrue(focus.release("ghost") is FocusResult.Rejected)
        assertEquals("reader", focus.currentHolder())
    }

    /**
     * 允许依赖：新申请者抢占先占者，发 [FocusEvent.Preempted]（带先占者登记策略）；
     * 抢占方结束后先占者经 [FocusEvent.Regained] 重新拿回焦点。
     * 禁止依赖：抢占不通知先占者；归还后焦点悬空地留在抢占方。
     */
    @Test
    fun `preempted holder regains focus after preemptor releases`() {
        // 红点：抢占事件策略错位，或归还后先占者未拿回焦点，断言会红。
        val focus = RecordingAudioFocus()
        val events = mutableListOf<FocusEvent>()
        focus.setFocusSink { events += it }
        focus.request("reader", FocusStrategy.PAUSE)
        focus.request("alarm", FocusStrategy.DUCK)

        val preempted = events.first() as FocusEvent.Preempted
        assertEquals("reader", preempted.holder)
        assertEquals(FocusStrategy.PAUSE, preempted.strategy)

        focus.release("alarm")
        assertEquals("reader", focus.currentHolder())
        assertTrue(events.last() is FocusEvent.Regained)
        assertEquals("reader", (events.last() as FocusEvent.Regained).holder)
    }

    /**
     * 允许依赖：未挂事件槽时申请 / 放弃不抛异常；调用序仍可经录音式假实现回查。
     * 禁止依赖：事件槽缺失导致端口调用崩断。
     */
    @Test
    fun `focus calls do not throw when sink is absent`() {
        // 红点：未挂槽位时申请 / 让出抛穿透，断言会红。
        val focus = RecordingAudioFocus()
        focus.request("reader", FocusStrategy.DUCK)
        focus.release("reader")
        assertEquals(
            listOf(FocusCall("request", "reader"), FocusCall("release", "reader")),
            focus.calls,
        )
    }
}
