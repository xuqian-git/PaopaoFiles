package com.paopao.files

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.delay

/** 侧栏那一项的副标题。 */
fun webStatusText(st: WebState?): String = when {
    st == null || !st.running -> "未开启"
    st.active.isNotEmpty() -> "正在接收 ${st.active.size} 个"
    else -> "运行中"
}

/** 宽：右边整块；窄：顶上带返回键的单栏。 */
@Composable
fun WebPane(vm: FilesViewModel, wide: Boolean, onOpen: (Entry) -> Unit, modifier: Modifier) {
    val st = vm.webState
    Column(modifier) {
        if (!wide) {
            Column {
                Row(Modifier.fillMaxWidth().height(128.dp).padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "返回文件", { vm.goUp() })
                    if (st?.running == true) StopBtn(vm)
                    Text("网页传输", color = C.Text, fontSize = 32.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
            }
        }
        when {
            st == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("正在读取…", color = C.TextLo, fontSize = 24.sp) }
            st.running -> if (wide) WebOnWide(vm, st, onOpen) else WebOnNarrow(vm, st, onOpen)
            st.receivedCount > 0 -> WebStopped(vm, st, wide, onOpen)
            else -> WebOff(vm, st, wide)
        }
    }
}

@Composable
private fun StopBtn(vm: FilesViewModel) {
    Btn("停止", { vm.stopWeb() }, icon = Icons.Rounded.Stop, height = 80.dp, textColor = Color(0xFFFFB0A3),
        modifier = Modifier.border(2.dp, Color(0xFF7A3328), RoundedCornerShape(22.dp)))
}

// ---- 未开启 ----
@Composable
private fun WebOff(vm: FilesViewModel, st: WebState, wide: Boolean) {
    val steps = listOf(
        "手机和车机连同一个网络" to "手机连车机热点，或者两边连同一个 Wi-Fi",
        "扫二维码" to "开启后这里会出二维码和网址，用手机相机扫",
        "选文件上传" to "可以一次选很多个，传完都在「下载」里；同名的自动加序号，不会覆盖",
    )
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = if (wide) 100.dp else 24.dp, vertical = if (wide) 72.dp else 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (wide) 48.dp else 20.dp),
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("用手机把文件传到车机", color = C.Text, fontSize = if (wide) 52.sp else 34.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("不用数据线、不用装 App，手机浏览器打开就能传", color = C.TextMid, fontSize = if (wide) 25.sp else 22.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 18.dp))
            }
        }
        item {
            val stepMod = Modifier.clip(RoundedCornerShape(28.dp)).background(C.Card).border(1.dp, C.LineHi, RoundedCornerShape(28.dp))
                .padding(if (wide) 36.dp else 28.dp)
            if (wide) Row(Modifier.widthIn(max = 1760.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                steps.forEachIndexed { i, (t, d) -> Step(i + 1, t, d, stepMod.weight(1f).heightIn(min = 240.dp)) }
            } else Column(Modifier.fillMaxWidth().card().padding(horizontal = 24.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)) {
                // 窄分区：三步挤进一张卡，开启按钮留在第一屏。
                steps.forEachIndexed { i, (t, d) ->
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(C.AccentSoft), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", color = C.AccentText, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(t, color = C.Text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text(d, color = C.TextMid, fontSize = 20.sp, lineHeight = 30.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
            }
        }
        item { NetRows(st, wide) }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Btn(if (vm.webBusy) "正在开启…" else "开启网页传输", { if (!vm.webBusy) vm.startWeb() }, style = BtnStyle.Primary,
                    height = 112.dp, modifier = if (wide) Modifier.widthIn(min = 520.dp) else Modifier.fillMaxWidth())
                Text("开启后切到别的应用也继续接收，随时可以回来停止", color = C.TextLo, fontSize = 21.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Step(n: Int, title: String, desc: String, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(C.AccentSoft), contentAlignment = Alignment.Center) {
            Text("$n", color = C.AccentText, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        }
        Text(title, color = C.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(desc, color = C.TextMid, fontSize = 21.sp, lineHeight = 34.sp)
    }
}

@Composable
private fun NetRows(st: WebState, wide: Boolean) {
    val rows: List<Pair<String, Boolean>> = if (st.addresses.isEmpty())
        listOf("车机没连 Wi-Fi，也没开热点。先打开车机热点，让手机连上" to false)
    else st.addresses.map { (if (it.kind == "hotspot") "车机热点 · 已开启" else it.label) to true }
    val rowMod = Modifier.heightIn(min = if (wide) 96.dp else 76.dp).clip(RoundedCornerShape(22.dp)).background(C.Card).padding(horizontal = 28.dp, vertical = 18.dp)
    @Composable fun NetRow(text: String, ok: Boolean, m: Modifier) {
        Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.size(14.dp).clip(CircleShape).background(if (ok) C.Ok else C.Warn))
            Text(text, color = C.Text, fontSize = 24.sp, modifier = Modifier.weight(1f))
            if (ok) Text("可用", color = C.TextLo, fontSize = 20.sp)
        }
    }
    if (wide) Row(Modifier.widthIn(max = 1760.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        rows.forEach { (t, ok) -> NetRow(t, ok, rowMod.weight(1f)) }
    } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        rows.forEach { (t, ok) -> NetRow(t, ok, rowMod.fillMaxWidth()) }
    }
}

// ---- 运行中 ----
@Composable
private fun minutesSince(startedAt: Long): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) { while (true) { delay(20_000); now = System.currentTimeMillis() } }
    return ((now - startedAt) / 60_000).coerceAtLeast(0)
}

