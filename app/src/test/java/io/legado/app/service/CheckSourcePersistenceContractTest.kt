package io.legado.app.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 校验源落库字段与会话释放次序契约守卫（源码静态闸门）。
 *
 * 守的边界：校验服务只写归属字段（completeCheck），不整体 update；会话停止先取消 job 再停自身，
 * 完成事件排在释放调试会话之后，onDestroy 不再补发 DONE。
 */
class CheckSourcePersistenceContractTest {

    @Test
    fun checkServiceOnlyWritesOwnedSourceFields() {
        val service = projectFile("app/src/main/java/io/legado/app/service/CheckSourceService.kt")
        val dao = projectFile("app/src/main/java/io/legado/app/data/dao/BookSourceDao.kt")

        assertTrue(service.contains("bookSourceDao.completeCheck("))
        assertFalse(service.contains("bookSourceDao.update(it)"))
        listOf(
            "respondTime = :respondTime",
            "revision = :revision and status = 'NEEDS_CHECK'",
            "fun completeCheck(",
        ).forEach { assertTrue(dao.contains(it)) }
        assertTrue(service.contains("source.lastUpdateTime != selected.lastUpdateTime"))
        assertTrue(service.contains("Debug.recordCheckResult("))
    }

    @Test
    fun sessionStopCancelsBeforeStoppingAndDoneFollowsRelease() {
        val model = projectFile("app/src/main/java/io/legado/app/model/CheckSource.kt")
        val service = projectFile("app/src/main/java/io/legado/app/service/CheckSourceService.kt")
        assertTrue(model.contains("withContext(IO) { appDb.bookSourceDao.beginCheck(sources) }"))
        assertTrue(model.indexOf("beginCheck(sources)") < model.indexOf("context.startService<CheckSourceService>"))
        assertTrue(model.contains("putExtra(EXTRA_SESSION_ID, sessionId)"))
        assertTrue(model.contains("fun stop(context: Context, sessionId: Long)"))
        assertFalse(model.contains("IntentData.put(\"checkSourceSelectedIds\""))

        val stopBranch = service.substringAfter("IntentAction.stop ->")
            .substringBefore("return super.onStartCommand")
        val cancelIndex = stopBranch.indexOf("checkJob?.cancel()")
        val stopIndex = stopBranch.indexOf("stopSelf(startId)")
        assertTrue(cancelIndex >= 0 && cancelIndex < stopIndex)

        val finishSession = service.substringAfter("private fun finishCheckSession(sessionId: Long)")
            .substringBefore("private suspend fun checkSource")
        val releaseIndex = finishSession.indexOf("Debug.finishChecking(sessionId)")
        val doneIndex = finishSession.indexOf("postEvent(EventBus.CHECK_SOURCE_DONE, sessionId)")
        assertTrue(releaseIndex >= 0 && releaseIndex < doneIndex)
        val onDestroy = service.substringAfter("override fun onDestroy()")
            .substringBefore("private fun check(")
        assertFalse(onDestroy.contains("CHECK_SOURCE_DONE"))
    }

    private fun projectFile(path: String): String {
        var root = File(requireNotNull(System.getProperty("user.dir")) { "工作目录系统属性应存在" })
        repeat(6) {
            val candidate = File(root, path)
            if (candidate.isFile) return candidate.readText()
            root = root.parentFile ?: error("Project root not found for: $path")
        }
        error("Project file not found: $path")
    }
}
