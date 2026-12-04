package com.paopao.files

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private val vm: FilesViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (vm.dialog != null && vm.dialog !is Dialog.Progress && vm.dialog !is Dialog.Conflicts && vm.dialog !is Dialog.PluginProgress) { vm.dialog = null; return }
                if (vm.dialog != null) return
                if (!vm.goUp()) { isEnabled = false; onBackPressedDispatcher.onBackPressed(); isEnabled = true }
            }
        })
        setContent {
            Box(Modifier.fillMaxSize().background(C.Bg)) {
                when (vm.screen) {
                    Screen.Connecting -> Center("正在连接跑跑桌面…")
                    Screen.NotInContainer -> Gate("请在跑跑桌面里使用", "跑跑文件要装进跑跑桌面，从桌面的全部应用里打开，才能看到车机上的文件。")
                    Screen.HostTooOld -> Gate("请先更新跑跑桌面", "当前跑跑桌面版本太旧，还不支持跑跑文件。更新到最新版后再打开。")
                    Screen.NoAccess -> Gate("需要打开「所有文件访问」", "跑跑桌面还没有读写车机文件的权限。打开后，下载、内部存储和 U 盘里的文件就都能看到了。",
                        action = "去打开" to vm::requestAccess)
                    Screen.Ready -> {
                        Browser(vm, ::open)
                        DialogHost(vm, ::launchWith, ::openApp)
                    }
                }
                vm.message?.let { msg ->
                    LaunchedEffect(msg) { delay(3500); if (vm.message == msg) vm.message = null }
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 200.dp).widthIn(max = 1200.dp)
                        .clip(RoundedCornerShape(28.dp)).background(Color(0xF0262B34)).padding(horizontal = 40.dp, vertical = 26.dp)) {
                        Text(msg, color = C.Text, fontSize = 24.sp)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (vm.screen == Screen.NoAccess) vm.checkAccess()
    }

    private fun open(e: Entry) {
        if (e.dir) { vm.openDir(e.path); return }
        vm.pick?.let { p ->
            when {
                !p.accepts(e) -> vm.message = "现在是在${p.title.removePrefix("选")}，这个文件用不上"
                p.previews -> {
                    val pool = (if (vm.searching) vm.hits else vm.entries).filter { !it.dir && p.accepts(it) }
                    val items = if (pool.any { it.path == e.path }) pool else listOf(e)
                    vm.dialog = Dialog.PickPreview(items, items.indexOfFirst { it.path == e.path }.coerceAtLeast(0))
                }
                e.ext == "apk" -> vm.tapApk(e)
                e.ext == "ppmusic" -> vm.tapPlugin(e)
            }
            return
        }
        if (e.ext == "ppmusic") { vm.tapPlugin(e); return }
        when (FileKind.of(e.ext)) {
            FileKind.Image -> vm.dialog = Dialog.ViewImage(e)
            FileKind.Text -> vm.dialog = Dialog.ViewText(e)
            FileKind.Apk -> vm.tapApk(e)
            else -> openWithOtherApp(e)
        }
    }

    /**
     * 视频、音乐、PDF 等只交给容器里装着的应用：容器外的系统应用读不到容器里的内容地址，
     * 交过去只会弹「找不到媒体」。一个就直接开，多个让用户挑，没有就直说。
     */
    private fun openWithOtherApp(e: Entry) {
        val intent = viewIntent(e)
        val apps = packageManager.queryIntentActivities(intent, 0)
            .filter { it.activityInfo.packageName != packageName &&
                it.activityInfo.applicationInfo.sourceDir.let { dir -> dir?.contains("/blackbox/") == true || dir?.contains("/paobox/") == true } }
            .distinctBy { it.activityInfo.packageName + "/" + it.activityInfo.name }
            .map { AppChoice(it.loadLabel(packageManager).toString(), it.activityInfo.packageName, it.activityInfo.name) }
        when (apps.size) {
            0 -> vm.message = "容器里没有能打开「${e.name}」的应用"
            1 -> launchWith(e, apps[0])
            else -> vm.dialog = Dialog.ChooseApp(e, apps)
        }
    }

    /** 装好后「打开」：交给桌面开进分区，和从全部应用点开一样。 */
    private fun openApp(pkg: String) = vm.openApp(pkg)

    fun launchWith(e: Entry, app: AppChoice) {
        vm.dialog = null
        val ok = runCatching { startActivity(viewIntent(e).setClassName(app.pkg, app.cls)) }.isSuccess
        if (!ok) vm.message = "「${app.label}」打不开这个文件"
    }

    private fun viewIntent(e: Entry) = Intent(Intent.ACTION_VIEW)
        .setDataAndType(OpenProvider.uriFor(e.path), OpenProvider.mimeOf(e.path))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
}

@Composable
private fun Center(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(text, color = C.TextLo, fontSize = 26.sp) }
}

@Composable
private fun Gate(title: String, body: String, action: Pair<String, () -> Unit>? = null) {
    Box(Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 1100.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(32.dp)) {
            Box(Modifier.size(136.dp).clip(RoundedCornerShape(40.dp)).background(C.AccentSoft), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.FolderOff, null, tint = C.AccentText, modifier = Modifier.size(72.dp))
            }
            Text(title, color = C.Text, fontSize = 44.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(body, color = C.TextMid, fontSize = 25.sp, lineHeight = 40.sp, textAlign = TextAlign.Center)
            action?.let { (label, onClick) -> Btn(label, onClick, style = BtnStyle.Primary, height = 112.dp) }
        }
    }
}
