package io.legado.app.help

import android.net.Uri
import io.legado.app.model.localBook.LocalBook
import io.legado.app.constant.AppConst
import io.legado.app.data.appDb
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.DictRule
import io.legado.app.data.entities.HttpTTS
import io.legado.app.data.entities.KeyboardAssist
import io.legado.app.data.entities.RssSource
import io.legado.app.data.entities.TxtTocRule
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.help.source.clearSharedGlobalState
import io.legado.app.model.BookCover
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.printOnDebug
import splitties.init.appCtx
import java.io.File

object DefaultData {

    /** 随包书目录顺序：外置资源包（books）优先，随包最小可读集（seedbooks）兜底。 */
    private val BUNDLED_BOOK_DIRS = listOf("books", "seedbooks")

    fun upVersion() {
        if (LocalConfig.versionCode < AppConst.appInfo.versionCode) {
            Coroutine.async {
                if (LocalConfig.needUpHttpTTS) {
                    importDefaultHttpTTS()
                }
                if (LocalConfig.needUpTxtTocRule) {
                    importDefaultTocRules()
                }
                if (LocalConfig.needUpRssSources) {
                    importDefaultRssSources()
                }
                if (LocalConfig.needUpDictRule) {
                    importDefaultDictRules()
                }
            }.onError {
                it.printOnDebug()
            }
        }
    }

    val httpTTS: List<HttpTTS> by lazy {
        val json =
            String(
                appCtx.assets.open("defaultData${File.separator}httpTTS.json")
                    .readBytes()
            )
        HttpTTS.fromJsonArray(json).getOrElse {
            emptyList()
        }
    }

    val bookSources: List<BookSource> by lazy {
        val json = String(
            appCtx.assets.open("defaultData${File.separator}bookSources.json").readBytes()
        )
        GSON.fromJsonArray<BookSource>(json).getOrElse {
            emptyList()
        }
    }

    /**
     * 首次启动：书源表为空时导入内置优选书源
     */
    fun importDefaultBookSourcesIfEmpty() {
        Coroutine.async {
            if (appDb.bookSourceDao.all.isEmpty()) {
                val list = bookSources
                if (list.isNotEmpty()) {
                    appDb.bookSourceDao.insert(*list.toTypedArray())
                }
            }
        }.onError {
            it.printOnDebug()
        }
    }

    /**
     * 首次启动 / 资源包导入后：把 books 目录里的 txt 铺到私有目录并导入书架。
     *
     * patch132（方案 A）：books 树可能已从 APK 摘出，资产来自外置资源包解包目录；
     * 解析统一走 [ExternalAssetResolver]（外置包优先、APK assets 兜底）。
     *
     * 幂等口径与旧版一致：已存在且非空的文件跳过；已入库的书（按 bookUrl）跳过。
     * 树不可得（资源包未导入）时静默返回——首启书架为空，由设置页提示导入资源包，不报错、不崩。
     *
     * 外置包原文已在私有目录（external-assets/books），直接登记入库，不再二次拷贝；
     * APK 内置资产（切回单体包时）仍按旧版拷到 filesDir/books 再登记。
     */
    fun importBundledBooks() {
        Coroutine.async {
            try {
                val dir = File(appCtx.filesDir, "books")
                if (!dir.exists()) dir.mkdirs()
                // patch240：books 树按方案 A 从 APK 摘出后，随包只剩 seedbooks 里的
                // 最小可读集（论语集注/诗经/楚辞补注/孟子/老子王弼注，约 1.2MB）。
                // 两个来源都要铺：books 由外置资源包提供，seedbooks 随包常驻。
                for (assetDir in BUNDLED_BOOK_DIRS) {
                    val names = ExternalAssetResolver.list(appCtx, assetDir) ?: continue
                    for (n in names) {
                        if (!n.endsWith(".txt")) continue
                        val out = File(dir, n)
                        if (out.exists() && out.length() > 0L) continue
                        // 外置包：原文已落私有目录，无需再拷一份。
                        if (ExternalAssetResolver.externalFile(appCtx, "$assetDir/$n") != null) continue
                        ExternalAssetResolver.open(appCtx, "$assetDir/$n")?.use { ins ->
                            out.outputStream().use { o -> ins.copyTo(o) }
                        }
                    }
                }
                // 书架登记：filesDir/books（旧拷贝 / 单体包）与外置包解包目录一并扫描。
                val scanDirs = listOf(
                    dir,
                    File(ExternalAssetResolver.externalRoot(appCtx), "books"),
                )
                for (scanDir in scanDirs) {
                    for (f in scanDir.listFiles() ?: emptyArray()) {
                        if (!f.name.endsWith(".txt") || f.length() == 0L) continue
                        val uri = Uri.fromFile(f)
                        if (appDb.bookDao.getBook(uri.toString()) != null) continue
                        try {
                            LocalBook.importFile(uri)
                        } catch (e: Exception) {
                            e.printOnDebug()
                        }
                    }
                }
            } catch (e: Exception) {
                e.printOnDebug()
            }
        }.onError {
            it.printOnDebug()
        }
    }

