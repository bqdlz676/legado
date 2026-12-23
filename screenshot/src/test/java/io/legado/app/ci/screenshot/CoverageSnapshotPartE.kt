package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test

/**
 * 帧覆盖补批 · E 组（阅读页空页 / 字段缺失兜底帧）。
 *
 * 出帧口径与既有 C / D 批一致：只灌展示模型与空回调，不起 ViewModel / Room / 网络 / 路由；
 * 不反射私有字段、不 mock 真实分支、不改生产件。帧文件名由 Paparazzi 按 包名_类名_方法名 生成；
 * 方法名统一 `covE_` 前缀，避免与既有帧重名。
 *
 * 替代件与原因：生产正文链路 `TextPage` / `ChapterProvider` / `ContentTextView` 在 Paparazzi
 * 单测环境拿不到已初始化的 `appCtx` / Resources / SP / 字体文件，构造即 NPE（口径见
 * [ReaderPreviewFixtures] 类 KDoc），阅读壳正文既已委托给可注入的纯 Compose 镜像 [ReaderPreviewBody]
 * （既有样例 `ReaderSnapshotPartA.readerBodyPage` 走同一镜像灌 `ReaderPreviewPage`）；本帧复用
 * 同一镜像，用其可见入参 [ReaderPreviewPage] 构造「空正文」态：正文行清单为空，书名 / 章节 /
 * 时间 / 页脚槽位全部空串，对应标题 / 时间 / 字数缺失兜底。引擎自绘正文（竖排分列 / 逐列命中 /
 * 掀角翻页）本批不入帧，缺口见接线台账。
 */
class CoverageSnapshotPartE {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /**
     * 阅读页空正文态：无正文行，页眉 / 头部 / 页脚槽位落空串，纸面留空不崩。
     *
     * 数据模型 [ReaderPreviewPage]：`lines` 空清单，`bookTitle` / `chapterTitle` / 头部三槽 /
     * 页脚三槽空串，`progress` = 0f；槽位空串口径对齐 `ReaderInfoValues` 缺省回落（标题 / 时间 /
     * 页码 / 章序槽位默认空串）。
     */
    @Test
    fun covE_readerEmptyPage() {
        paparazzi.snapshot {
            ReaderPreviewBody(
                ReaderPreviewPage(
                    bookTitle = "",
                    chapterTitle = "",
                    headerLeft = "",
                    headerMiddle = "",
                    headerRight = "",
                    footerLeft = "",
                    footerMiddle = "",
                    footerRight = "",
                    progress = 0f,
                    lines = emptyList(),
                ),
            )
        }
    }
}
