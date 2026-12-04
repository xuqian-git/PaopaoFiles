package com.paopao.files

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun DialogHost(vm: FilesViewModel, onChoose: (Entry, AppChoice) -> Unit, onOpenApp: (String) -> Unit) {
    when (val d = vm.dialog) {
        null -> Unit
        is Dialog.Rename -> NameDialog("重命名", "新名字", d.entry.name, selectStem = !d.entry.dir, confirm = "确定",
            onDismiss = { vm.dialog = null }) { name, err -> vm.rename(d.entry, name, err) }
        Dialog.NewFolder -> NameDialog("新建文件夹", "在「${vm.title()}」里新建", "新建文件夹", selectStem = false, confirm = "新建",
            onDismiss = { vm.dialog = null }) { name, err -> vm.mkdir(name, err) }
        is Dialog.Delete -> DeleteDialog(vm, d)
        is Dialog.Pick -> PickDialog(vm, d)
        is Dialog.Conflicts -> ConflictDialog(vm, d)
        is Dialog.Progress -> ProgressDialog(vm, d)
        is Dialog.ViewImage -> ImageViewer(vm, d.entry)
        is Dialog.ViewText -> TextViewer(vm, d.entry)
        is Dialog.ChooseApp -> ChooseAppDialog(vm, d, onChoose)
        is Dialog.ApkChecking -> ApkCheckingDialog(d)
        is Dialog.ApkMember -> ApkMemberDialog(vm, d)
        is Dialog.ApkReplace -> ApkReplaceDialog(vm, d)
        is Dialog.DesktopUpdate -> DesktopUpdateDialog(vm, d)
        is Dialog.ApkProgress -> ApkProgressDialog(vm, d)
        is Dialog.ApkResult -> ApkResultDialog(vm, d, onOpenApp)
        is Dialog.PickPreview -> PickPreview(vm, d)
        is Dialog.PluginConfirm -> PluginConfirmDialog(vm, d)
        is Dialog.PluginProgress -> PluginProgressDialog(d)
        is Dialog.PluginResult -> PluginResultDialog(vm, d)
    }
}

@Composable
private fun ChooseAppDialog(vm: FilesViewModel, d: Dialog.ChooseApp, onChoose: (Entry, AppChoice) -> Unit) {
    val pm = androidx.compose.ui.platform.LocalContext.current.packageManager
    Scrim({ vm.dialog = null }, 1000.dp) {
        Column(Modifier.padding(48.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("用哪个应用打开？", color = C.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text(d.entry.name, color = C.TextLo, fontSize = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LazyColumn(Modifier.heightIn(max = 700.dp)) {
                items(d.apps) { app ->
                    val icon = remember(app.pkg) {
                        runCatching { pm.getApplicationIcon(app.pkg) }.getOrNull()?.let { dr ->
                            val bmp = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
                            dr.setBounds(0, 0, 96, 96); dr.draw(android.graphics.Canvas(bmp))
                            bmp.asImageBitmap()
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(22.dp)).clickable { onChoose(d.entry, app) }
                        .padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (icon != null) androidx.compose.foundation.Image(icon, null, Modifier.size(72.dp))
                        Spacer(Modifier.width(24.dp))
                        Text(app.label, color = C.Text, fontSize = 26.sp)
                    }
                }
            }
            Btn("取消", { vm.dialog = null }, Modifier.fillMaxWidth(), height = 88.dp)
        }
    }
}

/** 压暗的底 + 居中的卡片；窄分区里卡片收窄到分区宽度。 */
@Composable
fun Scrim(onDismiss: (() -> Unit)?, maxWidth: Dp, content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xB3000000))
        .clickable(remember { MutableInteractionSource() }, null) { onDismiss?.invoke() },
        contentAlignment = Alignment.Center) {
        val w = if (this.maxWidth - 48.dp < maxWidth) this.maxWidth - 48.dp else maxWidth
        Column(Modifier.width(w).heightIn(max = this.maxHeight - 48.dp).clip(RoundedCornerShape(36.dp)).background(C.Dialog)
            .border(1.dp, Color(0xFF2C323C), RoundedCornerShape(36.dp))
            .clickable(remember { MutableInteractionSource() }, null) {}) { content() }
    }
}