    /**
     * 从用户选择的外置资源包 zip 导入 books / map / people（patch132）。
     *
     * 校验（版本号 + 逐条 sha256）由 [ExternalAssetsPack.importPack] 负责；
     * 导入成功后回调 [importBundledBooks] 把新解出的书登记进书架。
     * 失败不抛到 UI 层之外：错误消息经 [onError] 回吐，可重试。
     */
    fun importExternalPack(
        uri: Uri,
        onError: (String) -> Unit = {},
        onSuccess: (ExternalAssetsPack.ImportResult) -> Unit = {},
    ) {
        Coroutine.async {
            ExternalAssetsPack.importPack(appCtx, uri)
        }.onSuccess { result ->
            importBundledBooks()
            onSuccess(result)
        }.onError {
            onError(it.localizedMessage ?: it.message ?: "资源包导入失败")
            it.printOnDebug()
        }
    }

    val readConfigs: List<ReadBookConfig.Config> by lazy {
        val json = String(
            appCtx.assets.open("defaultData${File.separator}${ReadBookConfig.configFileName}")
                .readBytes()
        )
        GSON.fromJsonArray<ReadBookConfig.Config>(json).getOrNull()
            ?: emptyList()
    }

    val txtTocRules: List<TxtTocRule> by lazy {
        val json = String(
            appCtx.assets.open("defaultData${File.separator}txtTocRule.json")
                .readBytes()
        )
        GSON.fromJsonArray<TxtTocRule>(json).getOrNull() ?: emptyList()
    }

    val themeConfigs: List<ThemeConfig.Config> by lazy {
        val json = String(
            appCtx.assets.open("defaultData${File.separator}${ThemeConfig.configFileName}")
                .readBytes()
        )
        GSON.fromJsonArray<ThemeConfig.Config>(json).getOrNull() ?: emptyList()
    }

    val rssSources: List<RssSource> by lazy {
        val json = String(
            appCtx.assets.open("defaultData${File.separator}rssSources.json")
                .readBytes()
        )
        GSON.fromJsonArray<RssSource>(json).getOrDefault(emptyList())
    }

    val coverRule: BookCover.CoverRule by lazy {
        val json = String(
            appCtx.assets.open("defaultData${File.separator}coverRule.json")
                .readBytes()
        )
        GSON.fromJsonObject<BookCover.CoverRule>(json).getOrThrow()
    }

    val dictRules: List<DictRule> by lazy {
        val json = String(
            appCtx.assets.open("defaultData${File.separator}dictRules.json")
                .readBytes()
        )
        GSON.fromJsonArray<DictRule>(json).getOrThrow()
    }

    val keyboardAssists: List<KeyboardAssist> by lazy {
        val json = String(
            appCtx.assets.open("defaultData${File.separator}keyboardAssists.json")
                .readBytes()
        )
        GSON.fromJsonArray<KeyboardAssist>(json).getOrThrow()
    }

    fun importDefaultHttpTTS() {
        appDb.httpTTSDao.all
            .filter { it.id < 0 }
            .forEach { it.clearSharedGlobalState() }
        appDb.httpTTSDao.deleteDefault()
        appDb.httpTTSDao.insert(*httpTTS.toTypedArray())
    }

    fun importDefaultTocRules() {
        appDb.txtTocRuleDao.deleteDefault()
        appDb.txtTocRuleDao.insert(*txtTocRules.toTypedArray())
    }

    fun importDefaultRssSources() {
        appDb.rssSourceDao.all
            .filter { it.sourceGroup == "legado" }
            .forEach { it.clearSharedGlobalState() }
        appDb.rssSourceDao.deleteDefault()
        appDb.rssSourceDao.insert(*rssSources.toTypedArray())
    }

    fun importDefaultDictRules() {
        appDb.dictRuleDao.insert(*dictRules.toTypedArray())
    }

}
