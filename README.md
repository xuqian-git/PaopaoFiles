# 跑跑文件（PaopaoFiles）

**装在「跑跑桌面」容器里的车机文件管理器。** 包名 `com.paopao.files`，Kotlin + Jetpack Compose。

> English: a file manager for car head units that runs inside the PaoPao launcher's app container.
> It talks to the launcher over a small AIDL interface to reach the real storage and USB drives. GPL-3.0.

## 功能

- 横屏、随分区宽度自适应的双栏界面，位置栏常驻左侧；默认打开「下载」。
- 浏览、搜索、复制、移动、重命名、删除、新建文件夹；删除和覆盖先确认。
- 读写车机真实存储和 U 盘（不是容器里的虚拟路径）。
- 网页传文件：手机扫码或输入地址，多文件上传到「下载」，同名自动加序号不覆盖。
- 点安装包：显示版本、签名是否一致、是否降级，分阶段显示进度，装进跑跑容器。
- 图片、文本内置查看，其它文件交给容器里的应用打开。
- 选文件模式：桌面要选壁纸、安装包、视频时借用跑跑文件来选。

## 它依赖跑跑桌面

容器里的应用碰不到车机的真实存储，所以真正读写文件的是跑跑桌面，跑跑文件只负责界面。
两边通过 `app/src/main/aidl/com/carhome/files/` 里的两个接口通信：

- `IHostFileService`：列目录、搜索、复制移动、删除、打开文件、安装应用、网页传输、选文件。
- `IHostFileCallback`：进度和结果的回调。

接口由桌面经 `content://<桌面包名>.hostfiles` 提供（见 `HostBridge.kt`）。
**单独装在普通安卓系统上只会显示「请在跑跑桌面里使用」**；要在别的环境里用，需要自己实现这两个接口。

## 构建

JDK 21、Android SDK 34，用仓库自带的 Gradle wrapper（Gradle 8.14.5 / AGP 8.7.3 / Kotlin 2.0.21）。

```sh
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

正式包签名用环境变量 `PAOPAO_FILES_KEYSTORE_PATH`、`PAOPAO_FILES_KEYSTORE_PASSWORD`、
`PAOPAO_FILES_KEY_ALIAS`、`PAOPAO_FILES_KEY_PASSWORD`；不设就用调试证书签。

## 许可

GPL-3.0，见 [LICENSE](LICENSE)。
