package com.paopao.files

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 安装包自带的图标；读不出来就用名字头一个字垫一块蓝底。 */
@Composable
private fun ApkIcon(info: ApkInfo?, label: String) {
    val bmp = remember(info?.icon) {
        info?.icon?.let { runCatching { Base64.decode(it, Base64.DEFAULT) }.getOrNull() }
            ?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap()
    }
    if (bmp != null) {
        Image(bmp, null, Modifier.size(120.dp).clip(RoundedCornerShape(30.dp)))
    } else {
        Box(Modifier.size(120.dp).clip(RoundedCornerShape(30.dp)).background(Color(0xFF2E7CF6)), contentAlignment = Alignment.Center) {
            Text(label.take(1), color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ApkHeader(info: ApkInfo?, label: String, title: String, sub: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        ApkIcon(info, label)
        Column(Modifier.weight(1f)) {
            Text(title, color = C.Text, fontSize = 36.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, color = C.TextLo, fontSize = 22.sp, maxLines = 2, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
fun ApkCheckingDialog(d: Dialog.ApkChecking) {
    Scrim(null, 1040.dp) {
        Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Text("正在读取安装包", color = C.Text, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text(d.entry.name, color = C.TextLo, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Indeterminate()
        }
    }
}

@Composable
fun ApkMemberDialog(vm: FilesViewModel, d: Dialog.ApkMember) {
    Scrim({ vm.dialog = null }, 1040.dp) {
        Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            ApkHeader(d.info, d.info.label, "需要开通会员", "把「${d.info.label}」装进跑跑需要会员")
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF0F1216)).padding(28.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Icon(Icons.Rounded.WorkspacePremium, null, tint = C.Warn, modifier = Modifier.size(40.dp))
                Text("开通后回到这里，再点一次这个安装包就能装", color = C.TextMid, fontSize = 23.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Btn("去开通", { vm.openPaywall() }, Modifier.weight(1f), style = BtnStyle.Primary, height = 96.dp)
                Btn("取消", { vm.dialog = null }, Modifier.weight(1f), height = 96.dp)
            }
        }
    }
}

@Composable
fun ApkReplaceDialog(vm: FilesViewModel, d: Dialog.ApkReplace) {
    val info = d.info
    val down = info.downgrade
    val same = !down && info.installedVersion == info.versionName
    Scrim({ vm.dialog = null }, 1120.dp) {
        Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            ApkHeader(info, info.label,
                when { down -> "装回旧版「${info.label}」？"; same -> "重新安装「${info.label}」？"; else -> "更新「${info.label}」？" },
                if (down) "这个安装包比跑跑里已装的版本旧" else "跑跑里已经装了这个应用，会覆盖安装")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Ver(Modifier.weight(1f), "已装", info.installedVersion.orEmpty(), false)
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = C.AccentText, modifier = Modifier.size(40.dp))
                Ver(Modifier.weight(1f), "这个安装包", info.versionName, true)
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (down) Note("旧版可能读不懂新版留下的数据，打开后闪退的话要清除数据", warn = true)
                else Note("登录状态和设置都保留")
                Note("正在分区里运行的话，会先关掉它")
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Btn(if (down) "仍然装旧版" else "覆盖安装", { vm.install(info, allowDowngrade = down, uninstallFirst = false) },
                    Modifier.weight(1f), style = BtnStyle.Primary, height = 96.dp)
                Btn("取消", { vm.dialog = null }, Modifier.weight(1f), height = 96.dp)
            }
        }
    }
}

@Composable
fun DesktopUpdateDialog(vm: FilesViewModel, d: Dialog.DesktopUpdate) {
    val info = d.info
    val blocked = info.blocked
    Scrim({ vm.dialog = null }, 1120.dp) {
        Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(32.dp)) {
            ApkHeader(info, info.label,
                when {
                    blocked != null -> "这个跑跑桌面安装包装不上"
                    info.installedVersion == info.versionName -> "重新安装跑跑桌面？"
                    else -> "更新跑跑桌面？"
                },
                "跑跑桌面装在车机系统里，不进跑跑")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                Ver(Modifier.weight(1f), "车上现在", info.installedVersion.orEmpty(), false)
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = C.AccentText, modifier = Modifier.size(40.dp))
                Ver(Modifier.weight(1f), "这个安装包", info.versionName, true)
            }
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (blocked != null) Note(blocked, warn = true)
                else {
                    Note("会打开车机系统的安装界面，按里面的「安装」或「更新」")
                    Note("装好后跑跑桌面会自动重启，登录、设置和分区里的应用都保留")
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (blocked == null) {
                    Btn(if (info.installedVersion == info.versionName) "重新安装" else "更新跑跑桌面", { vm.install(info, allowDowngrade = false, uninstallFirst = false) },
                        Modifier.weight(1f), style = BtnStyle.Primary, height = 96.dp)
                    Btn("取消", { vm.dialog = null }, Modifier.weight(1f), height = 96.dp)
                } else {
                    Btn("知道了", { vm.dialog = null }, Modifier.weight(1f), style = BtnStyle.Primary, height = 96.dp)
                }
            }
        }
    }
}

