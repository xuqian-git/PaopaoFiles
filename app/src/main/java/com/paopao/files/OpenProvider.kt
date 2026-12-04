package com.paopao.files

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap

/**
 * 把真实存储里的文件交给容器里别的应用打开（视频、音乐、PDF）。
 * 不导出，只能靠打开时附带的临时读权限访问；内容由桌面按路径开好文件描述符直接传过去。
 */
class OpenProvider : ContentProvider() {

    private val bridge by lazy { HostBridge(requireNotNull(context)) }

    override fun onCreate(): Boolean = true

    private fun pathOf(uri: Uri): String = requireNotNull(uri.getQueryParameter("p")) { "缺少路径" }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val status = bridge.connect() as? HostBridge.Status.Ready ?: throw java.io.FileNotFoundException("跑跑桌面没连上")
        return status.service.openFd(pathOf(uri), "r")
    }

    override fun getType(uri: Uri): String? = mimeOf(pathOf(uri))

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val path = pathOf(uri)
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val size = (bridge.connect() as? HostBridge.Status.Ready)?.service?.let { s ->
            runCatching { org.json.JSONObject(s.stat(path)).optLong("size") }.getOrNull()
        }
        return MatrixCursor(cols).apply {
            addRow(cols.map { c ->
                when (c) {
                    OpenableColumns.DISPLAY_NAME -> path.substringAfterLast('/')
                    OpenableColumns.SIZE -> size
                    else -> null
                }
            })
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        const val AUTHORITY = "com.paopao.files.open"

        fun uriFor(path: String): Uri = Uri.Builder().scheme("content").authority(AUTHORITY)
            .appendPath(path.substringAfterLast('/')).appendQueryParameter("p", path).build()

        fun mimeOf(path: String): String =
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(path.substringAfterLast('.', "").lowercase())
                ?: "application/octet-stream"
    }
}
