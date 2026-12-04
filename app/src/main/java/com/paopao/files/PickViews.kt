package com.paopao.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 选壁纸时的大图：左上角「关闭」「选这张」（驾驶员在左），右边是文件名和第几张。
 * 左右滑换上一张 / 下一张；MP4 静音循环播放，看得出动起来是什么样。
 */
@Composable
fun PickPreview(vm: FilesViewModel, d: Dialog.PickPreview) {
    val pager = rememberPagerState(initialPage = d.index) { d.items.size }
    val current = d.items.getOrNull(pager.currentPage) ?: return
    Column(Modifier.fillMaxSize().background(Color(0xFF07080A))) {
        Row(Modifier.fillMaxWidth().height(128.dp).padding(horizontal = 32.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            IconBtn(Icons.Rounded.Close, "关闭", { vm.dialog = null })
            Btn(if (vm.pick?.video == true) "选这段" else "选这张", { vm.dialog = null; vm.choose(listOf(current)) }, style = BtnStyle.Primary,
                height = 88.dp, icon = Icons.Rounded.Check)
            Column(Modifier.weight(1f).padding(start = 12.dp), horizontalAlignment = Alignment.End) {
                Text(current.name, color = C.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(buildString {
                    append(Format.meta(current))
                    if (d.items.size > 1) append(" · 第 ${pager.currentPage + 1} / ${d.items.size} ${if (vm.pick?.video == true) "段" else "张"}，左右滑换")
                }, color = C.TextLo, fontSize = 20.sp, maxLines = 1)
            }
        }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), beyondViewportPageCount = 0, key = { d.items[it].path }) { page ->
            val e = d.items[page]
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (FileKind.of(e.ext) == FileKind.Video) VideoPage(vm, e, playing = page == pager.currentPage)
                else ImagePage(vm, e)
            }
        }
    }
}

/** 按屏幕大小采样解码，和平常的看图一样不会被大照片撑爆内存。 */
@Composable
private fun ImagePage(vm: FilesViewModel, e: Entry) {
    var bitmap by remember(e.path) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(e.path) { mutableStateOf(false) }
    LaunchedEffect(e.path) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                vm.openFd(e.path)!!.use { BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, bounds) }
                var sample = 1
                while (bounds.outWidth / sample > 2560 || bounds.outHeight / sample > 1440) sample *= 2
                vm.openFd(e.path)!!.use {
                    BitmapFactory.decodeFileDescriptor(it.fileDescriptor, null, BitmapFactory.Options().apply { inSampleSize = sample })
                }
            }.getOrNull()
        }
        failed = bitmap == null
    }
    val b = bitmap
    when {
        b != null -> Image(b.asImageBitmap(), e.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        failed -> Text("这张图打不开", color = C.TextLo, fontSize = 24.sp)
        else -> Text("正在打开…", color = C.TextLo, fontSize = 24.sp)
    }
}

/** 只有正在看的那一页才解码播放；滑走就停、释放，不在后台白白占着解码器。 */
@Composable
private fun VideoPage(vm: FilesViewModel, e: Entry, playing: Boolean) {
    var ratio by remember(e.path) { mutableStateOf(16f / 9f) }
    var failed by remember(e.path) { mutableStateOf(false) }
    if (failed) { Text("这个视频放不了", color = C.TextLo, fontSize = 24.sp); return }
    if (!playing) { Text(e.name, color = C.TextLo, fontSize = 24.sp); return }
    var surface by remember { mutableStateOf<Surface?>(null) }
    DisposableEffect(e.path, surface) {
        val s = surface ?: return@DisposableEffect onDispose { }
        val pfd = runCatching { vm.openFd(e.path) }.getOrNull()
        val player = MediaPlayer()
        runCatching {
            player.setDataSource(pfd!!.fileDescriptor)
            player.setSurface(s)
            player.isLooping = true
            player.setVolume(0f, 0f)
            player.setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) ratio = w.toFloat() / h }
            player.setOnErrorListener { _, _, _ -> failed = true; true }
            player.setOnPreparedListener { it.start() }
            player.prepareAsync()
        }.onFailure { failed = true }
        onDispose {
            runCatching { player.release() }
            runCatching { pfd?.close() }
        }
    }
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { surface = Surface(st) }
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { surface?.release(); surface = null; return true }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                }
            }
        },
        modifier = Modifier.fillMaxSize().aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1.78f),
    )
}

@Composable
fun PluginConfirmDialog(vm: FilesViewModel, d: Dialog.PluginConfirm) {
    Scrim({ vm.dialog = null }, 1000.dp) {
        Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            PluginHeader("装这个音乐功能包？", d.entry.name)
            Text("签名功能包会装成全部应用里的一个音乐应用。装之前桌面会先核对签名，来路不明的包装不上。",
                color = C.TextMid, fontSize = 23.sp, lineHeight = 37.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Btn("安装", { vm.installPlugin(d.entry) }, Modifier.weight(1f), style = BtnStyle.Primary, height = 96.dp)
                Btn("取消", { vm.dialog = null }, Modifier.weight(1f), height = 96.dp)
            }
        }
    }
}

@Composable
fun PluginProgressDialog(d: Dialog.PluginProgress) {
    Scrim(null, 1000.dp) {
        Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            PluginHeader("正在安装功能包…", d.entry.name)
            Text("核对签名、解包，一般几秒钟", color = C.TextLo, fontSize = 22.sp)
        }
    }
}

@Composable
fun PluginResultDialog(vm: FilesViewModel, d: Dialog.PluginResult) {
    val member = d.code == "NEED_MEMBERSHIP"
    Scrim({ vm.dialog = null }, 980.dp) {
        Column(Modifier.fillMaxWidth().padding(56.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Box(Modifier.size(136.dp).clip(CircleShape).background(if (d.ok) Color(0xFF123826) else Color(0xFF3A1A17)),
                contentAlignment = Alignment.Center) {
                Icon(if (d.ok) Icons.Rounded.Check else Icons.Rounded.Close, null,
                    tint = if (d.ok) Color(0xFF6FE0A6) else C.Danger, modifier = Modifier.size(76.dp))
            }
            Text(when { d.ok -> "「${d.name}」装好了"; member -> "需要开通会员"; else -> "功能包没装上" },
                color = C.Text, fontSize = 38.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(d.text, color = C.TextMid, fontSize = 23.sp, lineHeight = 37.sp, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                when {
                    d.ok && vm.pick != null -> Btn("完成", { vm.dialog = null; vm.finishPick() }, Modifier.weight(1f),
                        style = BtnStyle.Primary, height = 96.dp)
                    d.ok -> Btn("完成", { vm.dialog = null }, Modifier.weight(1f), style = BtnStyle.Primary, height = 96.dp)
                    member -> {
                        Btn("去开通", { vm.openPaywall() }, Modifier.weight(1f), style = BtnStyle.Primary, height = 96.dp)
                        Btn("取消", { vm.dialog = null }, Modifier.weight(1f), height = 96.dp)
                    }
                    else -> Btn("关闭", { vm.dialog = null }, Modifier.weight(1f), height = 96.dp)
                }
            }
        }
    }
}

@Composable
private fun PluginHeader(title: String, sub: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFFB23A76)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.LibraryMusic, null, tint = Color.White, modifier = Modifier.size(52.dp))
        }
        Spacer(Modifier.width(28.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text(sub, color = C.TextLo, fontSize = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp))
        }
    }
}
