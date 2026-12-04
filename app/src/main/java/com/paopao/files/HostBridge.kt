package com.paopao.files

import android.content.Context
import android.net.Uri
import android.os.IBinder
import android.util.Log
import com.carhome.files.IHostFileCallback
import com.carhome.files.IHostFileService
import org.json.JSONObject

/**
 * 找到外面那个跑跑桌面并拿到它的文件接口。
 * 容器里的 APK 装在「<桌面数据目录>/blackbox/…」下面，桌面包名就是 blackbox 前面那一段；
 * 各条线、Debug/正式版包名都不一样，所以不写死，认不出来再挨个试已知包名。
 */
class HostBridge(private val context: Context) {

    sealed interface Status {
        data object NotInContainer : Status
        data object HostTooOld : Status
        data class Ready(val service: IHostFileService) : Status
    }

    @Volatile private var cached: IHostFileService? = null

    fun connect(): Status {
        cached?.takeIf { it.asBinder().isBinderAlive }?.let { return Status.Ready(it) }
        val inContainer = hostFromPaths() != null
        val candidates = listOfNotNull(hostFromPaths()) + KNOWN_HOSTS
        for (host in candidates.distinct()) {
            val binder = runCatching {
                context.contentResolver.call(Uri.parse("content://$host.hostfiles"), "binder", null, null)
                    ?.getBinder("binder")
            }.onFailure { if (BuildConfig.DEBUG) Log.d(TAG, "host $host: $it") }.getOrNull() ?: continue
            val service = IHostFileService.Stub.asInterface(binder)
            if (runCatching { service.apiVersion() }.getOrDefault(0) < MIN_API) return Status.HostTooOld
            cached = service
            return Status.Ready(service)
        }
        return if (inContainer) Status.HostTooOld else Status.NotInContainer
    }

    fun linkToDeath(onDeath: () -> Unit) {
        val binder: IBinder = cached?.asBinder() ?: return
        runCatching { binder.linkToDeath({ cached = null; onDeath() }, 0) }
    }

    private fun hostFromPaths(): String? {
        val info = context.applicationInfo
        return listOf(info.sourceDir, info.dataDir, info.nativeLibraryDir)
            .firstNotNullOfOrNull { path ->
                // 主线容器的目录叫 blackbox，通用版的 PaoBox 叫 paobox：<桌面数据目录>/<容器目录>/data/app/...
                ContainerDirs.firstNotNullOfOrNull { dir ->
                    path?.substringBefore("/$dir/", "")?.takeIf { it.isNotEmpty() }?.substringAfterLast('/')
                }
            }
            ?.takeIf { it != context.packageName }
    }

    companion object {
        private const val TAG = "PaopaoFiles"
        const val MIN_API = 1
        private val KNOWN_HOSTS = listOf(
            "com.paopao.launch", "com.paopao.launch.debug", "com.android.camera2", "com.paopao.lpyouthlaunch",
            "com.leapmotor.paopao", "com.paopao.car", "com.paopao.car.debug",
        )
        private val ContainerDirs = listOf("blackbox", "paobox")
    }
}

/** 桌面推来的事件（oneway，桌面不等我们）。volumes 事件内容是数组，其余都是对象。 */
class HostCallback(private val handler: (String, String) -> Unit) : IHostFileCallback.Stub() {
    override fun onEvent(type: String, json: String) {
        runCatching { handler(type, json) }
    }
}

/** 桌面返回 {"error":...} 时抛给调用方，界面统一拿 message 显示。 */
fun String.orThrow(): String {
    if (startsWith("{")) {
        val o = JSONObject(this)
        if (o.has("error") && !o.isNull("error")) throw IllegalStateException(o.getString("error"))
    }
    return this
}
