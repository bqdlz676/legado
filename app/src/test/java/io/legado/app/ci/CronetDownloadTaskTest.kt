package io.legado.app.ci

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Cronet 原生依赖的打包 / 混淆契约守卫（静态源码闸门）。
 *
 * 守三条：① `.so` 文件名按 ABI 显式拼接并加引号，不用无引号占位，避免占位符被当文件名歧义解析；
 * ② release 混淆要抑制 future platform 类的警告、保留 protobuf 消息字段成员；
 * ③ 更新脚本须同步共享与通用两套混淆规则，缺一套混淆后反射丢字段。
 */
class CronetDownloadTaskTest {

    private val downloadTask by lazy {
        readProjectFile("app/download.gradle").replace("\r\n", "\n")
    }

    @Test
    fun `cronet metadata resolves ABI library file names explicitly`() {
        val safeFileName = "\"${'$'}{abi}.so\""
        val ambiguousFileName = "\"${'$'}abi.so\""

        assertTrue(downloadTask.contains("new File(soPath, $safeFileName)"))
        assertFalse(downloadTask.contains("new File(soPath, $ambiguousFileName)"))
    }

    @Test
    fun `cronet future platform reference has release shrinker suppression`() {
        val proguardRules = readProjectFile("app/proguard-rules.pro")

        assertTrue(
            proguardRules.contains(
                "-dontwarn android.app.privatecompute.PccSandboxManager"
            )
        )
    }

    @Test
    fun `cronet protobuf message fields survive release shrinking`() {
        val proguardRules = readProjectFile("app/cronet-proguard-rules.pro")

        assertTrue(
            proguardRules.contains(
                "-keepclassmembers class * extends " +
                    "org.chromium.net.internal.com.google.protobuf.GeneratedMessageLite"
            )
        )
    }

    @Test
    fun `cronet updater retains shared and common shrinker rules`() {
        val updater = readProjectFile(".github/scripts/cronet.sh")
        val syncRules = updater.substringAfter("sync_proguard_rules() {")
            .substringBefore("properties_file=")

        assertTrue(syncRules.contains("cronet_shared_proguard.cfg"))
        assertTrue(syncRules.contains("cronet_impl_common_proguard.cfg"))
    }

    private fun readProjectFile(path: String): String {
        val userDir = requireNotNull(System.getProperty("user.dir")) { "工作目录系统属性应存在" }
        return generateSequence(File(userDir)) {
            it.parentFile
        }.map {
            File(it, path)
        }.first { it.isFile }.readText()
    }
}
