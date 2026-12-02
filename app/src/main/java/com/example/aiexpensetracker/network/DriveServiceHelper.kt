package com.example.aiexpensetracker.network

import com.google.api.client.http.FileContent
import com.google.api.services.drive.Drive
import com.google.api.services.drive.model.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import java.util.Collections

class DriveServiceHelper(private val mDriveService: Drive) {

    companion object {
        // 🟢 改为 ZIP 后缀，包含 JSON + 图片
        private const val BACKUP_FILE_NAME = "expense_backup.zip"
    }

    // 🟢 新增：记录最近一次失败的真实原因（异常信息），
    // 之前 catch 块只 printStackTrace() 到 logcat，用户和上层代码完全看不到具体是什么错，
    // 只会拿到一个 null，导致"备份/还原失败"跟"确实没有备份"这两种情况没法区分。
    var lastError: String? = null
        private set

    var lastUploadedModifiedMs: Long? = null
        private set

    /**
     * 1. 上传 ZIP 文件
     * @param localZipFile 本地已打包好的 zip 文件
     */
    suspend fun uploadZipFile(localZipFile: java.io.File): String? = withContext(Dispatchers.IO) {
        try {
            lastError = null
            lastUploadedModifiedMs = null
            // 先检查 Drive 上是否已有备份
            val fileId = searchFile(BACKUP_FILE_NAME)

            val metadata = File()
                .setName(BACKUP_FILE_NAME)
                .setMimeType("application/zip") // 🟢 类型改为 zip
                .setParents(Collections.singletonList("appDataFolder")) // 存入私有目录

            // 🟢 使用 FileContent 上传文件流
            val content = FileContent("application/zip", localZipFile)

            if (fileId == null) {
                // 不存在 -> 创建
                val file = mDriveService.files().create(metadata, content)
                    .setFields("id, modifiedTime")
                    .execute()
                lastUploadedModifiedMs = file.modifiedTime?.value
                file.id
            } else {
                // 已存在 -> 覆盖
                val updated = mDriveService.files().update(fileId, null, content)
                    .setFields("id, modifiedTime")
                    .execute()
                lastUploadedModifiedMs = updated.modifiedTime?.value
                fileId
            }
        } catch (e: Exception) {
            e.printStackTrace()
            lastError = e.message ?: e.javaClass.simpleName
            null
        }
    }

    /**
     * 2. 下载 ZIP 文件
     * @param targetFile 下载到的本地目标文件 (通常是 cache 里的临时文件)
     * @param fileId Drive 上的文件 ID
     */
    suspend fun downloadZipFile(targetFile: java.io.File, fileId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            lastError = null
            val outputStream = FileOutputStream(targetFile)
            // 执行下载并将流写入 targetFile
            mDriveService.files().get(fileId).executeMediaAndDownloadTo(outputStream)
            outputStream.flush()
            outputStream.close()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            lastError = e.message ?: e.javaClass.simpleName
            false
        }
    }

    /**
     * 3. 搜索文件 ID + 最后修改时间戳（仅约 200B 元数据请求，用于跳过无变更的下载）
     */
    suspend fun searchFileWithMeta(fileName: String): Pair<String, Long>? = withContext(Dispatchers.IO) {
        try {
            lastError = null
            val result = mDriveService.files().list()
                .setSpaces("appDataFolder")
                .setQ("name = '$fileName' and trashed = false")
                .setFields("files(id, name, modifiedTime)")
                .execute()

            val first = result.files.firstOrNull() ?: return@withContext null
            first.id to (first.modifiedTime?.value ?: 0L)
        } catch (e: Exception) {
            e.printStackTrace()
            lastError = e.message ?: e.javaClass.simpleName
            null
        }
    }

    /**
     * 3. 搜索文件 ID (通用方法)
     */
    suspend fun searchFile(fileName: String): String? = withContext(Dispatchers.IO) {
        try {
            lastError = null
            val result = mDriveService.files().list()
                .setSpaces("appDataFolder")
                .setQ("name = '$fileName' and trashed = false")
                .setFields("files(id, name)")
                .execute()

            if (result.files.isNotEmpty()) result.files[0].id else null
        } catch (e: Exception) {
            e.printStackTrace()
            lastError = e.message ?: e.javaClass.simpleName
            null
        }
    }

    /** Lists filenames -> fileIds currently stored in appDataFolder (returns null on error). */
    suspend fun listAppDataFiles(): Map<String, String>? = withContext(Dispatchers.IO) {
        try {
            lastError = null
            val map = mutableMapOf<String, String>()
            var pageToken: String? = null
            do {
                val result = mDriveService.files().list()
                    .setSpaces("appDataFolder")
                    .setQ("trashed = false")
                    .setPageSize(1000)
                    .setPageToken(pageToken)
                    .setFields("nextPageToken, files(id, name)")
                    .execute()
                result.files?.forEach { f ->
                    if (!f.name.isNullOrBlank() && !f.id.isNullOrBlank()) {
                        map[f.name] = f.id
                    }
                }
                pageToken = result.nextPageToken
            } while (pageToken != null)
            map
        } catch (e: Exception) {
            e.printStackTrace()
            lastError = e.message ?: e.javaClass.simpleName
            null
        }
    }

    /** Uploads an individual receipt image into appDataFolder for incremental sync. */
    suspend fun uploadMediaFile(localFile: java.io.File, mimeType: String = "image/jpeg"): String? =
        withContext(Dispatchers.IO) {
            try {
                lastError = null
                val metadata = File()
                    .setName(localFile.name)
                    .setMimeType(mimeType)
                    .setParents(Collections.singletonList("appDataFolder"))
                val content = FileContent(mimeType, localFile)
                val created = mDriveService.files().create(metadata, content)
                    .setFields("id")
                    .execute()
                created.id
            } catch (e: Exception) {
                e.printStackTrace()
                lastError = e.message ?: e.javaClass.simpleName
                null
            }
        }
}