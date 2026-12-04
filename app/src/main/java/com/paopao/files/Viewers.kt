package com.paopao.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

@Composable
private fun ViewerFrame(vm: FilesViewModel, e: Entry, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().background(Color(0xFF07080A))) {
        Row(Modifier.fillMaxWidth().height(128.dp).padding(horizontal = 32.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.Rounded.Close, "关闭", { vm.dialog = null })
            Column(Modifier.weight(1f).padding(start = 24.dp), horizontalAlignment = Alignment.End) {
                Text(e.name, color = C.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(Format.meta(e), color = C.TextLo, fontSize = 20.sp)
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { content() }
    }
}

/** 图片按屏幕大小采样解码，几十 MB 的照片也不会把内存撑爆。 */
@Composable
fun ImageViewer(vm: FilesViewModel, e: Entry) {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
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
    ViewerFrame(vm, e) {
        val b = bitmap
        when {
            b != null -> Image(b.asImageBitmap(), e.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            failed -> Text("这张图打不开", color = C.TextLo, fontSize = 24.sp)
            else -> Text("正在打开…", color = C.TextLo, fontSize = 24.sp)
        }
    }
}

/** 文本最多读前 512 KB；不是 UTF-8 就按 GBK 读（车机上常见的歌词、说明文件）。 */
@Composable
fun TextViewer(vm: FilesViewModel, e: Entry) {
    var text by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(e.path) {
        text = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = vm.openFd(e.path)!!.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).use { it.readNBytesCompat(512 * 1024) }
                }
                val utf8 = runCatching {
                    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes)).toString()
                }.getOrNull()
                (utf8 ?: String(bytes, Charset.forName("GBK"))) +
                    if (e.size > bytes.size) "\n\n…… 文件太长，只显示前 512 KB" else ""
            }.getOrElse { "这个文件打不开：${it.message}" }
        }
    }
    ViewerFrame(vm, e) {
        Text(text ?: "正在打开…", color = C.Text, fontSize = 24.sp, lineHeight = 38.sp, fontFamily = FontFamily.Monospace,
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 48.dp, vertical = 24.dp))
    }
}

private fun FileInputStream.readNBytesCompat(limit: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (out.size() < limit) {
        val n = read(buf, 0, minOf(buf.size, limit - out.size()))
        if (n < 0) break
        out.write(buf, 0, n)
    }
    return out.toByteArray()
}
