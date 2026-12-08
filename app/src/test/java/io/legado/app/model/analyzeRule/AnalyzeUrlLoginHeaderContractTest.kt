package io.legado.app.model.analyzeRule

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 登录请求头的同源放行契约守卫（源码静态闸门）。
 *
 * 守的边界：登录头只在同源站点带上——命中登录头且目标域与书源主域忽略大小写相等才放行，避免登录凭证跨站泄漏。
 */
class AnalyzeUrlLoginHeaderContractTest {

    @Test
    fun `login headers are restricted to the source site`() {
        val source = File("src/main/java/io/legado/app/model/analyzeRule/AnalyzeUrl.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(source.contains("hasLoginHeader && isLoginHeaderSite(mUrl)"))
        assertTrue(source.contains("NetworkUtils.getSubDomainOrNull(source.getKey())"))
        assertTrue(source.contains("targetDomain.equals(sourceDomain, ignoreCase = true)"))
    }
}