@Composable
private fun Ver(modifier: Modifier, label: String, version: String, mine: Boolean) {
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(if (mine) Color(0xFF15233D) else Color(0xFF0F1216))
        .padding(horizontal = 30.dp, vertical = 26.dp)) {
        Text(label, color = if (mine) Color(0xFFA9C3F5) else C.TextLo, fontSize = 20.sp)
        Text(version.ifEmpty { "未标版本" }, color = if (mine) Color(0xFFCFE0FF) else C.Text, fontSize = 32.sp,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Note(text: String, warn: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(if (warn) Icons.Rounded.Close else Icons.Rounded.Check, null, tint = if (warn) C.Warn else C.Ok, modifier = Modifier.size(30.dp))
        Text(text, color = Color(0xFFC3C9D4), fontSize = 22.sp, modifier = Modifier.weight(1f))
    }
}

@Composable
fun ApkProgressDialog(vm: FilesViewModel, d: Dialog.ApkProgress) {
    val info = d.info
    val order = listOf("check", "copy", "install")
    val at = order.indexOf(d.stage).coerceAtLeast(0)
    if (info.desktop) {
        // 跑跑桌面：桌面只是把包交给车机系统，几秒后系统安装界面就盖上来了。
        Scrim(null, 1040.dp) {
            Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                ApkHeader(info, info.label, "正在打开车机系统的安装界面",
                    listOf(info.versionName, Format.size(info.size)).filter { it.isNotEmpty() }.joinToString(" · "))
                Indeterminate()
            }
        }
        return
    }
    Scrim(null, 1040.dp) {
        Column(Modifier.padding(52.dp), verticalArrangement = Arrangement.spacedBy(36.dp)) {
            ApkHeader(info, info.label, "正在安装「${info.label}」",
                listOf(info.versionName, Format.size(info.size), "装进跑跑").filter { it.isNotEmpty() }.joinToString(" · "))
            Column(verticalArrangement = Arrangement.spacedBy(28.dp)) {
                Stage(1, "检查安装包", if (at > 0) "完整、能装" else null, at, 0)
                Stage(2, "交给跑跑", when {
                    at > 1 -> "${Format.size(d.total)} 已复制"
                    at == 1 -> "${Format.size(d.copied)} / ${Format.size(d.total)}"
                    else -> null
                }, at, 1, progress = if (at == 1 && d.total > 0) d.copied.toFloat() / d.total else null)
                Stage(3, "安装中", null, at, 2, spinner = at == 2)
                Stage(4, "完成，加到全部应用", null, at, 3)
            }
            // 桌面在等这次装完再收回去，就不给「放到后台」了。
            if (vm.pick == null) Btn("放到后台，装好告诉我", { vm.backgroundInstall() }, Modifier.fillMaxWidth(), height = 92.dp)
        }
    }
}

