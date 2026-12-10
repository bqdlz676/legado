package io.legado.app.model

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 上传请求复用配置客户端的契约守卫（源码静态闸门）。
 *
 * 守的边界：上传走 getClient() 配置好的客户端发请求（带重试），不另起裸 OkHttp 调用，保证头 / Cookie / 拦截器一致。
 */
class AnalyzeUrlUploadClientTest {

    @Test
    fun uploadUsesConfiguredClientPath() {
        val lines = analyzeUrlSource().readLines()
        val uploadStart = lines.indexOfFirst { it.contains("suspend fun upload(") }
        assertTrue(uploadStart >= 0)
        val clientCall = lines.drop(uploadStart).first { it.contains("newCallStrResponse") }
        assertTrue(clientCall.contains("getClient().newCallStrResponse(retry)"))
    }

    private fun analyzeUrlSource(): File = listOf(
        File("src/main/java/io/legado/app/model/analyzeRule/AnalyzeUrl.kt"),
        File("app/src/main/java/io/legado/app/model/analyzeRule/AnalyzeUrl.kt"),
    ).firstOrNull { it.isFile } ?: error("AnalyzeUrl.kt not found")
}
