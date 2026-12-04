package com.paopao.files

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 宽度够放位置栏就双栏（方案 A），否则位置收到标题下拉里（窄分区）。 */
private val WIDE = 1200.dp

@Composable
fun Browser(vm: FilesViewModel, onOpen: (Entry) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(C.Bg)) {
        val wide = maxWidth >= WIDE
        if (wide) Row(Modifier.fillMaxSize()) {
            Sidebar(vm, Modifier.width(500.dp).fillMaxHeight())
            Box(Modifier.width(1.dp).fillMaxHeight().background(C.LineHi))
            MainPane(vm, wide = true, onOpen = onOpen, modifier = Modifier.weight(1f))
        } else MainPane(vm, wide = false, onOpen = onOpen, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun Sidebar(vm: FilesViewModel, modifier: Modifier) {
    Column(modifier.background(C.Side).padding(horizontal = 28.dp, vertical = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(start = 12.dp, bottom = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(C.Accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Folder, null, tint = Color.White, modifier = Modifier.size(38.dp))
            }
            Spacer(Modifier.width(18.dp))
            Text("跑跑文件", color = C.Text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        }
        vm.volumes.forEach { v -> VolumeItem(vm, v) }
        if (vm.volumes.none { it.kind == "usb" }) {
            NavItem(Icons.Rounded.Usb, "U 盘", "未插入", selected = false, enabled = false, onClick = {})
        }
        Box(Modifier.padding(horizontal = 10.dp, vertical = 16.dp).fillMaxWidth().height(1.dp).background(C.LineHi))
        val on = vm.webState?.running == true
        NavItem(Icons.Rounded.Wifi, "网页传输", webStatusText(vm.webState), selected = vm.web,
            subColor = if (on) Color(0xFF6FE0A6) else null,
            trailing = if (on) ({ Box(Modifier.padding(end = 12.dp).size(14.dp).clip(CircleShape).background(C.Ok)) }) else null,
            onClick = { vm.openWeb() })
        Spacer(Modifier.weight(1f))
        Text("读写的是车机真实存储，\n不是容器里的虚拟目录", color = Color(0xFF6F7888), fontSize = 19.sp,
            lineHeight = 30.sp, modifier = Modifier.padding(horizontal = 12.dp))
    }
}

private fun iconOf(v: Volume): ImageVector = when (v.kind) {
    "download" -> Icons.Rounded.Download
    "usb" -> Icons.Rounded.Usb
    else -> Icons.Rounded.PhoneAndroid
}

private fun subOf(v: Volume): String = when (v.kind) {
    "download" -> "Download"
    "usb" -> "可用 ${Format.size(v.free)} / ${Format.size(v.total)}"
    else -> "已用 ${Format.size(v.total - v.free)} / ${Format.size(v.total)}"
}

@Composable
private fun VolumeItem(vm: FilesViewModel, v: Volume) {
    val selected = vm.volume?.id == v.id && !vm.searching && !vm.web
    NavItem(iconOf(v), v.label, subOf(v), selected,
        usage = if (v.kind == "download" || v.total <= 0) null else (v.total - v.free).toFloat() / v.total,
        trailing = if (v.removable) ({ IconBtn(Icons.Rounded.Eject, "安全弹出 ${v.label}", { vm.eject(v) }, size = 64.dp) }) else null,
        onClick = { vm.openVolume(v) })
}

@Composable
private fun NavItem(
    icon: ImageVector, title: String, sub: String, selected: Boolean,
    usage: Float? = null, enabled: Boolean = true, subColor: Color? = null,
    trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().height(if (usage != null) 116.dp else 104.dp).clip(RoundedCornerShape(24.dp))
            .background(if (selected) C.AccentSoft else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick).padding(start = 26.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (!enabled) Color(0xFF5B6372) else if (selected) Color.White else Color(0xFFC3C9D4)
        Icon(icon, null, tint = fg, modifier = Modifier.size(40.dp))
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = fg, fontSize = 26.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = subColor ?: if (selected) Color(0xFFA9C3F5) else C.TextLo, fontSize = 19.sp, maxLines = 1)
            if (usage != null) Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF262B34))) {
                Box(Modifier.fillMaxWidth(usage.coerceIn(0f, 1f)).fillMaxHeight().background(C.Accent))
            }
        }
        trailing?.invoke()
    }
}

