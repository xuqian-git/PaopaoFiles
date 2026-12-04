package com.paopao.files

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class Volume(
    val id: String,
    val kind: String,
    val label: String,
    val path: String,
    val total: Long,
    val free: Long,
    val removable: Boolean,
) {
    companion object {
        fun parse(json: String): List<Volume> {
            val arr = JSONArray(json)
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Volume(o.getString("id"), o.getString("kind"), o.getString("label"), o.getString("path"),
                    o.optLong("total"), o.optLong("free"), o.optBoolean("removable"))
            }
        }
    }
}

data class Entry(
    val name: String,
    val path: String,
    val dir: Boolean,
    val size: Long,
    val mtime: Long,
    val count: Int,
) {
    val ext: String get() = if (dir) "" else name.substringAfterLast('.', "").lowercase()

    companion object {
        fun parse(o: JSONObject) = Entry(
            o.getString("name"), o.getString("path"), o.getBoolean("dir"),
            o.optLong("size"), o.optLong("mtime"), o.optInt("count"),
        )

        fun parseArray(arr: JSONArray): List<Entry> = (0 until arr.length()).map { parse(arr.getJSONObject(it)) }
    }
}

data class Conflict(
    val src: String,
    val name: String,
    val dir: Boolean,
    val srcSize: Long,
    val srcMtime: Long,
    val dstSize: Long,
    val dstMtime: Long,
) {
    companion object {
        fun parse(json: String): List<Conflict> {
            val arr = JSONArray(json)
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Conflict(o.getString("src"), o.getString("name"), o.optBoolean("dir"),
                    o.optLong("srcSize"), o.optLong("srcMtime"), o.optLong("dstSize"), o.optLong("dstMtime"))
            }
        }
    }
}

/** 文件类型：色块颜色和上面的三四个字母。 */
enum class FileKind(val label: String, val color: Color) {
    Apk("APK", Color(0xFF23895A)),
    Video("视频", Color(0xFF7448E0)),
    Image("图片", Color(0xFF147F86)),
    Audio("音乐", Color(0xFFB23A76)),
    Plugin("功能包", Color(0xFFB23A76)),
    Archive("压缩", Color(0xFF8A5C0C)),
    Pdf("PDF", Color(0xFFC23B30)),
    Text("文本", Color(0xFF4B5566)),
    Other("文件", Color(0xFF4B5566));

    companion object {
        fun of(ext: String): FileKind = when (ext) {
            "apk" -> Apk
            "ppmusic" -> Plugin
            "mp4", "mkv", "mov", "avi", "flv", "ts", "webm", "3gp", "m4v" -> Video
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif" -> Image
            "mp3", "flac", "wav", "aac", "m4a", "ogg", "ape", "wma", "opus" -> Audio
            "zip", "rar", "7z", "tar", "gz", "xz", "bz2" -> Archive
            "pdf" -> Pdf
            "txt", "log", "json", "xml", "csv", "md", "ini", "conf", "lrc", "srt", "properties" -> Text
            else -> Other
        }
    }
}

fun Entry.badge(): String = if (ext.isNotEmpty() && ext.length <= 4) ext.uppercase() else FileKind.of(ext).label

object Format {
    fun size(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var v = bytes / 1024.0
        var i = 0
        while (v >= 1024 && i < units.lastIndex) { v /= 1024; i++ }
        return if (v >= 100) String.format(Locale.US, "%.0f %s", v, units[i])
        else String.format(Locale.US, "%.1f %s", v, units[i])
    }

    fun time(ms: Long): String {
        if (ms <= 0) return ""
        val now = Calendar.getInstance()
        val t = Calendar.getInstance().apply { timeInMillis = ms }
        val sameYear = now.get(Calendar.YEAR) == t.get(Calendar.YEAR)
        val dayDiff = now.get(Calendar.DAY_OF_YEAR) - t.get(Calendar.DAY_OF_YEAR)
        val hm = SimpleDateFormat("HH:mm", Locale.CHINA).format(Date(ms))
        return when {
            sameYear && dayDiff == 0 -> "今天 $hm"
            sameYear && dayDiff == 1 -> "昨天 $hm"
            sameYear -> SimpleDateFormat("M月d日", Locale.CHINA).format(Date(ms))
            else -> SimpleDateFormat("yyyy年M月d日", Locale.CHINA).format(Date(ms))
        }
    }

    fun meta(e: Entry): String =
        if (e.dir) "${e.count} 项 · ${time(e.mtime)}" else "${size(e.size)} · ${time(e.mtime)}"
}

