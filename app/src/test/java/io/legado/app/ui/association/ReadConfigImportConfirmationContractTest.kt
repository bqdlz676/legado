package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReadConfigImportConfirmationContractTest {

    @Test
    fun `online read config waits for confirmation before importing`() {
        val activity = projectFile(
            "src/main/java/io/legado/app/ui/association/OnLineImportActivity.kt"
        )
        val viewModel = projectFile(
            "src/main/java/io/legado/app/ui/association/OnLineImportViewModel.kt"
        )
        // 原锁 confirmReadConfigImport() 私有函数内 yesButton（旧 DialogFragment 确认按钮名）
        // → 现锁 readConfigPending 确认分支内 InkButton 的 ok/cancel 回调（原因：生产已改为 Compose 壳，
        //   确认 UI 由 readConfigPending 状态驱动，旧私有函数与 yesButton 字段在现行源码均不存在）。
        val confirmation = activity.substringAfter("pending != null -> Column(")
            .substringBefore("outcome != null ->")
        val directLoad = viewModel.substringAfter("fun getReadConfig(url: String)")
            .substringBefore("fun importReadConfig()")
        val confirmedImport = viewModel.substringAfter("fun importReadConfig()")
            .substringBefore("fun cancelReadConfigImport()")
        val binaryImport = viewModel.substringAfter("\"application/zip\".toMediaType(),")
            .substringBefore("else ->")

        assertTrue(activity.contains("\"/readConfig\" -> viewModel.getReadConfig(url)"))
        assertTrue(activity.contains("viewModel.readConfigLive.observe(this)"))
        assertEquals(3, Regex("viewModel\\.determineType\\(url\\)").findAll(activity).count())
        assertTrue(
            activity.indexOf("if (viewModel.intentHandled) return") <
                    activity.indexOf("intent.data?.let")
        )
        assertTrue(confirmation.contains("getString(R.string.ok)"))
        assertTrue(confirmation.contains("viewModel.importReadConfig()"))
        assertTrue(confirmation.contains("viewModel.cancelReadConfigImport()"))
        assertTrue(confirmation.contains("getString(R.string.cancel)"))
        assertFalse(directLoad.contains("ReadBookConfig.import"))
        assertTrue(confirmedImport.contains("val bytes = readConfigLive.value ?: return"))
        assertTrue(
            confirmedImport.indexOf("readConfigLive.value = null") <
                    confirmedImport.indexOf("ReadBookConfig.import(bytes)")
        )
        assertTrue(binaryImport.contains("rs.bytes()"))
        assertFalse(binaryImport.contains("importReadConfig"))
        assertFalse(activity.contains("viewModel.importReadConfig(bytes"))
    }

    private fun projectFile(pathInApp: String): String {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?.readText()
            ?: error("Missing project file: $pathInApp")
    }
}