private fun runningSub(min: Long) =
    (if (min < 1) "刚刚开启" else "已开 $min 分钟") + " · 切到别的应用也继续接收 · 文件存到「下载」"

private fun pickedAddr(vm: FilesViewModel, st: WebState): WebAddr? =
    st.addresses.firstOrNull { it.ip == vm.webPick }
        ?: st.addresses.firstOrNull { it.kind == "hotspot" } ?: st.addresses.firstOrNull()

@Composable
private fun WebOnWide(vm: FilesViewModel, st: WebState, onOpen: (Entry) -> Unit) {
    val min = minutesSince(st.startedAt)
    Column(Modifier.fillMaxSize().padding(start = 56.dp, end = 56.dp, bottom = 48.dp)) {
        Row(Modifier.fillMaxWidth().height(168.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            StopBtn(vm)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(C.Ok))
                    Text("网页传输运行中", color = C.Text, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                }
                Text(runningSub(min), color = C.TextLo, fontSize = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp))
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val qrCardWidth = minOf(900.dp, maxWidth * 0.46f)
            if (maxWidth >= 1500.dp) Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                Column(Modifier.width(qrCardWidth).fillMaxHeight().card().padding(48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(28.dp)) {
                    QrBlock(vm, st, qrSize = 380.dp)
                }
                Column(Modifier.weight(1f).fillMaxHeight().card()) {
                    ReceivedHeader(vm, st)
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 8.dp)) { receivedItems(st, onOpen) }
                }
            } else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(32.dp)) {
                item {
                    Column(Modifier.fillMaxWidth().card().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(24.dp)) { QrBlock(vm, st, qrSize = 340.dp) }
                }
                item { Column(Modifier.fillMaxWidth().card()) { ReceivedHeader(vm, st); ReceivedFlat(st, onOpen) } }
            }
        }
    }
}

@Composable
private fun WebOnNarrow(vm: FilesViewModel, st: WebState, onOpen: (Entry) -> Unit) {
    val min = minutesSince(st.startedAt)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(horizontal = 8.dp)) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(C.Ok))
                Text(runningSub(min), color = C.TextLo, fontSize = 20.sp, lineHeight = 30.sp)
            }
        }
        item {
            Column(Modifier.fillMaxWidth().card().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp)) { QrBlock(vm, st, qrSize = 320.dp) }
        }
        item { Column(Modifier.fillMaxWidth().card()) { ReceivedHeader(vm, st); ReceivedFlat(st, onOpen) } }
    }
}

private fun Modifier.card() = clip(RoundedCornerShape(32.dp)).background(C.Card).border(1.dp, C.LineHi, RoundedCornerShape(32.dp))

@Composable
private fun ColumnScope.QrBlock(vm: FilesViewModel, st: WebState, qrSize: androidx.compose.ui.unit.Dp) {
    val addr = pickedAddr(vm, st)
    if (addr == null) {
        Text("车机还没连网络", color = C.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("打开车机热点让手机连上，或者让车机连上和手机同一个 Wi-Fi。连好后这里会自动出二维码。",
            color = C.TextMid, fontSize = 22.sp, lineHeight = 36.sp, textAlign = TextAlign.Center)
        return
    }
    val bmp = remember(addr.url) { qrBitmap(addr.url) }
    Box(Modifier.clip(RoundedCornerShape(28.dp)).background(Color.White).padding(28.dp)
        .semantics { contentDescription = "二维码：${addr.url}" }) {
        bmp?.let { Image(it.asImageBitmap(), null, filterQuality = FilterQuality.None, modifier = Modifier.size(qrSize)) }
    }
    Text("手机相机扫一扫，或在浏览器输入下面的网址", color = Color(0xFFC3C9D4), fontSize = 24.sp, textAlign = TextAlign.Center)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        st.addresses.forEach { a ->
            val on = a.ip == addr.ip
            Row(
                Modifier.fillMaxWidth().heightIn(min = 112.dp).clip(RoundedCornerShape(24.dp))
                    .background(if (on) Color(0xFF15233D) else C.Dialog)
                    .border(2.dp, if (on) C.Accent else C.IbLine, RoundedCornerShape(24.dp))
                    .clickable { vm.webPick = a.ip }.padding(horizontal = 28.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(if (on && st.addresses.size > 1) "${a.label} · 二维码就是这个" else a.label, color = C.TextMid, fontSize = 20.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(a.url.removePrefix("http://"), color = C.Text, fontSize = 29.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp))
                }
                if (on) Icon(Icons.Rounded.CheckCircle, null, tint = C.AccentText, modifier = Modifier.size(40.dp))
            }
        }
    }
}