/** 桌面 inspectApk 的结果。 */
data class ApkInfo(
    val path: String,
    val pkg: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
    val size: Long,
    val icon: String?,
    val installedVersion: String?,
    val sameSigner: Boolean?,
    val downgrade: Boolean,
    val member: Boolean,
    val abiOk: Boolean,
    /** 跑跑桌面自己的安装包：交给原车系统更新，[installedVersion] 是车上桌面的版本。 */
    val desktop: Boolean = false,
    /** 跑跑桌面安装包装不上的原因（桌面算好的），能装为 null。 */
    val blocked: String? = null,
) {
    val installed: Boolean get() = installedVersion != null

    companion object {
        fun parse(path: String, o: JSONObject) = ApkInfo(
            path = path,
            pkg = o.getString("pkg"),
            label = o.optString("label", o.getString("pkg")),
            versionName = o.optString("versionName"),
            versionCode = o.optLong("versionCode"),
            size = o.optLong("size"),
            icon = o.optString("icon").takeIf { it.isNotEmpty() && !o.isNull("icon") },
            installedVersion = o.optJSONObject("installed")?.optString("versionName"),
            sameSigner = if (o.isNull("sameSigner")) null else o.optBoolean("sameSigner"),
            downgrade = o.optBoolean("downgrade"),
            member = o.optBoolean("member", true),
            abiOk = o.optBoolean("abiOk", true),
            desktop = o.optBoolean("desktop"),
            blocked = o.optString("blocked").takeIf { it.isNotEmpty() },
        )
    }
}

/** 列表里 APK 右边那颗小标签。 */
data class ApkTag(val state: String, val installedVersion: String?)

/** 网页传输的一个地址；kind = hotspot|wifi|other。 */
data class WebAddr(val kind: String, val label: String, val ip: String, val url: String)
data class WebReceived(val name: String, val size: Long, val time: Long, val renamedFrom: String?, val from: String, val path: String)
data class WebActive(val name: String, val size: Long, val done: Long, val from: String)

/** 桌面 httpState() 的结果。 */
data class WebState(
    val running: Boolean,
    val startedAt: Long,
    val addresses: List<WebAddr>,
    val receivedCount: Int,
    val receivedBytes: Long,
    val received: List<WebReceived>,
    val active: List<WebActive>,
) {
    companion object {
        fun parse(json: String): WebState {
            val o = JSONObject(json)
            fun <T> arr(key: String, f: (JSONObject) -> T): List<T> =
                o.optJSONArray(key)?.let { a -> (0 until a.length()).map { f(a.getJSONObject(it)) } }.orEmpty()
            return WebState(
                o.optBoolean("running"), o.optLong("startedAt"),
                arr("addresses") { WebAddr(it.optString("kind"), it.optString("label"), it.optString("ip"), it.optString("url")) },
                o.optInt("receivedCount"), o.optLong("receivedBytes"),
                arr("received") {
                    WebReceived(it.optString("name"), it.optLong("size"), it.optLong("time"),
                        if (it.isNull("renamedFrom")) null else it.optString("renamedFrom"), it.optString("from"), it.optString("path"))
                },
                arr("active") { WebActive(it.optString("name"), it.optLong("size"), it.optLong("done"), it.optString("from")) },
            )
        }
    }
}

/**
 * 桌面交过来的一次选文件（桌面 pickRequest()）。purpose = wallpaper | apk | plugin | video（萌宠「我的视频」）；
 * 选择模式下只显示文件夹和 [exts] 里的文件。
 */
data class PickReq(val id: Long, val purpose: String, val title: String, val exts: Set<String>) {
    val wallpaper: Boolean get() = purpose == "wallpaper"
    val video: Boolean get() = purpose == "video"
    /** 点了先全屏看一眼再决定：壁纸、视频。 */
    val previews: Boolean get() = wallpaper || video

    fun accepts(e: Entry): Boolean = e.dir || e.ext in exts

    companion object {
        /** {} 表示桌面那边没有在等。 */
        fun parse(json: String): PickReq? {
            val o = JSONObject(json)
            if (!o.has("id")) return null
            val arr = o.optJSONArray("exts")
            val exts = (0 until (arr?.length() ?: 0)).map { arr!!.getString(it).lowercase() }.toSet()
            return PickReq(o.getLong("id"), o.optString("purpose"), o.optString("title", "选择文件"), exts)
        }
    }
}