@Composable
private fun NameDialog(
    title: String, hint: String, initial: String, selectStem: Boolean, confirm: String,
    onDismiss: () -> Unit, onConfirm: (String, (String) -> Unit) -> Unit,
) {
    val stemEnd = if (selectStem) initial.lastIndexOf('.').takeIf { it > 0 } ?: initial.length else initial.length
    var value by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, stemEnd))) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Scrim(onDismiss, 1000.dp) {
        Column(Modifier.padding(48.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Text(title, color = C.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text(hint, color = C.TextLo, fontSize = 21.sp)
            BasicTextField(value, { value = it; error = null }, singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 30.sp), cursorBrush = SolidColor(Color.Transparent),
                onTextLayout = { layout = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { focused = it.isFocused },
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth().height(104.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF0F1216))
                        .border(2.dp, if (error != null) Color(0xFFFF7A66) else C.Accent, RoundedCornerShape(24.dp))
                        .padding(horizontal = 28.dp), contentAlignment = Alignment.CenterStart) {
                        CaretBox(layout, value.selection.end, focused, C.AccentText, inner)
                    }
                })
            error?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ErrorOutline, null, tint = Color(0xFFFF9B8A), modifier = Modifier.size(30.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(it, color = Color(0xFFFF9B8A), fontSize = 22.sp)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Btn(confirm, { onConfirm(value.text.trim()) { error = it } }, Modifier.weight(1f), BtnStyle.Primary,
                    enabled = value.text.isNotBlank() && error == null, height = 88.dp)
                Btn("取消", onDismiss, Modifier.weight(1f), height = 88.dp)
            }
        }
    }
}

@Composable
private fun DeleteDialog(vm: FilesViewModel, d: Dialog.Delete) {
    val folderItems = d.entries.filter { it.dir }.sumOf { it.count }
    Scrim({ vm.dialog = null }, 1080.dp) {
        Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(88.dp).clip(RoundedCornerShape(26.dp)).background(Color(0xFF3A1A17)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Delete, null, tint = C.Danger, modifier = Modifier.size(48.dp))
                }
                Spacer(Modifier.width(24.dp))
                Column {
                    Text(if (d.entries.size == 1) "删除「${d.entries[0].name}」？" else "删除这 ${d.entries.size} 项？",
                        color = C.Text, fontSize = 36.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (folderItems > 0) "连同文件夹里的 $folderItems 项一起删；车机没有回收站，删除后找不回来"
                        else "车机没有回收站，删除后找不回来", color = Color(0xFFFF9B8A), fontSize = 22.sp, modifier = Modifier.padding(top = 8.dp))
                }
            }
            LazyColumn(Modifier.heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(d.entries) { e ->
                    Row(Modifier.fillMaxWidth().height(88.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF0F1216))
                        .padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                        TypeTile(e, 56.dp)
                        Spacer(Modifier.width(20.dp))
                        Text(e.name, color = C.Text, fontSize = 24.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(if (e.dir) "${e.count} 项" else Format.size(e.size), color = C.TextLo, fontSize = 21.sp)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Btn("删除", { vm.delete(d.entries) }, Modifier.weight(1f), BtnStyle.Danger, height = 96.dp)
                Btn("取消", { vm.dialog = null }, Modifier.weight(1f), height = 96.dp)
            }
        }
    }
}