private fun qrBitmap(text: String): Bitmap? = runCatching {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
    val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) 0xFF0E1013.toInt() else -1 }
    Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
}.getOrNull()

@Composable
private fun ReceivedHeader(vm: FilesViewModel, st: WebState) {
    Row(Modifier.fillMaxWidth().heightIn(min = 120.dp).padding(horizontal = 36.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Btn("打开「下载」", { vm.openDownload() }, height = 72.dp)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text("本次收到", color = C.Text, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            val parts = buildList {
                add(if (st.receivedCount == 0) "还没有文件" else "${st.receivedCount} 个已完成 · ${Format.size(st.receivedBytes)}")
                if (st.active.isNotEmpty()) add("${st.active.size} 个正在传")
            }
            Text(parts.joinToString(" · "), color = C.TextLo, fontSize = 20.sp, textAlign = TextAlign.End, modifier = Modifier.padding(top = 4.dp))
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(C.LineHi))
}

private fun LazyListScope.receivedItems(st: WebState, onOpen: (Entry) -> Unit) {
    items(st.active, key = { "a:" + it.name + it.from + it.size }) { ActiveRow(it) }
    items(st.received, key = { "r:" + it.path + it.time }) { ReceivedRow(it, onOpen) }
    if (st.active.isEmpty() && st.received.isEmpty()) item {
        Text("手机上选好文件后，这里会实时显示进度", color = C.TextLo, fontSize = 22.sp, modifier = Modifier.padding(36.dp))
    }
}

/** 放在外层 LazyColumn 里时不能再套一个可滚动列表，直接平铺。 */
@Composable
private fun ReceivedFlat(st: WebState, onOpen: (Entry) -> Unit) {
    Column(Modifier.padding(horizontal = 8.dp)) {
        st.active.forEach { ActiveRow(it) }
        st.received.forEach { ReceivedRow(it, onOpen) }
        if (st.active.isEmpty() && st.received.isEmpty())
            Text("手机上选好文件后，这里会实时显示进度", color = C.TextLo, fontSize = 22.sp, modifier = Modifier.padding(28.dp))
    }
}

@Composable
private fun ActiveRow(a: WebActive) {
    val pct = if (a.size > 0) (a.done * 100 / a.size).toInt() else 0
    RowShell(Entry(a.name, "", false, a.size, 0, 0)) {
        Text(a.name, color = C.Text, fontSize = 25.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.padding(top = 12.dp).fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF262B34))) {
            Box(Modifier.fillMaxWidth(pct / 100f).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(C.Accent))
        }
        Text("$pct% · ${Format.size(a.done)} / ${Format.size(a.size)} · 来自 ${a.from}", color = C.TextLo, fontSize = 19.sp,
            maxLines = 1, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun ReceivedRow(r: WebReceived, onOpen: (Entry) -> Unit) {
    val e = Entry(r.name, r.path, false, r.size, r.time, 0)
    RowShell(e, Modifier.clickable { onOpen(e) }) {
        Text(r.name, color = C.Text, fontSize = 25.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 6.dp)) {
            Text("${Format.size(r.size)} · ${Format.time(r.time)}", color = C.TextLo, fontSize = 19.sp, maxLines = 1)
            if (r.renamedFrom != null) {
                Text(" · 同名，已加序号", color = C.Warn, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun RowShell(e: Entry, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 128.dp).padding(horizontal = 28.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            TypeTile(e, size = 76.dp)
            Column(Modifier.weight(1f), content = content)
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 28.dp).height(1.dp).background(Color(0xFF1F242C)))
    }
}

// ---- 已停止 ----
@Composable
private fun WebStopped(vm: FilesViewModel, st: WebState, wide: Boolean, onOpen: (Entry) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = if (wide) 56.dp else 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(Modifier.fillMaxWidth().card().padding(32.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End)) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(Color(0xFF6F7888)))
                    Text("已停止", color = C.Text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                }
                Text("本次收到 ${st.receivedCount} 个文件，共 ${Format.size(st.receivedBytes)}，都在「下载」里。手机上的网页已经打不开了。",
                    color = C.TextMid, fontSize = 22.sp, lineHeight = 35.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = if (wide) Modifier.widthIn(max = 900.dp) else Modifier.fillMaxWidth()) {
                    Btn(if (vm.webBusy) "正在开启…" else "重新开启", { if (!vm.webBusy) vm.startWeb() }, style = BtnStyle.Primary,
                        height = 88.dp, modifier = Modifier.weight(1f))
                    Btn("打开「下载」", { vm.openDownload() }, height = 88.dp, modifier = Modifier.weight(1f))
                }
            }
        }
        item { Text("本次收到", color = C.TextLo, fontSize = 22.sp, textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth().padding(end = 12.dp, top = 24.dp, bottom = 4.dp)) }
        items(st.received, key = { it.path + it.time }) { ReceivedRow(it, onOpen) }
    }
}
