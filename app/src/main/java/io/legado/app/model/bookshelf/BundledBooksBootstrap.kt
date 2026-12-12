package io.legado.app.model.bookshelf

import io.legado.app.constant.AppLog
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import splitties.init.appCtx

/**
 * 内置公版古籍装机闸门：首次启动后台批量落库，之后只做就绪度刷新；提供手动重装入口。
 *
 * 触发时机：
 * - **首次启动**：挂在 `App` 既有后台协程里（与数据包自动编排、内核装配同级），主线程零阻塞；
 *   首次装机解析目录 + 准入过滤 + 逐条判重落库，全程 IO 调度，不阻首屏、不弹阻塞弹窗。
 * - **后续启动**：装机标记已落盘 → 跳过批量落库，只跑一次 [BundledBooksImporter.refreshReadiness]，
 *   把已补装数据包里的待装条目转可读态；不重复铺正文、不重复写章节。
 * - **手动触发**：[reinstall] 清掉装机标记后重走首装链；供详情 / 书架的手动重装入口调用。
 *
 * 耗时控制：
 * - 批量落库与正文铺录都在 IO 调度器，可被协程取消；单条异常收口到 [AppLog]，不拖垮整批；
 * - 正文只在条目可读时按需铺私有目录，待装条目不拷正文、不预生成章节；
 * - 进程内并发去重：一批未结束前重复进调用直接返回，重启进程后复位是可接受边界。
 *
 * 失败口径：清单缺件 / 解析异常批次落空并落日志，不崩启动链；已落库记录不因重装被清阅读进度。
 */
object BundledBooksBootstrap {

    /** 装机标记键位：与数据包选择集 / 其它偏好分键，不共用。 */
    private const val PREF_INSTALLED = "bundled_books_installed_v1"

    /** 进程内并发去重：一批未结束前重复进调用直接返回。 */
    @Volatile
    private var running = false

    /** 首启入口：未装机则批量落库；已装机则只刷新就绪度。异常不穿透到启动链。返回批次摘要，异常返 null。 */
    suspend fun installIfNeeded(): BundledBooksImporter.InstallSummary? = withContext(Dispatchers.IO) {
        if (running) return@withContext null
        running = true
        try {
            if (appCtx.getPrefBoolean(PREF_INSTALLED, false)) {
                BundledBooksImporter.refreshReadiness()
                return@withContext null
            }
            val all = BundledBookCatalog.load()
            val report = BundledBookCatalog.classify(all)
            val summary = BundledBooksImporter.installAll(report.admitted)
            appCtx.putPrefBoolean(PREF_INSTALLED, true)
            AppLog.put(
                "内置古籍装机完成：准入 ${summary.eligible}，可读 ${summary.ready}，" +
                    "待装 ${summary.pending}，失败 ${summary.failed}，未准入 ${report.rejected.size}",
            )
            summary
        } catch (e: Throwable) {
            AppLog.put("内置古籍装机异常", e)
            null
        } finally {
            running = false
        }
    }

    /** 手动重装：清装机标记后重走首装链；既有记录按唯一键判重，不重复落书。返回批次摘要，异常返 null。 */
    suspend fun reinstall(): BundledBooksImporter.InstallSummary? = withContext(Dispatchers.IO) {
        appCtx.putPrefBoolean(PREF_INSTALLED, false)
        installIfNeeded()
    }

    /** 装机标记是否已落盘：面板据此区分「尚未装机 / 已装机」边界，不把无记录冒充 0 条。 */
    fun isInstalledFlagSet(): Boolean = appCtx.getPrefBoolean(PREF_INSTALLED, false)
}