/** 复制/移动选目标：左边位置、右边只列文件夹，可以就地新建文件夹。 */
@Composable
private fun PickDialog(vm: FilesViewModel, d: Dialog.Pick) {
    val scope = rememberCoroutineScope()
    var vol by remember { mutableStateOf(vm.volume ?: vm.volumes.first()) }
    var dir by remember { mutableStateOf(vm.path ?: vol.path) }
    val dirs = remember { mutableStateListOf<Entry>() }
    var naming by remember { mutableStateOf(false) }
    LaunchedEffect(dir) { dirs.clear(); dirs.addAll(vm.listDirs(dir)) }
    val verb = if (d.move) "移动" else "复制"
    val label = if (dir == vol.path) vol.label else dir.substringAfterLast('/')
    val srcParent = d.entries.firstOrNull()?.path?.substringBeforeLast('/')
    if (naming) {
        NameDialog("新建文件夹", "在「$label」里新建", "新建文件夹", false, "新建", { naming = false }) { name, err ->
            scope.launch {
                vm.mkdirIn(dir, name).onSuccess { naming = false; dir = it }.onFailure { err(it.message ?: "新建失败") }
            }
        }
        return
    }
    Scrim({ vm.dialog = null }, 1900.dp) {
        BoxWithConstraints {
            val wide = maxWidth >= 1200.dp
            // 固定高度：文件夹多少不同时底部按钮不跳，车上不会点进别的文件夹。
            Column(Modifier.fillMaxWidth().height(minOf(1220.dp, maxHeight))) {
                Row(Modifier.fillMaxWidth().height(140.dp).padding(horizontal = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(Icons.Rounded.Close, "关闭", { vm.dialog = null })
                    Column(Modifier.weight(1f).padding(start = 24.dp), horizontalAlignment = Alignment.End) {
                        Text("$verb ${d.entries.size} 项到…", color = C.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text(d.entries.joinToString("、") { it.name }, color = C.TextLo, fontSize = 20.sp, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF262C35)))
                Row(Modifier.weight(1f)) {
                    if (wide) Column(Modifier.width(440.dp).padding(28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        vm.volumes.forEach { v ->
                            Row(Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(22.dp))
                                .background(if (v.id == vol.id) C.AccentSoft else Color.Transparent)
                                .clickable { vol = v; dir = v.path }.padding(horizontal = 24.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(when (v.kind) { "download" -> Icons.Rounded.Download; "usb" -> Icons.Rounded.Usb; else -> Icons.Rounded.PhoneAndroid },
                                    null, tint = if (v.id == vol.id) Color.White else Color(0xFFC3C9D4), modifier = Modifier.size(36.dp))
                                Spacer(Modifier.width(20.dp))
                                Text(v.label, color = if (v.id == vol.id) Color.White else Color(0xFFC3C9D4), fontSize = 25.sp)
                            }
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Row(Modifier.fillMaxWidth().height(104.dp).padding(horizontal = 36.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            if (dir != vol.path) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "返回上一级", { dir = dir.substringBeforeLast('/') })
                            else if (!wide) Btn(vol.label, {
                                val i = vm.volumes.indexOfFirst { it.id == vol.id }
                                vol = vm.volumes[(i + 1) % vm.volumes.size]; dir = vol.path
                            }, height = 72.dp)
                            Btn("新建文件夹", { naming = true }, icon = Icons.Rounded.CreateNewFolder)
                            Text(label, color = C.Text, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                                overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
                        }
                        LazyColumn(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 20.dp)) {
                            items(dirs, key = { it.path }) { e ->
                                val inside = d.entries.any { s -> s.dir && (e.path == s.path || e.path.startsWith(s.path + "/")) }
                                Row(Modifier.fillMaxWidth().height(120.dp).clickable(enabled = !inside) { dir = e.path }
                                    .padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                                    TypeTile(e, 76.dp)
                                    Spacer(Modifier.width(24.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(e.name, color = if (inside) C.TextLo else C.Text, fontSize = 25.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (inside) "就是要${verb}的文件夹" else "${e.count} 项", color = C.TextLo, fontSize = 19.sp)
                                    }
                                    if (!inside) Icon(Icons.Rounded.ChevronRight, null, tint = Color(0xFF6F7888), modifier = Modifier.size(34.dp))
                                }
                            }
                        }
                        if (dirs.isEmpty()) Text("这里没有文件夹", color = Color(0xFF6F7888), fontSize = 20.sp,
                            modifier = Modifier.padding(horizontal = 48.dp, vertical = 24.dp))
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF262C35)))
                val same = d.move && dir == srcParent
                Row(Modifier.fillMaxWidth().height(136.dp).padding(horizontal = 48.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Btn("${verb}到「$label」", { vm.dialog = null; vm.startTransfer(d.move, d.entries, dir, label) },
                        style = BtnStyle.Primary, enabled = !same, height = 80.dp)
                    Btn("取消", { vm.dialog = null }, height = 80.dp)
                    Text(if (same) "已经在这个文件夹里了" else "剩余 ${Format.size(vol.free)}", color = C.TextMid, fontSize = 20.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ConflictDialog(vm: FilesViewModel, d: Dialog.Conflicts) {
    val c = d.queue[d.index]
    var applyRest by remember(d.index) { mutableStateOf(false) }
    val left = d.queue.size - d.index - 1
    Scrim(null, 1400.dp) {
        Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(30.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("第 ${d.index + 1} 个，共 ${d.queue.size} 个", color = C.TextLo, fontSize = 22.sp)
                Text("「${d.dstLabel}」里已有同名${if (c.dir) "文件夹" else "文件"}", color = C.Text, fontSize = 36.sp,
                    fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
            }
            Text(c.name, color = C.Text, fontSize = 30.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Compare(Modifier.weight(1f), "要${if (d.move) "移动" else "复制"}过去的", c.srcSize, c.srcMtime, c.dir)
                Compare(Modifier.weight(1f), "目标里已有的", c.dstSize, c.dstMtime, c.dir)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Option(Modifier.weight(1f), "两个都保留", "新的会加序号，比如 ${numbered(c.name, c.dir)}", primary = true) { vm.answerConflict(d, "keep", applyRest) }
                Option(Modifier.weight(1f), "跳过", "这个不动，继续下一个") { vm.answerConflict(d, "skip", applyRest) }
                Option(Modifier.weight(1f), "替换", "目标里的旧${if (c.dir) "文件夹" else "文件"}会被删掉", warn = true) { vm.answerConflict(d, "replace", applyRest) }
            }
            if (left > 0) Row(Modifier.clip(RoundedCornerShape(16.dp)).clickable { applyRest = !applyRest }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(if (applyRest) C.Accent else Color.Transparent)
                    .border(3.dp, if (applyRest) C.Accent else Color(0xFF4A5260), RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    if (applyRest) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.width(18.dp))
                Text("剩下 $left 个同名的也这样处理", color = C.Text, fontSize = 24.sp)
            }
            Text("取消整个${if (d.move) "移动" else "复制"}", color = C.TextMid, fontSize = 23.sp,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable { vm.dialog = null }.padding(vertical = 20.dp, horizontal = 8.dp))
        }
    }
}

private fun numbered(name: String, dir: Boolean): String {
    val dot = name.lastIndexOf('.')
    return if (!dir && dot > 0) name.substring(0, dot) + "(1)" + name.substring(dot) else "$name(1)"
}

@Composable
private fun Compare(modifier: Modifier, label: String, size: Long, mtime: Long, dir: Boolean) {
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(Color(0xFF0F1216)).padding(28.dp)) {
        Text(label, color = C.TextLo, fontSize = 20.sp)
        Text(if (dir) Format.time(mtime) else "${Format.size(size)} · ${Format.time(mtime)}", color = C.Text, fontSize = 25.sp,
            modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Option(modifier: Modifier, title: String, sub: String, primary: Boolean = false, warn: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    val bg = if (primary) modifier.clip(shape).background(C.PrimaryBrush) else modifier.clip(shape).background(C.Sec).border(1.dp, C.SecLine, shape)
    Column(bg.height(132.dp).clickable(onClick = onClick).padding(horizontal = 32.dp), verticalArrangement = Arrangement.Center) {
        Text(title, color = if (warn) Color(0xFFFF9B8A) else Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text(sub, color = if (primary) Color(0xFFDBE7FF) else C.TextMid, fontSize = 19.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun ProgressDialog(vm: FilesViewModel, d: Dialog.Progress) {
    Scrim(null, 1000.dp) {
        Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Text(d.title, color = C.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            val frac = if (d.total > 0) (d.done.toFloat() / d.total).coerceIn(0f, 1f) else 0f
            Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF262B34))) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(C.Accent))
            }
            Text(if (d.total > 0) "${Format.size(d.done)} / ${Format.size(d.total)}" + (if (d.current.isNotEmpty()) " · ${d.current}" else "")
                else "准备中…", color = C.TextLo, fontSize = 21.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (d.task != 0L) Btn("取消", { vm.cancelTask(d.task) }, Modifier.fillMaxWidth(), height = 88.dp)
        }
    }
}