@Composable
private fun MainPane(vm: FilesViewModel, wide: Boolean, onOpen: (Entry) -> Unit, modifier: Modifier) {
    if (vm.web) { WebPane(vm, wide, onOpen, modifier); return }
    Box(modifier) {
        Column(Modifier.fillMaxSize()) {
            when {
                vm.selecting -> SelectHeader(vm, wide)
                vm.searching -> SearchHeader(vm, wide)
                vm.pick != null -> PickHeader(vm, vm.pick!!, wide)
                wide -> WideHeader(vm)
                else -> NarrowHeader(vm)
            }
            val items = if (vm.searching) vm.hits else vm.entries
            when {
                vm.searching && vm.query.isBlank() -> Hint("输入文件名搜索")
                vm.searching && items.isEmpty() -> Hint(if (vm.searchBusy) "正在找…" else "没找到名字里带「${vm.query}」的文件")
                !vm.searching && vm.listError != null -> Hint(vm.listError!!)
                !vm.searching && items.isEmpty() && !vm.loading -> Hint("这个文件夹是空的")
                vm.grid && !vm.searching -> FileGrid(vm, wide, onOpen)
                else -> FileList(vm, wide, onOpen)
            }
        }
        if (vm.selecting) {
            if (vm.pick != null) PickSelectionBar(vm, Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp))
            else SelectionBar(vm, wide, Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp))
        }
    }
}

@Composable
private fun Hint(text: String) {
    Box(Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.Center) {
        Text(text, color = C.TextLo, fontSize = 24.sp)
    }
}

@Composable
private fun HeaderRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().height(168.dp).padding(horizontal = 48.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp), content = content)
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
    }
}

