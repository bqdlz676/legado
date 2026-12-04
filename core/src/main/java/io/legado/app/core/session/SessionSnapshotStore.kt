package io.legado.app.core.session

import io.legado.app.core.port.Mutation
import io.legado.app.core.port.PersistenceCommit
import io.legado.app.core.port.PersistencePort

/**
 * 阅读会话快照的持久化消费者（core 侧接线件，纯 JVM，零平台 / ui 依赖）。
 *
 * 〔分工划界〕编解码、版本迁移、字段校验归 [ReadingSessionSnapshot] 内核；批量事务、
 * 乐观锁版本号、前缀列举归注入的 [PersistencePort]；本件只定会话键方案与
 * 「会话状态 ↔ 快照串」的往返委托，不重复实现转义 / 校验规则，不直绑 SharedPreferences、
 * DataStore 或平台文件 API。
 *
 * 〔键方案〕会话键 = [SESSION_PREFIX] + 书 id；一书一条最新快照，重复保存按乐观锁
 * 覆盖：新键期望版本传 0，覆盖现存键须传上次读回的版本号，版本不符由端口落冲突回滚。
 * 历史列举只收同前缀键，不读值内容。
 *
 * 〔边界〕本件不持有平台句柄、不起线程；生产持久化实现由后置接线层经端口注入，测试侧
 * 用 `core/port` 内的内存假实现装配。书 id 空 / 全空白属内核拒绝态，由 [restore] 解码
 * 闸口拦截，本件不另造一套校验。
 */
class SessionSnapshotStore(
    private val persistence: PersistencePort,
) {

    /** 会话快照键前缀：与偏好、复习计划等其他持久化域分槽，前缀列举不串域。 */
    companion object {
        const val SESSION_PREFIX: String = "session/"
    }

    /**
     * 保存一条会话快照：编码后经端口批量事务落库。
     *
     * @param state 待保存的会话状态；本方法不改入参
     * @param expectedVersion 乐观锁期望版本：新键传 0；覆盖现存键传读回的当前版本号
     * @return 端口封闭分型：成功 / 版本冲突 / 非法批量 / 事务失败回滚，原样回传不转译
     */
    fun save(
        state: ReadingSessionSnapshot.SessionState,
        expectedVersion: Long = 0L,
    ): PersistenceCommit {
        val key = keyOf(state.bookId)
        val raw = ReadingSessionSnapshot.encode(state)
        return persistence.commit(
            mutations = listOf(Mutation(key, raw)),
            expectedVersions = mapOf(key to expectedVersion),
        )
    }

    /**
     * 按书 id 读回会话快照；无快照落 [ReadingSessionSnapshot.DecodeOutcome.EmptySnapshot]，
     * 有快照交内核解码（版本迁移 / 字段校验口径归内核）。
     */
    fun restore(bookId: String): ReadingSessionSnapshot.DecodeOutcome {
        val entry = persistence.load(listOf(keyOf(bookId))).firstOrNull()
            ?: return ReadingSessionSnapshot.DecodeOutcome.EmptySnapshot(
                "书 $bookId 无会话快照：须上层先保存或回传章节正文",
            )
        return ReadingSessionSnapshot.decode(entry.value)
    }

    /** 列举现存会话快照键（同前缀）；无快照返空表，不返 null。 */
    fun history(prefix: String = SESSION_PREFIX): List<String> = persistence.listPrefix(prefix)

    /** 会话键拼装：前缀与书 id 直拼，书 id 内分隔符由内核快照转义口径兜底。 */
    private fun keyOf(bookId: String): String = SESSION_PREFIX + bookId
}
