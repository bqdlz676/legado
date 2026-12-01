package io.legado.app.ui.association

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class FileAssociationLoadingStateTest {

    private val source = readProjectFile(
        "src/main/java/io/legado/app/ui/association/FileAssociationActivity.kt"
    )

    @Test
    fun `loading is hidden before import dialogs and permission failure`() {
        // 原锁：三条回调路径都调旧 ViewBinding 的 binding.rotateLoading.gone() 收掉加载指示。
        // 失效因：C5 Compose 重写后 rotateLoading 视图字段已移除；loading 提为 Activity 字段级
        // Compose state（private var loading by mutableStateOf(true)），回调路径改写该 state。
        // 现锁：三条路径（在线导入跳转 / 成功弹窗分流 / 存储权限拒绝）都把 loading 置 false，
        // 即离开加载态；逐字锚现行源码里的 `loading = false`。
        val onlineImportObserver = source.substringAfter("viewModel.onLineImportLive.observe(this)")
            .substringBefore("viewModel.successLive.observe(this)")
        val successObserver = source.substringAfter("viewModel.successLive.observe(this)")
            .substringBefore("viewModel.errorLive.observe(this)")
        val permissionDenied = source.substringAfter("}.onDenied {")
            .substringBefore("}.request()")

        assertTrue(onlineImportObserver.contains("loading = false"))
        assertTrue(successObserver.contains("loading = false"))
        assertTrue(permissionDenied.contains("loading = false"))
    }

    @Test
    fun `folder selection does not leave loading visible`() {
        // 原锁：选目录路径不出现 rotateLoading.visible()，且 gone() 先于 localBookTreeSelect.launch。
        // 失效因：rotateLoading 视图字段已移除；目录确认改走 Compose 的 dirConfirm 状态卡，
        // 选择器 launch 移到确认卡 onConfirm 分支，函数体内不再有视图显隐调用。
        // 现锁：chooseBookDirectory 函数体不重新置起 loading（无 loading = true）；
        // 未配置目录时置 dirConfirm = true 走确认卡；launch 前先置 choosingLocalBookDirectory = true。
        val folderSelection = source.substringAfter("private fun chooseBookDirectory()")
            .substringBefore("private fun showDialog")

        assertFalse(folderSelection.contains("loading = true"))
        assertTrue(folderSelection.contains("dirConfirm = true"))
        assertTrue(
            source.indexOf("viewModel.choosingLocalBookDirectory = true") <
                source.indexOf("localBookTreeSelect.launch")
        )
    }

    @Test
    fun `copy attempt owns loading lifecycle`() {
        // 原锁：本地书籍导入观察器按 importing 切 rotateLoading.visible()/gone()。
        // 失效因：rotateLoading 视图字段已移除；loading 改为字段级 Compose state，观察器在
        // localBookBatch 尚为空时跟随 importing 切换（已有批量结果则不覆盖弹窗态）。
        // 现锁：观察器 `loading = importing`；ViewModel 起步置 importingLocalBooks = true、
        // onFinally 置 false，复制尝试自拥加载生命周期。
        val observer = source.substringAfter("viewModel.importingLocalBooks.observe(this)")
            .substringBefore("viewModel.importedLocalBooks.observe(this)")
        val copy = readProjectFile("src/main/java/io/legado/app/ui/association/FileAssociationViewModel.kt")
            .substringAfter("fun importLocalBooks(directory: Uri)")
            .substringBefore("private fun reportSharedImportError")
        assertTrue(observer.contains("loading = importing"))
        assertTrue(copy.contains("importingLocalBooks.value = true"))
        assertTrue(copy.contains(".onFinally { importingLocalBooks.value = false }"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
