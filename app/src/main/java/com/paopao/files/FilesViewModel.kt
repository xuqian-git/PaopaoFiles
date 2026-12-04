package com.paopao.files

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.carhome.files.IHostFileService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class Sort(val key: String, val label: String) { Time("time", "按时间"), Name("name", "按名称"), Size("size", "按大小") }

sealed interface Screen {
    data object Connecting : Screen
    data object NotInContainer : Screen
    data object HostTooOld : Screen
    data object NoAccess : Screen
    data object Ready : Screen
}

sealed interface Dialog {
    data class Rename(val entry: Entry) : Dialog
    data object NewFolder : Dialog
    data class Delete(val entries: List<Entry>) : Dialog
    data class Pick(val move: Boolean, val entries: List<Entry>) : Dialog
    /** 同名冲突逐个问；decisions 是已经答过的。 */
    data class Conflicts(
        val move: Boolean, val srcs: List<String>, val dstDir: String, val dstLabel: String,
        val queue: List<Conflict>, val index: Int, val decisions: Map<String, String>,
    ) : Dialog
    data class Progress(val title: String, val done: Long, val total: Long, val current: String, val task: Long) : Dialog
    data class ViewImage(val entry: Entry) : Dialog
    data class ViewText(val entry: Entry) : Dialog
    data class ChooseApp(val entry: Entry, val apps: List<AppChoice>) : Dialog
    /** 正在读安装包信息。 */
    data class ApkChecking(val entry: Entry) : Dialog
    data class ApkMember(val info: ApkInfo) : Dialog
    /** 已装过：覆盖或降级先问。 */
    data class ApkReplace(val info: ApkInfo) : Dialog
    /** 跑跑桌面自己的安装包：问一声再交给原车系统安装器。 */
    data class DesktopUpdate(val info: ApkInfo) : Dialog
    /** stage = check|copy|install。 */
    data class ApkProgress(val info: ApkInfo, val stage: String, val copied: Long, val total: Long, val task: Long) : Dialog
    data class ApkResult(val label: String, val info: ApkInfo?, val ok: Boolean, val pkg: String?,
                         val code: String?, val text: String) : Dialog
    /** 选壁纸时先看大图：[items] 是当前文件夹里能选的图片 / 视频，左右滑换。 */
    data class PickPreview(val items: List<Entry>, val index: Int) : Dialog
    /** 签名功能包（.ppmusic）：确认 → 安装中 → 结果。 */
    data class PluginConfirm(val entry: Entry) : Dialog
    data class PluginProgress(val entry: Entry) : Dialog
    data class PluginResult(val entry: Entry, val ok: Boolean, val name: String, val code: String?, val text: String) : Dialog
}

data class AppChoice(val label: String, val pkg: String, val cls: String)

class FilesViewModel(app: Application) : AndroidViewModel(app) {

