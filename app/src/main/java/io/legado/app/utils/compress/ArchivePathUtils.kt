package io.legado.app.utils.compress

import io.legado.app.utils.isSameOrDescendantOf
import java.io.File
import java.io.FileNotFoundException

private const val INVALID_ARCHIVE_PATH = "压缩文件只能解压到指定路径"
private val windowsDrivePath = Regex("^[A-Za-z]:.*")

/**
 * 解析压缩条目落盘路径；绝对路径、盘符、跳出目标目录一律拒。
 * 为什么先拦绝对路径再做 canonical 比对：相对路径含 `..` 时规范化后才看得出越界，两道检查合起来防 zip slip。
 */
internal fun resolveArchiveEntryFile(destDir: File, entryName: String): File {
    if (entryName.startsWith('/') ||
        entryName.startsWith('\\') ||
        windowsDrivePath.matches(entryName) ||
        File(entryName).isAbsolute
    ) {
        throw SecurityException(INVALID_ARCHIVE_PATH)
    }

    val canonicalDestDir = destDir.canonicalFile
    val canonicalEntryFile = File(canonicalDestDir, entryName).canonicalFile
    if (!canonicalEntryFile.isSameOrDescendantOf(canonicalDestDir)) {
        throw SecurityException(INVALID_ARCHIVE_PATH)
    }
    return canonicalEntryFile
}

/**
 * 准备条目落盘文件：目录/父目录按需创建，文件补可读可执行位。
 * 为什么创建后再解析一次：建目录后真实路径可能与拼串不同，重新规范化确认仍在目标目录内再写。
 */
internal fun prepareArchiveEntryFile(
    destDir: File,
    entryName: String,
    isDirectory: Boolean,
): File {
    var entryFile = resolveArchiveEntryFile(destDir, entryName)
    if (isDirectory) {
        if (!entryFile.exists() && !entryFile.mkdirs() && !entryFile.isDirectory) {
            throw FileNotFoundException("Unable to create archive directory: $entryFile")
        }
        return resolveArchiveEntryFile(destDir, entryName)
    }

    val parent = entryFile.parentFile
    if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory) {
        throw FileNotFoundException("Unable to create archive directory: $parent")
    }
    entryFile = resolveArchiveEntryFile(destDir, entryName)
    if (!entryFile.exists() && entryFile.createNewFile()) {
        entryFile.setReadable(true)
        entryFile.setExecutable(true)
    }
    return resolveArchiveEntryFile(destDir, entryName)
}