@Composable
private fun WideHeader(vm: FilesViewModel) {
    HeaderRow {
        // 驾驶员坐左边：按钮都放左侧伸手就到，标题靠右只用来看。
        if (vm.canGoUp()) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "返回上一级", { vm.goUp() })
        IconBtn(Icons.Rounded.Search, "搜索", { vm.startSearch() })
        Btn(vm.sort.label, { vm.cycleSort() }, icon = Icons.AutoMirrored.Rounded.Sort)
        IconBtn(if (vm.grid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
            if (vm.grid) "切换到列表" else "切换到网格", { vm.toggleGrid() })
        IconBtn(Icons.Rounded.CreateNewFolder, "新建文件夹", { vm.dialog = Dialog.NewFolder })
        Btn("多选", { vm.startSelecting() }, icon = Icons.Rounded.CheckBox)
        Column(Modifier.weight(1f).padding(start = 8.dp), horizontalAlignment = Alignment.End) {
            Text(vm.title(), color = C.Text, fontSize = 38.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(vm.crumbs() + if (vm.total > 0) " · ${vm.total} 项" else "", color = C.TextLo, fontSize = 21.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun NarrowHeader(vm: FilesViewModel) {
    var menu by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    Column {
        Row(Modifier.fillMaxWidth().height(128.dp).padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            if (vm.canGoUp()) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "返回上一级", { vm.goUp() })
            IconBtn(Icons.Rounded.Search, "搜索", { vm.startSearch() })
            Box {
                IconBtn(Icons.Rounded.MoreHoriz, "更多：排序、视图、新建文件夹、多选", { more = true })
                BigMenu(more, { more = false }) {
                    MenuItem(Icons.AutoMirrored.Rounded.Sort, "排序：${vm.sort.label}（点按切换）") { vm.cycleSort() }
                    MenuItem(if (vm.grid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView, if (vm.grid) "列表视图" else "网格视图") { more = false; vm.toggleGrid() }
                    MenuItem(Icons.Rounded.CreateNewFolder, "新建文件夹") { more = false; vm.dialog = Dialog.NewFolder }
                    MenuItem(Icons.Rounded.CheckBox, "多选") { more = false; vm.startSelecting() }
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Row(Modifier.clip(RoundedCornerShape(20.dp)).clickable { menu = true }.padding(horizontal = 8.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    vm.volume?.let { Icon(iconOf(it), null, tint = C.AccentText, modifier = Modifier.size(38.dp)) }
                    Spacer(Modifier.width(14.dp))
                    // 名字长就缩小字号、折成两行，窄分区里也能看全文件夹名。
                    val title = vm.title()
                    val long = title.length > 8
                    Text(title, color = C.Text, fontSize = if (long) 25.sp else 32.sp, lineHeight = if (long) 32.sp else 40.sp,
                        fontWeight = FontWeight.Bold, maxLines = if (long) 2 else 1, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    Icon(Icons.Rounded.ExpandMore, null, tint = C.TextLo, modifier = Modifier.size(34.dp))
                }
                BigMenu(menu, { menu = false }) {
                    vm.volumes.forEach { v ->
                        MenuItem(iconOf(v), v.label + "  ·  " + subOf(v), selected = vm.volume?.id == v.id) { menu = false; vm.openVolume(v) }
                    }
                    MenuItem(Icons.Rounded.Wifi, "网页传输  ·  " + webStatusText(vm.webState)) { menu = false; vm.openWeb() }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
    }
}

@Composable
private fun BigMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    DropdownMenu(expanded, onDismiss, modifier = Modifier.background(C.Dialog).width(620.dp)) { content() }
}

@Composable
private fun MenuItem(icon: ImageVector, text: String, selected: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(96.dp).background(if (selected) C.AccentSoft else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (selected) C.AccentText else C.Text, modifier = Modifier.size(34.dp))
        Spacer(Modifier.width(20.dp))
        Text(text, color = C.Text, fontSize = 24.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SearchHeader(vm: FilesViewModel, wide: Boolean) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column {
        Row(Modifier.fillMaxWidth().height(if (wide) 168.dp else 128.dp).padding(horizontal = if (wide) 48.dp else 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("取消", color = Color(0xFFC3C9D4), fontSize = 26.sp,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { vm.exitSearch() }.padding(horizontal = 24.dp, vertical = 30.dp))
            Row(Modifier.weight(1f).height(96.dp).clip(RoundedCornerShape(28.dp)).background(C.Ib)
                .border(2.dp, C.Accent, RoundedCornerShape(28.dp)).padding(start = 28.dp, end = 18.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Search, null, tint = C.AccentText, modifier = Modifier.size(38.dp))
                Spacer(Modifier.width(20.dp))
                // 光标自己画，见 CaretBox；搜索框只在末尾打字，光标放在文字末尾。
                var focused by remember { mutableStateOf(false) }
                var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                BasicTextField(vm.query, vm::updateQuery, singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 30.sp), cursorBrush = SolidColor(Color.Transparent),
                    onTextLayout = { layout = it },
                    modifier = Modifier.weight(1f).focusRequester(focus).onFocusChanged { focused = it.isFocused },
                    decorationBox = { inner ->
                        if (vm.query.isEmpty()) Text("搜索文件名", color = C.TextLo, fontSize = 30.sp)
                        CaretBox(layout, vm.query.length, focused, C.AccentText, inner)
                    })
                if (vm.query.isNotEmpty()) IconBtn(Icons.Rounded.Close, "清空", { vm.updateQuery("") }, size = 60.dp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = if (wide) 48.dp else 24.dp, end = if (wide) 48.dp else 24.dp, bottom = 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Chip("当前位置「${vm.title()}」", !vm.searchAll) { vm.setSearchScope(false) }
            Chip("全部位置（含 U 盘）", vm.searchAll) { vm.setSearchScope(true) }
            Spacer(Modifier.weight(1f))
            if (wide && vm.query.isNotBlank()) Text(if (vm.searchBusy) "正在找… 已找到 ${vm.hits.size} 项" else "找到 ${vm.hits.size} 项",
                color = C.TextLo, fontSize = 21.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.height(64.dp).clip(RoundedCornerShape(32.dp)).background(if (on) C.AccentSoft else C.Ib)
        .border(1.dp, if (on) Color(0xFF2F4F8F) else C.IbLine, RoundedCornerShape(32.dp))
        .clickable(onClick = onClick).padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
        if (on) { Icon(Icons.Rounded.Check, null, tint = Color(0xFFCFE0FF), modifier = Modifier.size(26.dp)); Spacer(Modifier.width(10.dp)) }
        Text(text, color = if (on) Color(0xFFCFE0FF) else Color(0xFFC3C9D4), fontSize = 22.sp, maxLines = 1)
    }
}

@Composable
private fun SelectHeader(vm: FilesViewModel, wide: Boolean) {
    val size = vm.selectedEntries().sumOf { it.size }
    Column {
        Row(Modifier.fillMaxWidth().height(if (wide) 168.dp else 128.dp).padding(horizontal = if (wide) 48.dp else 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            IconBtn(Icons.Rounded.Close, "退出多选", { vm.clearSelection() })
            Btn("全选", { vm.selectAll() })
            Text(buildAnnotatedString {
                append("已选 ")
                withStyle(SpanStyle(color = Color(0xFF7AA6FF))) { append(vm.selected.size.toString()) }
                append(" 项")
                if (wide && size > 0) withStyle(SpanStyle(color = C.TextLo, fontSize = 22.sp, fontWeight = FontWeight.Normal)) {
                    append("   共 ${Format.size(size)}")
                }
            }, color = C.Text, fontSize = if (wide) 36.sp else 30.sp, fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
    }
}

@Composable
private fun SelectionBar(vm: FilesViewModel, wide: Boolean, modifier: Modifier) {
    val count = vm.selected.size
    val w = if (wide) 200.dp else 150.dp
    Row(modifier.clip(RoundedCornerShape(36.dp)).background(C.Ib).border(1.dp, Color(0xFF2F3540), RoundedCornerShape(36.dp)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        BarAction(Icons.Rounded.ContentCopy, "复制到…", count > 0, w) { vm.dialog = Dialog.Pick(false, vm.selectedEntries()) }
        BarAction(Icons.AutoMirrored.Rounded.DriveFileMove, "移动到…", count > 0, w) { vm.dialog = Dialog.Pick(true, vm.selectedEntries()) }
        BarAction(Icons.Rounded.Edit, "重命名", count == 1, w) { vm.selectedEntries().firstOrNull()?.let { vm.dialog = Dialog.Rename(it) } }
        Box(Modifier.width(1.dp).height(88.dp).background(Color(0xFF2F3540)))
        BarAction(Icons.Rounded.Delete, "删除", count > 0, w, color = C.Danger) { vm.dialog = Dialog.Delete(vm.selectedEntries()) }
    }
}

@Composable
private fun BarAction(icon: ImageVector, text: String, enabled: Boolean, width: androidx.compose.ui.unit.Dp,
                      color: Color = C.Text, onClick: () -> Unit) {
    val fg = if (enabled) color else Color(0xFF5B6372)
    Column(Modifier.width(width).height(128.dp).clip(RoundedCornerShape(24.dp)).clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(44.dp))
        Spacer(Modifier.height(12.dp))
        Text(text, color = fg, fontSize = 22.sp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileList(vm: FilesViewModel, wide: Boolean, onOpen: (Entry) -> Unit) {
    val items = if (vm.searching) vm.hits else vm.entries
    val state = rememberLazyListState()
    LaunchedEffect(vm.listEpoch) { state.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = PaddingValues(start = if (wide) 16.dp else 8.dp,
        end = if (wide) 16.dp else 8.dp, top = 8.dp, bottom = if (vm.selecting) 200.dp else 24.dp)) {
        itemsIndexed(items, key = { _, e -> e.path }) { i, e ->
            if (!vm.searching && i >= items.size - 20) LaunchedEffect(items.size) { vm.loadMore() }
            val sel = vm.selecting && e.path in vm.selected
            Row(Modifier.fillMaxWidth().height(if (vm.searching) 140.dp else 132.dp).clip(RoundedCornerShape(24.dp))
                .background(if (sel) C.Selected else Color.Transparent)
                .combinedClickable(
                    onClick = { if (vm.selecting) vm.toggle(e) else onOpen(e) },
                    onLongClick = { if (!vm.selecting && vm.canMultiSelect(e)) vm.startSelecting(e) })
                .padding(horizontal = if (wide) 32.dp else 24.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 28.dp else 24.dp)) {
                if (vm.selecting) CheckCircle(sel)
                TypeTile(e, if (wide) 84.dp else 80.dp)
                Column(Modifier.weight(1f)) {
                    Text(if (vm.searching) highlight(e.name, vm.query) else buildAnnotatedString { append(e.name) },
                        color = C.TextHi, fontSize = if (wide) 26.sp else 25.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (vm.searching) vm.locationOf(e) + " · " + Format.meta(e) else Format.meta(e),
                        color = C.TextLo, fontSize = if (wide) 20.sp else 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp))
                }
                if (!vm.selecting && !vm.searching) vm.apkTags[e.path]?.let { ApkPill(it) }
                if (vm.searching && !vm.selecting) Btn("所在位置", { vm.reveal(e) }, icon = Icons.Rounded.Folder, height = 72.dp)
                else if (e.dir && !vm.selecting) Icon(Icons.Rounded.ChevronRight, null, tint = Color(0xFF6F7888), modifier = Modifier.size(36.dp))
            }
        }
    }
}

private fun highlight(name: String, q: String) = buildAnnotatedString {
    val i = name.lowercase().indexOf(q.trim().lowercase())
    if (q.isBlank() || i < 0) { append(name); return@buildAnnotatedString }
    append(name.substring(0, i))
    withStyle(SpanStyle(color = Color(0xFF7AA6FF), fontWeight = FontWeight.Bold)) { append(name.substring(i, i + q.trim().length)) }
    append(name.substring(i + q.trim().length))
}

@Composable
private fun CheckCircle(on: Boolean) {
    Box(Modifier.size(52.dp).clip(CircleShape).background(if (on) C.Accent else Color.Transparent)
        .border(3.dp, if (on) C.Accent else Color(0xFF4A5260), CircleShape), contentAlignment = Alignment.Center) {
        if (on) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(32.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGrid(vm: FilesViewModel, wide: Boolean, onOpen: (Entry) -> Unit) {
    val items = vm.entries
    val columns by remember(wide) { derivedStateOf { if (wide) 6 else 2 } }
    val state = rememberLazyGridState()
    LaunchedEffect(vm.listEpoch) { state.scrollToItem(0) }
    LazyVerticalGrid(GridCells.Adaptive(if (wide) 300.dp else 340.dp), Modifier.fillMaxSize(), state = state,
        contentPadding = PaddingValues(start = if (wide) 48.dp else 24.dp, end = if (wide) 48.dp else 24.dp, top = 40.dp,
            bottom = if (vm.selecting) 200.dp else 40.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp), verticalArrangement = Arrangement.spacedBy(40.dp)) {
        itemsIndexed(items, key = { _, e -> e.path }) { i, e ->
            if (i >= items.size - columns * 3) LaunchedEffect(items.size) { vm.loadMore() }
            val sel = vm.selecting && e.path in vm.selected
            Column(Modifier.clip(RoundedCornerShape(24.dp)).combinedClickable(
                onClick = { if (vm.selecting) vm.toggle(e) else onOpen(e) },
                onLongClick = { if (!vm.selecting && vm.canMultiSelect(e)) vm.startSelecting(e) })) {
                Box(Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(24.dp))
                    .background(if (e.dir) C.AccentSoft else FileKind.of(e.ext).color.copy(alpha = 0.35f))
                    .then(if (sel) Modifier.border(4.dp, C.Accent, RoundedCornerShape(24.dp)) else Modifier),
                    contentAlignment = Alignment.Center) {
                    TypeTile(e, 120.dp)
                    if (vm.selecting) Box(Modifier.align(Alignment.TopEnd).padding(14.dp)) { CheckCircle(sel) }
                }
                Text(e.name, color = C.TextHi, fontSize = 24.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 14.dp))
                Text(Format.meta(e), color = C.TextLo, fontSize = 19.sp, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** APK 右边的小标签：没装过 → 点按安装；装过旧版 → 已装旧版 x。 */
@Composable
private fun ApkPill(t: ApkTag) {
    when (t.state) {
        "new" -> Pill("点按安装", C.AccentSoft, C.AccentText)
        "update" -> Pill("已装旧版 ${t.installedVersion.orEmpty()}".trim(), Color(0xFF123826), Color(0xFF6FE0A6))
        "same" -> Pill("已安装", C.Sec, C.TextMid)
        "older" -> Pill("比已装的旧", Color(0xFF3A2A12), C.Warn)
        "conflict" -> Pill("来源不同", Color(0xFF3A1A17), C.Danger)
        "bad" -> Pill("装不了", Color(0xFF3A1A17), C.Danger)
    }
}

/**
 * 选择模式的顶栏：左边「取消」和能做的那几件事，右边写明在选什么。
 * 选壁纸可以多选，也可以把这一层整个导进去。
 */
@Composable
private fun PickHeader(vm: FilesViewModel, p: PickReq, wide: Boolean) {
    val hasFiles = vm.entries.any { !it.dir }
    Column {
        Row(Modifier.fillMaxWidth().height(if (wide) 168.dp else 128.dp).padding(horizontal = if (wide) 48.dp else 24.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (wide) 20.dp else 14.dp)) {
            Btn("取消", { vm.cancelPick() }, icon = Icons.Rounded.Close)
            if (vm.canGoUp()) IconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "返回上一级", { vm.goUp() })
            if (wide) IconBtn(Icons.Rounded.Search, "搜索", { vm.startSearch() })
            if (p.wallpaper && hasFiles) {
                if (wide) {
                    Btn("多选", { vm.startSelecting() }, icon = Icons.Rounded.CheckBox)
                    Btn("导入这个文件夹", { vm.importFolder() }, icon = Icons.Rounded.CreateNewFolder)
                } else {
                    var more by remember { mutableStateOf(false) }
                    Box {
                        IconBtn(Icons.Rounded.MoreHoriz, "更多：多选、导入这个文件夹", { more = true })
                        BigMenu(more, { more = false }) {
                            MenuItem(Icons.Rounded.CheckBox, "多选") { more = false; vm.startSelecting() }
                            MenuItem(Icons.Rounded.CreateNewFolder, "导入这个文件夹") { more = false; vm.importFolder() }
                        }
                    }
                }
            }
            Column(Modifier.weight(1f).padding(start = 8.dp), horizontalAlignment = Alignment.End) {
                Text(p.title, color = C.Text, fontSize = if (wide) 38.sp else 30.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(vm.crumbs(), color = C.TextLo, fontSize = if (wide) 21.sp else 19.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.Line))
    }
}

/** 选壁纸时多选后的底栏：只有「导入所选」。 */
@Composable
private fun PickSelectionBar(vm: FilesViewModel, modifier: Modifier) {
    val count = vm.selectedEntries().count { !it.dir }
    Row(modifier.clip(RoundedCornerShape(36.dp)).background(C.Ib).border(1.dp, Color(0xFF2F3540), RoundedCornerShape(36.dp)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Btn(if (count > 0) "导入所选 $count 项" else "勾选要导入的", { vm.choose(vm.selectedEntries().filter { !it.dir }) },
            style = BtnStyle.Primary, height = 104.dp, enabled = count > 0)
    }
}