    private val bridge = HostBridge(app)
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)
    private var service: IHostFileService? = null

    var screen by mutableStateOf<Screen>(Screen.Connecting); private set
    var volumes by mutableStateOf<List<Volume>>(emptyList()); private set
    var volume by mutableStateOf<Volume?>(null); private set
    var path by mutableStateOf<String?>(null); private set
    val entries = mutableStateListOf<Entry>()
    var total by mutableStateOf(0); private set
    var loading by mutableStateOf(false); private set
    var listError by mutableStateOf<String?>(null); private set
    /** 每次整页重读加一；列表据此回到顶部，新建的文件夹、刚复制进来的文件不会被挤到视野外。 */
    var listEpoch by mutableStateOf(0); private set

    var sort by mutableStateOf(Sort.entries.firstOrNull { it.key == prefs.getString("sort", null) } ?: Sort.Time); private set
    var grid by mutableStateOf(prefs.getBoolean("grid", false)); private set

    var selecting by mutableStateOf(false); private set
    val selected = mutableStateListOf<String>()

    var searching by mutableStateOf(false); private set
    var query by mutableStateOf(""); private set
    var searchAll by mutableStateOf(false); private set
    val hits = mutableStateListOf<Entry>()
    var searchBusy by mutableStateOf(false); private set
    private var searchTask = 0L
    private var searchJob: Job? = null

    var dialog by mutableStateOf<Dialog?>(null)
    /** 路径 → 列表里 APK 的标签（装没装过、新旧）。 */
    val apkTags = androidx.compose.runtime.mutableStateMapOf<String, ApkTag>()
    /** 「放到后台」后仍在装的那个任务。 */
    private var installTask = 0L
    var message by mutableStateOf<String?>(null)

    /** 正在看「网页传输」那一页（而不是某个位置的文件）。 */
    var web by mutableStateOf(false); private set
    var webState by mutableStateOf<WebState?>(null); private set
    /** 二维码用的那个地址（ip）；没选过就用第一个，热点优先。 */
    var webPick by mutableStateOf<String?>(null)
    var webBusy by mutableStateOf(false); private set

    private val httpWatcher = HostCallback { type, raw ->
        if (type == "http.state") viewModelScope.launch { applyWeb(raw) }
    }

    private fun applyWeb(raw: String) {
        val st = runCatching { WebState.parse(raw) }.getOrNull() ?: return
        val before = webState
        webState = st
        // 收完一个文件，正好在看「下载」就顺手刷新，新文件马上能看到。
        if (before != null && st.receivedCount > before.receivedCount && !web && volume?.kind == "download" && !searching) reload()
    }

    private val volumeWatcher = HostCallback { type, raw ->
        if (type == "volumes") viewModelScope.launch { applyVolumes(Volume.parse(raw)) }
    }

    /** 桌面的接口版本；2 起才有选文件和装功能包。 */
    var hostApi by mutableStateOf(0); private set

    /** 桌面交过来正在选的东西；null = 平常浏览。 */
    var pick by mutableStateOf<PickReq?>(null); private set
    /** 进选择模式前在看哪里，选完放回去。 */
    private var browseBefore: Pair<Volume?, String?>? = null
    /** 这一页从桌面实际拿到了几条（选择模式会筛掉一部分，续页要按原始条数算）。 */
    private var rawLoaded = 0

    private val pickWatcher = HostCallback { type, raw ->
        if (type == "pick.request") viewModelScope.launch { applyPick(raw) }
    }

    init { connect() }

    fun connect() {
        viewModelScope.launch {
            screen = Screen.Connecting
            val status = withContext(Dispatchers.IO) { bridge.connect() }
            when (status) {
                HostBridge.Status.NotInContainer -> screen = Screen.NotInContainer
                HostBridge.Status.HostTooOld -> screen = Screen.HostTooOld
                is HostBridge.Status.Ready -> {
                    service = status.service
                    bridge.linkToDeath { viewModelScope.launch { delay(1500); connect() } }
                    runCatching { status.service.watchVolumes(volumeWatcher) }
                    runCatching { status.service.watchHttp(httpWatcher) }
                    runCatching { applyWeb(status.service.httpState()) }
                    hostApi = runCatching { status.service.apiVersion() }.getOrDefault(1)
                    if (hostApi >= 2) {
                        runCatching { status.service.watchPick(pickWatcher) }
                        runCatching { status.service.pickRequest() }.getOrNull()?.let { applyPick(it) }
                    }
                    checkAccess()
                }
            }
        }
    }

    /** 回到前台、或者刚从授权页回来时再问一次。 */
    fun checkAccess() {
        val s = service ?: return
        viewModelScope.launch {
            val granted = io { JSONObject(s.storageAccess()).optBoolean("granted") } ?: false
            if (!granted) { screen = Screen.NoAccess; return@launch }
            val wasReady = screen == Screen.Ready
            screen = Screen.Ready
            if (!wasReady) {
                refreshVolumes()
                when {
                    pick != null -> openPickStart()
                    volume == null -> volumes.firstOrNull()?.let { openVolume(it) }
                    else -> reload()
                }
            }
        }
    }

    fun requestAccess() {
        val s = service ?: return
        viewModelScope.launch {
            val opened = io { s.requestStorageAccess() } ?: false
            if (!opened) { message = "这台车机找不到授权页，请到系统设置 → 应用 → 跑跑桌面 → 所有文件访问权限里打开"; return@launch }
            repeat(240) {
                delay(500)
                if (io { JSONObject(s.storageAccess()).optBoolean("granted") } == true) { checkAccess(); return@launch }
            }
        }
    }

    private suspend fun refreshVolumes() {
        val s = service ?: return
        io { Volume.parse(s.volumes().orThrow()) }?.let { applyVolumes(it) }
    }

    private fun applyVolumes(list: List<Volume>) {
        volumes = list
        val current = volume ?: return
        val still = list.firstOrNull { it.id == current.id }
        if (still == null) {
            message = "${current.label} 已拔出"
            list.firstOrNull()?.let { openVolume(it) }
        } else volume = still
    }

    fun openVolume(v: Volume) {
        web = false
        exitSearch()
        clearSelection()
        volume = v
        path = v.path
        reload()
    }

    fun openDir(p: String) {
        clearSelection()
        path = p
        reload()
    }

    /** 到了这个位置的根就不再往上。 */
    fun canGoUp(): Boolean = path != null && volume != null && path != volume?.path

    fun goUp(): Boolean {
        if (web) { web = false; return true }
        if (searching) { exitSearch(); return true }
        if (selecting) { clearSelection(); return true }
        // 选择模式退到头就是「取消」，回桌面原来那一页，而不是把跑跑文件退到后台。
        if (!canGoUp() && pick != null) { cancelPick(); return true }
        if (!canGoUp()) return false
        openDir(path!!.substringBeforeLast('/'))
        return true
    }

    /** 标题下那行「内部存储 › Download › 车载音乐」。 */
    fun crumbs(): String {
        val v = volume ?: return ""
        val p = path ?: return v.label
        val base = if (v.kind == "download") "内部存储 › Download" else v.label
        val rel = p.removePrefix(v.path).trim('/')
        return if (rel.isEmpty()) base else base + " › " + rel.replace("/", " › ")
    }

    fun title(): String {
        val v = volume ?: return "跑跑文件"
        val p = path ?: return v.label
        return if (p == v.path) v.label else p.substringAfterLast('/')
    }

    fun reload() {
        val s = service ?: return
        val p = path ?: return
        viewModelScope.launch {
            loading = true
            listError = null
            val result = runCatching {
                withContext(Dispatchers.IO) { JSONObject(s.list(p, sort.key, sort == Sort.Time || sort == Sort.Size, 0, PAGE).orThrow()) }
            }
            result.onSuccess {
                entries.clear()
                val items = Entry.parseArray(it.getJSONArray("items"))
                rawLoaded = items.size
                entries.addAll(visible(items))
                total = it.getInt("total")
                listEpoch++
                loadApkTags()
            }.onFailure {
                entries.clear()
                total = 0
                listError = it.message ?: "读不了这个文件夹"
                // U 盘可能刚被拔掉而没收到通知：重新问一次卷列表，拔了就自动回到下载。
                if (volume?.kind == "usb") refreshVolumes()
            }
            loading = false
        }
    }

    /** 滚到底时接着拿下一页，一页 200 条。 */
    fun loadMore() {
        val s = service ?: return
        val p = path ?: return
        if (loading || rawLoaded >= total) return
        viewModelScope.launch {
            loading = true
            io { JSONObject(s.list(p, sort.key, sort == Sort.Time || sort == Sort.Size, rawLoaded, PAGE).orThrow()) }
                ?.takeIf { it.getString("path") == path }
                ?.let {
                    val items = Entry.parseArray(it.getJSONArray("items"))
                    rawLoaded += items.size
                    entries.addAll(visible(items))
                    loadApkTags()
                }
            loading = false
        }
    }

    fun cycleSort() {
        sort = Sort.entries[(sort.ordinal + 1) % Sort.entries.size]
        prefs.edit().putString("sort", sort.key).apply()
        reload()
    }

    fun toggleGrid() {
        grid = !grid
        prefs.edit().putBoolean("grid", grid).apply()
    }

    // ---- 多选 ----
    fun startSelecting(first: Entry? = null) {
        selecting = true
        selected.clear()
        first?.let { selected.add(it.path) }
    }

    fun toggle(e: Entry) {
        if (!selected.remove(e.path)) selected.add(e.path)
    }

    fun selectAll() {
        val all = (if (searching) hits else entries).map { it.path }
        if (selected.size == all.size) selected.clear() else { selected.clear(); selected.addAll(all) }
    }

    fun clearSelection() {
        selecting = false
        selected.clear()
    }

    fun selectedEntries(): List<Entry> {
        val pool = (if (searching) hits else entries).associateBy { it.path }
        return selected.mapNotNull { pool[it] }
    }

    // ---- 搜索 ----
    fun startSearch() {
        clearSelection()
        searching = true
        query = ""
        hits.clear()
    }

    fun exitSearch() {
        if (!searching) return
        cancelSearch()
        searching = false
        query = ""
        hits.clear()
    }

    fun setSearchScope(all: Boolean) {
        searchAll = all
        updateQuery(query)
    }

    fun updateQuery(q: String) {
        query = q
        cancelSearch()
        hits.clear()
        if (q.isBlank()) return
        val s = service ?: return
        searchJob = viewModelScope.launch {
            delay(300)
            val roots = if (searchAll) volumes.filter { it.kind != "download" }.map { it.path }
                else listOfNotNull(path ?: volume?.path)
            searchBusy = true
            val cb = HostCallback { type, raw ->
                val json = JSONObject(raw)
                viewModelScope.launch {
                    if (json.optLong("task") != searchTask) return@launch
                    when (type) {
                        "search.hits" -> hits.addAll(visible(Entry.parseArray(json.getJSONArray("items"))))
                        "search.done" -> searchBusy = false
                    }
                }
            }
            searchTask = io { s.search(JSONArray(roots).toString(), q, cb) } ?: 0L
        }
    }

    private fun cancelSearch() {
        searchJob?.cancel()
        val task = searchTask
        if (task != 0L) service?.let { s -> viewModelScope.launch { io { s.cancel(task) } } }
        searchTask = 0L
        searchBusy = false
    }

    /** 搜索结果「所在位置」：跳到它的上一级。 */
    fun reveal(e: Entry) {
        val parent = e.path.substringBeforeLast('/')
        val v = volumes.filter { it.kind != "download" }.firstOrNull { parent == it.path || parent.startsWith(it.path + "/") }
            ?: return
        exitSearch()
        val dl = volumes.firstOrNull { it.kind == "download" }
        volume = if (dl != null && (parent == dl.path || parent.startsWith(dl.path + "/"))) dl else v
        openDir(parent)
    }

    fun locationOf(e: Entry): String {
        val parent = e.path.substringBeforeLast('/')
        val v = volumes.filter { it.kind != "download" }.firstOrNull { parent == it.path || parent.startsWith(it.path + "/") }
            ?: return parent
        val rel = parent.removePrefix(v.path).trim('/')
        return if (rel.isEmpty()) v.label else v.label + " › " + rel.replace("/", " › ")
    }

    // ---- 改名 / 新建 / 删除 ----
    fun rename(e: Entry, name: String, onError: (String) -> Unit) {
        val s = service ?: return
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { s.rename(e.path, name).orThrow() } }
                .onSuccess { dialog = null; clearSelection(); refreshAfterChange() }
                .onFailure { onError(it.message ?: "改名失败") }
        }
    }

    fun mkdir(name: String, onError: (String) -> Unit) {
        val s = service ?: return
        val p = path ?: return
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { s.mkdir(p, name).orThrow() } }
                .onSuccess { dialog = null; reload() }
                .onFailure { onError(it.message ?: "新建失败") }
        }
    }

    fun delete(list: List<Entry>) {
        val s = service ?: return
        dialog = Dialog.Progress("正在删除", 0, 0, "", 0)
        val cb = HostCallback { type, raw ->
            val json = JSONObject(raw)
            if (type == "delete.done") viewModelScope.launch {
                dialog = null
                clearSelection()
                val failed = json.optJSONArray("failed")
                message = if (failed == null || failed.length() == 0) "已删除 ${list.size} 项"
                    else "有 ${failed.length()} 项没删掉：${failed.optString(0)}"
                refreshAfterChange()
            }
        }
        viewModelScope.launch { io { s.delete(JSONArray(list.map { it.path }).toString(), cb) } }
    }

    // ---- 复制 / 移动 ----
    /** 选好目标文件夹后：先查同名，有就逐个问，没有直接开始。 */
    fun startTransfer(move: Boolean, list: List<Entry>, dstDir: String, dstLabel: String) {
        val s = service ?: return
        val srcs = list.map { it.path }
        viewModelScope.launch {
            val conflicts = runCatching {
                withContext(Dispatchers.IO) { Conflict.parse(s.findConflicts(JSONArray(srcs).toString(), dstDir).orThrow()) }
            }.getOrElse { message = it.message; return@launch }
            if (conflicts.isEmpty()) runTransfer(move, srcs, dstDir, emptyMap())
            else dialog = Dialog.Conflicts(move, srcs, dstDir, dstLabel, conflicts, 0, emptyMap())
        }
    }

    fun answerConflict(d: Dialog.Conflicts, choice: String, applyToRest: Boolean) {
        val decided = d.decisions.toMutableMap()
        val rest = if (applyToRest) d.queue.drop(d.index) else listOf(d.queue[d.index])
        rest.forEach { decided[it.name] = choice }
        val next = d.index + rest.size
        if (next < d.queue.size) dialog = d.copy(index = next, decisions = decided)
        else runTransfer(d.move, d.srcs, d.dstDir, decided)
    }

    private fun runTransfer(move: Boolean, srcs: List<String>, dstDir: String, decisions: Map<String, String>) {
        val s = service ?: return
        val title = if (move) "正在移动" else "正在复制"
        dialog = Dialog.Progress(title, 0, 0, "", 0)
        var task = 0L
        val cb = HostCallback { type, raw ->
            val json = JSONObject(raw)
            viewModelScope.launch {
                when (type) {
                    "transfer.progress" -> (dialog as? Dialog.Progress)?.let {
                        dialog = it.copy(done = json.optLong("done"), total = json.optLong("total"),
                            current = json.optString("current"), task = json.optLong("task"))
                    }
                    "transfer.done" -> {
                        dialog = null
                        clearSelection()
                        val failed = json.optJSONArray("failed")
                        val error = json.optString("error").takeIf { it.isNotEmpty() && it != "null" }
                        message = when {
                            json.optBoolean("cancelled") -> "已取消，做完的部分保留"
                            error != null -> error
                            failed != null && failed.length() > 0 -> "有 ${failed.length()} 项没成功：${failed.optString(0)}"
                            else -> if (move) "已移动" else "已复制"
                        }
                        refreshAfterChange()
                    }
                }
            }
        }
        viewModelScope.launch {
            task = io { s.transfer(if (move) "move" else "copy", JSONArray(srcs).toString(), dstDir,
                JSONObject(decisions).toString(), cb) } ?: 0L
            (dialog as? Dialog.Progress)?.let { if (it.task == 0L) dialog = it.copy(task = task) }
        }
    }

    fun cancelTask(task: Long) {
        val s = service ?: return
        viewModelScope.launch { io { s.cancel(task) } }
    }

    /** 目标文件夹选择器用：只列文件夹。 */
    suspend fun listDirs(p: String): List<Entry> {
        val s = service ?: return emptyList()
        return io { Entry.parseArray(JSONObject(s.list(p, "name", false, 0, 500).orThrow()).getJSONArray("items")).filter { it.dir } }
            ?: emptyList()
    }

    suspend fun mkdirIn(parent: String, name: String): Result<String> {
        val s = service ?: return Result.failure(IllegalStateException("未连接"))
        return runCatching { withContext(Dispatchers.IO) { JSONObject(s.mkdir(parent, name).orThrow()).getString("path") } }
    }

    fun eject(v: Volume) {
        val s = service ?: return
        viewModelScope.launch {
            val r = io { s.eject(v.id) }
            if (r == "settings") message = "在系统存储设置里点「弹出」后再拔 U 盘"
        }
    }

    fun openFd(path: String) = service?.openFd(path, "r")

    // ---- APK ----
    private fun loadApkTags() {
        val s = service ?: return
        val want = (entries + hits).filter { !it.dir && it.ext == "apk" && it.path !in apkTags }.map { it.path }.distinct()
        if (want.isEmpty()) return
        viewModelScope.launch {
            val o = io { JSONObject(s.apkStates(JSONArray(want.take(200)).toString()).orThrow()) } ?: return@launch
            o.keys().forEach { k ->
                val t = o.getJSONObject(k)
                apkTags[k] = ApkTag(t.getString("state"), t.optString("installedVersion").takeIf { it.isNotEmpty() })
            }
        }
    }

    /** 点了一个 APK：先读清楚，再按情况去开通 / 问覆盖 / 直接装 / 报装不了。 */
    fun tapApk(e: Entry) {
        val s = service ?: return
        dialog = Dialog.ApkChecking(e)
        viewModelScope.launch {
            val raw = io { s.inspectApk(e.path) }
            if (dialog !is Dialog.ApkChecking) return@launch
            if (raw == null) { dialog = null; return@launch }
            val o = JSONObject(raw)
            if (o.has("error")) {
                dialog = Dialog.ApkResult(e.name, null, false, null, o.optString("code"), o.getString("error"))
                return@launch
            }
            val info = ApkInfo.parse(e.path, o)
            dialog = when {
                info.desktop -> Dialog.DesktopUpdate(info)
                !info.member -> Dialog.ApkMember(info)
                !info.abiOk -> Dialog.ApkResult(info.label, info, false, null, "INSTALL_FAILED_NO_MATCHING_ABIS",
                    "这个安装包和车机的处理器架构不匹配，换一个车机版的安装包试试。")
                info.installed && info.sameSigner == false -> incompatible(info)
                info.installed -> Dialog.ApkReplace(info)
                else -> { install(info, allowDowngrade = false, uninstallFirst = false); dialog }
            }
        }
    }

    private fun incompatible(info: ApkInfo) = Dialog.ApkResult(info.label, info, false, null,
        "INSTALL_FAILED_UPDATE_INCOMPATIBLE",
        "这个安装包和跑跑里已装的版本来源不同，\n不能直接覆盖。先卸载旧版再装就行，\n但旧版的登录和数据会清掉。")

    fun openPaywall() {
        val s = service ?: return
        dialog = null
        viewModelScope.launch { io { s.openPaywall() } }
    }

    fun install(info: ApkInfo, allowDowngrade: Boolean, uninstallFirst: Boolean) {
        val s = service ?: return
        dialog = Dialog.ApkProgress(info, "check", 0, info.size, 0)
        val cb = HostCallback { type, raw ->
            val json = JSONObject(raw)
            viewModelScope.launch {
                val task = json.optLong("task")
                when (type) {
                    "install.stage" -> (dialog as? Dialog.ApkProgress)?.takeIf { it.task == 0L || it.task == task }?.let {
                        dialog = it.copy(stage = json.getString("stage"), task = task,
                            copied = if (json.getString("stage") == "copy") json.optLong("copied") else it.copied,
                            total = json.optLong("total").takeIf { t -> t > 0 } ?: it.total)
                    }
                    "install.done" -> {
                        val ok = json.optBoolean("ok")
                        val shown = (dialog as? Dialog.ApkProgress)?.let { it.task == 0L || it.task == task } == true
                        installTask = 0L
                        // 同包名的其它安装包标签也跟着变（已装旧版 → 已安装），整页重取。
                        apkTags.clear()
                        loadApkTags()
                        val code = json.optString("code").takeIf { it.isNotEmpty() }
                        if (code == "SYSTEM_INSTALLER") {
                            // 系统安装器已经盖上来了，装没装上它自己说；这边收起来就好。
                            if (shown || dialog == null) dialog = null
                            message = json.optString("message").ifEmpty { "已交给车机系统安装" }
                            return@launch
                        }
                        val result = when {
                            code == "NEED_MEMBERSHIP" -> Dialog.ApkMember(info)
                            code == "INSTALL_FAILED_UPDATE_INCOMPATIBLE" -> incompatible(info)
                            else -> Dialog.ApkResult(json.optString("label").ifEmpty { info.label }, info, ok,
                                json.optString("pkg").takeIf { it.isNotEmpty() }, code,
                                if (ok) "已经加到全部应用里，\n可以直接打开，或者拖进分屏" else json.optString("message", "安装失败"))
                        }
                        when {
                            shown -> dialog = result
                            ok -> message = "「${info.label}」装好了，已加到全部应用"
                            dialog == null -> dialog = result
                            else -> message = "「${info.label}」没装上"
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            val opts = JSONObject().put("allowDowngrade", allowDowngrade).put("uninstallFirst", uninstallFirst)
            val task = io { s.installApk(info.path, opts.toString(), cb) } ?: 0L
            installTask = task
            (dialog as? Dialog.ApkProgress)?.let { if (it.task == 0L) dialog = it.copy(task = task) }
        }
    }

    fun openApp(pkg: String) {
        val s = service ?: return
        viewModelScope.launch {
            if (io { s.openApp(pkg) } != true) message = "打不开，请到全部应用里找它"
        }
    }

    /** 「放到后台，装好告诉我」。 */
    fun backgroundInstall() {
        if (dialog is Dialog.ApkProgress) dialog = null
    }

    private fun refreshAfterChange() {
        viewModelScope.launch { refreshVolumes() }
        if (searching) updateQuery(query) else reload()
    }

    private suspend fun <T> io(block: () -> T): T? = withContext(Dispatchers.IO) {
        runCatching(block).onFailure { if (it is SecurityException || it is android.os.DeadObjectException) message = "跑跑桌面连接断开，正在重连" }.getOrNull()
    }

    // ---- 网页传输 ----
    fun openWeb() {
        exitSearch()
        clearSelection()
        web = true
        val s = service ?: return
        viewModelScope.launch { io { s.httpState() }?.let { applyWeb(it) } }
    }

    fun startWeb() {
        val s = service ?: return
        viewModelScope.launch {
            webBusy = true
            val raw = io { s.httpStart() }
            webBusy = false
            raw ?: return@launch
            applyWeb(raw)
            runCatching { JSONObject(raw).optString("error").takeIf { it.isNotEmpty() } }.getOrNull()?.let { message = it }
        }
    }

    fun stopWeb() {
        val s = service ?: return
        viewModelScope.launch { io { s.httpStop() }?.let { applyWeb(it) } }
    }

    fun openDownload() {
        volumes.firstOrNull { it.kind == "download" }?.let { openVolume(it) }
    }

    // ---- 选择模式（桌面把选文件交过来）----

    /** 选择模式只露文件夹和要的那几种文件；平常全露。 */
    private fun visible(items: List<Entry>): List<Entry> = pick?.let { p -> items.filter(p::accepts) } ?: items

    private fun applyPick(raw: String) {
        val req = runCatching { PickReq.parse(raw) }.getOrNull()
        val current = pick
        when {
            req == null && current != null -> leavePick()
            req != null && req.id != current?.id -> enterPick(req)
        }
    }

    private fun enterPick(req: PickReq) {
        if (pick == null) browseBefore = volume to path
        pick = req
        dialog = null
        web = false
        exitSearch()
        clearSelection()
        if (screen == Screen.Ready) openPickStart()
    }

    /** 每种用途记着上次在哪个文件夹选的；第一次、或者那个文件夹没了，就从「下载」开始。 */
    private fun openPickStart() {
        val req = pick ?: return
        val s = service ?: return
        val remembered = prefs.getString("pick.dir.${req.purpose}", null)
        viewModelScope.launch {
            val ok = remembered != null && io { JSONObject(s.stat(remembered)).let { !it.has("error") && it.optBoolean("dir") } } == true
            val owner = remembered?.let { r ->
                volumes.firstOrNull { it.kind == "download" && (r == it.path || r.startsWith(it.path + "/")) }
                    ?: volumes.filter { it.kind != "download" }.firstOrNull { r == it.path || r.startsWith(it.path + "/") }
            }
            if (ok && owner != null) { volume = owner; openDir(remembered!!) }
            else openDownload()
        }
    }

    private fun leavePick() {
        pick = null
        dialog = null
        exitSearch()
        clearSelection()
        val (v, p) = browseBefore ?: (null to null)
        browseBefore = null
        if (v != null && p != null && volumes.any { it.id == v.id }) { volume = v; openDir(p) }
        else if (screen == Screen.Ready) reload()
    }

    private fun sendPick(result: JSONObject) {
        val req = pick ?: return
        val s = service ?: return
        path?.let { prefs.edit().putString("pick.dir.${req.purpose}", it).apply() }
        leavePick()
        viewModelScope.launch { io { s.pickDone(req.id, result.toString()) } }
    }

    /** 平常什么都能多选；选择模式只有选壁纸能多选，而且只勾文件。 */
    fun canMultiSelect(e: Entry): Boolean = pick?.let { it.wallpaper && !e.dir } ?: true

    fun cancelPick() = sendPick(JSONObject().put("cancelled", true))

    /** APK / 功能包已经在这边装好了：告诉桌面收回去。 */
    fun finishPick() = sendPick(JSONObject().put("done", true))

    fun choose(list: List<Entry>) {
        if (list.isEmpty()) return
        sendPick(JSONObject().put("paths", JSONArray(list.map { it.path })))
    }

    /** 「导入这个文件夹」：这一层里能选的文件全部（不进子文件夹），按文件名排。 */
    fun importFolder() {
        val s = service ?: return
        val p = path ?: return
        val req = pick ?: return
        viewModelScope.launch {
            val all = io { Entry.parseArray(JSONObject(s.list(p, "name", false, 0, 1000).orThrow()).getJSONArray("items")) }
                ?: return@launch
            val files = all.filter { !it.dir && req.accepts(it) }
            if (files.isEmpty()) { message = "这个文件夹里没有能用的文件"; return@launch }
            choose(files)
        }
    }

    // ---- 签名功能包 ----
    fun tapPlugin(e: Entry) {
        if (hostApi < 2) { message = "要先把跑跑桌面更新到最新版，才能在这里装功能包"; return }
        dialog = Dialog.PluginConfirm(e)
    }

    fun installPlugin(e: Entry) {
        val s = service ?: return
        dialog = Dialog.PluginProgress(e)
        val cb = HostCallback { type, raw ->
            if (type != "plugin.done") return@HostCallback
            val json = JSONObject(raw)
            viewModelScope.launch {
                val ok = json.optBoolean("ok")
                val code = json.optString("code").takeIf { it.isNotEmpty() }
                val name = json.optString("name").ifEmpty { e.name.substringBeforeLast('.') }
                dialog = Dialog.PluginResult(e, ok, name, code,
                    when {
                        ok -> "已经加到全部应用里，可以直接打开"
                        code == "NEED_MEMBERSHIP" -> "装功能包需要会员。开通后回到这里，再点一次这个文件就能装。"
                        else -> json.optString("message").ifEmpty { "这个功能包装不上" }
                    })
            }
        }
        viewModelScope.launch { if (io { s.installPlugin(e.path, cb) } == null) dialog = null }
    }

    override fun onCleared() {
        runCatching { service?.unwatchPick(pickWatcher) }
        runCatching { service?.unwatchHttp(httpWatcher) }
        runCatching { service?.unwatchVolumes(volumeWatcher) }
    }

    companion object { const val PAGE = 200 }
}