@Composable
private fun Stage(n: Int, title: String, sub: String?, at: Int, index: Int, progress: Float? = null, spinner: Boolean = false) {
    val done = at > index
    val run = at == index
    Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        Box(Modifier.size(56.dp).clip(CircleShape)
            .background(when { done -> Color(0xFF123826); run -> C.AccentSoft; else -> Color(0xFF1F232A) })
            .then(if (run) Modifier.border(3.dp, C.Accent, CircleShape) else Modifier),
            contentAlignment = Alignment.Center) {
            if (done) Icon(Icons.Rounded.Check, null, tint = Color(0xFF6FE0A6), modifier = Modifier.size(30.dp))
            else Text("$n", color = if (run) C.AccentText else Color(0xFF6F7888), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = when { run -> Color(0xFFCFE0FF); done -> C.Text; else -> C.TextLo }, fontSize = 27.sp,
                modifier = Modifier.height(56.dp).padding(top = 10.dp))
            if (progress != null) Bar(progress)
            if (spinner) Indeterminate()
            sub?.let { Text(it, color = C.TextLo, fontSize = 20.sp, modifier = Modifier.padding(top = if (progress != null) 10.dp else 0.dp)) }
        }
    }
}

@Composable
private fun Bar(frac: Float) {
    Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF262B34))) {
        Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(C.Accent))
    }
}

/** 引擎安装那一步报不出百分比：一段来回走的条。 */
@Composable
private fun Indeterminate() {
    val t by rememberInfiniteTransition(label = "ind").animateFloat(0f, 1f,
        infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "x")
    BoxWithConstraints(Modifier.padding(top = 6.dp).fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))
        .background(Color(0xFF262B34))) {
        val w = maxWidth * 0.3f
        Box(Modifier.width(w).fillMaxHeight().offset { androidx.compose.ui.unit.IntOffset(
            ((maxWidth + w).toPx() * t - w.toPx()).toInt(), 0) }.clip(RoundedCornerShape(6.dp)).background(C.Accent))
    }
}

@Composable
fun ApkResultDialog(vm: FilesViewModel, d: Dialog.ApkResult, onOpenApp: (String) -> Unit) {
    val incompatible = d.code == "INSTALL_FAILED_UPDATE_INCOMPATIBLE" && d.info != null
    Scrim({ vm.dialog = null }, 980.dp) {
        Column(Modifier.fillMaxWidth().padding(56.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp)) {
            Box(Modifier.size(136.dp).clip(CircleShape).background(if (d.ok) Color(0xFF123826) else Color(0xFF3A1A17)),
                contentAlignment = Alignment.Center) {
                Icon(if (d.ok) Icons.Rounded.Check else Icons.Rounded.Close, null,
                    tint = if (d.ok) Color(0xFF6FE0A6) else C.Danger, modifier = Modifier.size(76.dp))
            }
            Text(if (d.ok) "「${d.label}」装好了" else "「${d.label}」没装上", color = C.Text, fontSize = 38.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(d.text, color = C.TextMid, fontSize = 23.sp, lineHeight = 37.sp, textAlign = TextAlign.Center)
            if (!d.ok && !d.code.isNullOrEmpty()) Text("错误代码 ${d.code}", color = Color(0xFF6F7888), fontSize = 18.sp)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                when {
                    // 从全部应用「从 APK 添加」进来的：装好就回全部应用，新应用就在那里。
                    d.ok && vm.pick != null -> Btn("完成", { vm.dialog = null; vm.finishPick() }, Modifier.weight(1f),
                        style = BtnStyle.Primary, height = 96.dp)
                    d.ok && d.pkg != null -> Btn("打开", { vm.dialog = null; onOpenApp(d.pkg) }, Modifier.weight(1f),
                        style = BtnStyle.Primary, height = 96.dp)
                    incompatible -> Btn("卸载旧版后重装", { vm.install(d.info!!, allowDowngrade = true, uninstallFirst = true) },
                        Modifier.weight(1f), height = 96.dp, textColor = Color(0xFFFFB0A3))
                }
                if (!(d.ok && vm.pick != null)) Btn(if (d.ok) "完成" else "关闭", { vm.dialog = null }, Modifier.weight(1f), height = 96.dp)
            }
        }
    }
}
