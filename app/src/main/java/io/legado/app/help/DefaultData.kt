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
import io.legado.app.help.data.DataAssets
import io.legado.app.help.source.clearSharedGlobalState
import io.legado.app.model.BookCover
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.printOnDebug
import splitties.init.appCtx
import java.io.File

object DefaultData {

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
        val json = DataAssets.readText("defaultData${File.separator}httpTTS.json")
            ?: return@lazy emptyList()
        HttpTTS.fromJsonArray(json).getOrElse {
            emptyList()
        }
    }

    val bookSources: List<BookSource> by lazy {
        val json = DataAssets.readText("defaultData${File.separator}bookSources.json")
            ?: return@lazy emptyList()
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
     * 首次启动：把古籍原文铺到私有目录并导入书架。
     *
     * 两处来源（DataAssets 统一「包优先、内置回落」，缺件返 null 不抛）：
     * 1. APK 内置精选 `books_bundled/`：首启即有书可读，随包携带；
     * 2. 按需安装的全库数据包登记在 `books/` 下的成员：包装好后新增的书也能被列出并导入。
     *
     * 兜底口径：两处都没有时安静返回，不抛异常、不建空书；单本铺录/导入失败只记调试日志，
     * 不中断其余书籍；私有目录里已存在且非空的文件原样保留，不重复覆盖。
     */
    fun importBundledBooks() {
        Coroutine.async {
            try {
                val dir = File(appCtx.filesDir, "books")
                if (!dir.exists()) dir.mkdirs()
                // 内置精选目录 + 已装全库目录，逐个铺到私有目录
                for (source in arrayOf("books_bundled", "books")) {
                    val names = DataAssets.list(source)
                    for (n in names) {
                        if (!n.endsWith(".txt")) continue
                        val out = File(dir, n)
                        if (out.exists() && out.length() > 0L) continue
                        try {
                            val ins = DataAssets.open("$source/$n") ?: continue
                            ins.use { stream ->
                                out.outputStream().use { o -> stream.copyTo(o) }
                            }
                        } catch (e: Exception) {
                            e.printOnDebug()
                        }
                    }
                }
                for (f in dir.listFiles() ?: emptyArray()) {
                    if (!f.name.endsWith(".txt") || f.length() == 0L) continue
                    val uri = Uri.fromFile(f)
                    if (appDb.bookDao.getBook(uri.toString()) != null) continue
                    try {
                        LocalBook.importFile(uri)
                    } catch (e: Exception) {
                        e.printOnDebug()
                    }
                }
            } catch (e: Exception) {
                e.printOnDebug()
            }
        }.onError {
            it.printOnDebug()
        }
    }

    val readConfigs: List<ReadBookConfig.Config> by lazy {
        val json = DataAssets.readText("defaultData${File.separator}${ReadBookConfig.configFileName}")
            ?: return@lazy emptyList()
        GSON.fromJsonArray<ReadBookConfig.Config>(json).getOrNull()
            ?: emptyList()
    }

    val txtTocRules: List<TxtTocRule> by lazy {
        val json = DataAssets.readText("defaultData${File.separator}txtTocRule.json")
            ?: return@lazy emptyList()
        GSON.fromJsonArray<TxtTocRule>(json).getOrNull() ?: emptyList()
    }

    val themeConfigs: List<ThemeConfig.Config> by lazy {
        val json = DataAssets.readText("defaultData${File.separator}${ThemeConfig.configFileName}")
            ?: return@lazy emptyList()
        GSON.fromJsonArray<ThemeConfig.Config>(json).getOrNull() ?: emptyList()
    }

    val rssSources: List<RssSource> by lazy {
        val json = DataAssets.readText("defaultData${File.separator}rssSources.json")
            ?: return@lazy emptyList()
        GSON.fromJsonArray<RssSource>(json).getOrDefault(emptyList())
    }

    val coverRule: BookCover.CoverRule by lazy {
        val json = DataAssets.readText("defaultData${File.separator}coverRule.json")
            ?: return@lazy BookCover.CoverRule(enable = false, searchUrl = "", coverRule = "")
        GSON.fromJsonObject<BookCover.CoverRule>(json).getOrThrow()
    }

    val dictRules: List<DictRule> by lazy {
        val json = DataAssets.readText("defaultData${File.separator}dictRules.json")
            ?: return@lazy emptyList()
        GSON.fromJsonArray<DictRule>(json).getOrThrow()
    }

    val keyboardAssists: List<KeyboardAssist> by lazy {
        val json = DataAssets.readText("defaultData${File.separator}keyboardAssists.json")
            ?: return@lazy emptyList()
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
