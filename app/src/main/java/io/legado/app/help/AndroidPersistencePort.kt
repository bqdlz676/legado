package io.legado.app.help

import android.content.Context
import android.content.SharedPreferences
import io.legado.app.core.port.Mutation
import io.legado.app.core.port.PersistenceCommit
import io.legado.app.core.port.PersistencePort
import io.legado.app.core.port.StoredEntry

/**
 * [PersistencePort] 的生产实现：批量事务 / 乐观锁版本 / 前缀列举落 SharedPreferences
 * 命名文件，进程重启后仍可读回上次提交的内容。
 *
 * 〔存储介质选型〕仓内键值状态惯例分两路：默认 prefs（`defaultSharedPreferences`，
 * 偏好开关）与命名 prefs 文件（`getSharedPreferences(name, MODE_PRIVATE)`，如
 * `NotebookStore` / `ThemeStore` 独立条目表）。本端口承载会话快照、复习计划等独立持久化
 * 域，跟命名文件惯例走，不与默认偏好串槽，也不自创数据库 / 文件第三条存储路。
 *
 * 〔键方案〕值键 `v/<key>`、版本键 `r/<key>` 成对存放；前缀列举只扫值键，版本键不串入
 * 结果。跨前缀隔离：列举按调用方传入的域前缀过滤，其他域键不回带。
 *
 * 〔版本口径〕新键现存版本按 0 计；提交成功每条版本 +1，长整型溢出按 JVM 算术自然回绕；
 * 期望版本不符整批回滚落 [PersistenceCommit.Conflict]，不落半条。
 *
 * 〔坏数据口径〕值 / 版本半在场、解析不出条目的键在 [load] 跳过，不当有效条目、不崩；
 * 快照内容能否解码由消费内核（`SessionSnapshotStore.restore` → `decode`）收口，本件
 * 不解析快照串。回执原因只带可读短句，不夹带平台异常对象。
 */
class AndroidPersistencePort(context: Context) : PersistencePort {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun load(keys: List<String>): List<StoredEntry> {
        val out = ArrayList<StoredEntry>(keys.size)
        for (key in keys) {
            val raw = prefs.getString(valueKey(key), null) ?: continue
            val version = prefs.getLong(revisionKey(key), -1L)
            // 半在场（有值无版本或反之）按坏数据跳过，不补默认版本、不冒充有效条目。
            if (version < 0L) continue
            out.add(StoredEntry(key = key, value = raw, version = version))
        }
        return out
    }

    override fun commit(
        mutations: List<Mutation>,
        expectedVersions: Map<String, Long>,
    ): PersistenceCommit {
        if (mutations.isEmpty()) {
            return PersistenceCommit.InvalidBatch("空批量提交：无条目可写，整体不落库")
        }
        val blank = mutations.firstOrNull { it.key.isEmpty() }
        if (blank != null) {
            return PersistenceCommit.InvalidBatch(
                "条目含空键，整批拒绝（键序号 ${mutations.indexOf(blank)}）",
            )
        }

        val conflicts = mutations.filter { m ->
            val expected = expectedVersions[m.key] ?: return@filter false
            expected != currentVersion(m.key)
        }.map { it.key }
        if (conflicts.isNotEmpty()) {
            return PersistenceCommit.Conflict(conflicts, "期望版本号与现存版本不符，整批回滚")
        }

        return runCatching {
            val editor = prefs.edit()
            val newVersions = LinkedHashMap<String, Long>()
            for (m in mutations) {
                val next = currentVersion(m.key) + 1L
                editor.putString(valueKey(m.key), m.value)
                editor.putLong(revisionKey(m.key), next)
                newVersions[m.key] = next
            }
            editor.apply()
            PersistenceCommit.Committed(newVersions)
        }.getOrElse {
            PersistenceCommit.WriteFailed("持久化落盘失败：${it.javaClass.simpleName}")
        }
    }

    override fun listPrefix(prefix: String): List<String> {
        return prefs.all.keys.asSequence()
            .filter { it.startsWith(VALUE_PREFIX) }
            .map { it.removePrefix(VALUE_PREFIX) }
            .filter { it.startsWith(prefix) }
            .sorted()
            .toList()
    }

    /** 现存版本：键在场取版本号；缺席按 0L（新键口径）；半在场按 0L 交冲突闸口校验。 */
    private fun currentVersion(key: String): Long {
        if (!prefs.contains(valueKey(key))) return 0L
        return prefs.getLong(revisionKey(key), 0L)
    }

    private fun valueKey(key: String): String = VALUE_PREFIX + key

    private fun revisionKey(key: String): String = REVISION_PREFIX + key

    companion object {
        /** 独立持久化域 prefs 文件名：与会话 / 复习计划等键隔离，不进默认偏好文件。 */
        private const val PREFS_NAME = "luowen_persistence"

        /** 值键前缀：与版本键前缀区分，列举时只扫这一路。 */
        private const val VALUE_PREFIX = "v/"

        /** 版本键前缀：存长整型版本号，不参与前缀列举结果。 */
        private const val REVISION_PREFIX = "r/"
    }
}
