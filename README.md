# 状态通知折叠

给 PixelOS Android 17 的通知栏加一个可展开的「状态通知」区。通知栏底部的左侧按钮打开系统历史通知，右侧铃铛展开或收起选中的通知。

## 下载和安装

从 [GitHub Releases](https://github.com/leyodr9000/StatusNotificationFold/releases/latest) 下载 APK。模块适配目标是 PixelOS Android 17（API 37），需要支持 libxposed API 102 的 LSPosed，以及与模块匹配的 SystemUI 接口。实机验证范围为小米 15（dada）。

1. 安装 APK。
2. 在 LSPosed 启用模块，作用域选择「系统界面」`com.android.systemui`。
3. 重启系统界面或重启手机，然后拉下通知栏。

## 使用

- 长按通知，选择「收纳到状态通知」。选择按用户和通知渠道保存。
- 点底栏的铃铛展开状态通知。长按其中的通知，选择「移回主列表」。
- 在支持的系统分组菜单中，可以整组收纳和移回。整个状态通知区共用外侧圆角。
- 新渠道默认留在主列表。收纳设置由用户手动选择。

## 从源码构建

使用 PowerShell 7、JDK 17 或更高版本、Android SDK Platform 37.0 和 Build Tools 37.0.0。设置 `JAVA_HOME` 与 `ANDROID_HOME`，或通过 `-Sdk` 指定 SDK 路径。

获取 [libxposed API](https://github.com/libxposed/api) 的 Maven 依赖 `io.github.libxposed:api:102.0.0`，从 AAR 中提取 `classes.jar` 后运行下方命令。

```powershell
.\build.ps1 -ApiJar C:\path\to\classes.jar
```

脚本会运行渠道配置键的测试，并在 `build/StatusNotificationFold.apk` 输出 APK。编译依赖用于访问框架 API，模块 APK 在 LSPosed 环境中加载。首次本地构建会在 `build/` 里生成签名密钥，后续用同一把密钥构建即可覆盖安装自己的构建版本。

## 许可

源代码使用 [Apache License 2.0](LICENSE)。铃铛图标改编自 Google [Material Symbols Rounded](https://github.com/google/material-design-icons)，其许可随源码和 APK 一同提供。
