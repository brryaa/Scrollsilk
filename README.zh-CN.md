![一卷长图 · ScrollSilk](docs/cover.svg)

# 一卷长图 · ScrollSilk

**一页到底，收成一卷。** Android 滚动截屏工具。拼接时优先对齐滚动的正文，让固定顶栏和底栏各保留一次。可以手动调整范围，保存前能检查末尾有没有漏掉。

[下载 APK](https://github.com/brryaa/Scrollsilk/releases/tag/v0.2.0-preview) · [English](README.md) · [看完整实测长图](docs/with-bars.png) · [复现实验](docs/REPRODUCE.md)

<p align="center">
  <img width="30%" alt="中文主界面" src="docs/home-zh.png">
  <img width="30%" alt="选择范围" src="docs/crop.png">
  <img width="30%" alt="长图预览" src="docs/preview.png">
</p>

## 试一试

适用 Android 14 及以上版本，当前支持竖屏、简体中文和英文。此版本为预览版。

1. 从 [Releases](https://github.com/brryaa/Scrollsilk/releases/tag/v0.2.0-preview) 下载预览版 APK，也可以按下方命令构建安装。先了解下方权限说明，再决定是否启用「一卷长图」无障碍服务。
2. 点「显示取景浮钮」，打开目标页面，点「取景」。拖动上下边界调整范围。
3. 选「自动滚动」，或用「手动滑动」每次上滑约半屏。对不齐时，向下滑回一点再继续。
4. 点「完成」或等程序确认页尾。核对最后一行后，保存到相册的 `Pictures/ScrollSilk` 或直接分享。长按「完成」取消本次截屏。

开启服务后，点桌面图标即可显示取景浮钮。长按图标可回到主界面或设置页。可选的音量键长按、双击快捷操作仅在解锁后生效。

## 怎么知道没漏行

我们给同一份 36 行的模拟色卡列表加上固定顶栏和底栏，再和不带固定栏的版本做对照。

| Android 16 模拟器实测 | 图片尺寸 |
| --- | --- |
| [有固定栏的长图](docs/with-bars.png) | 720 × 5100 |
| [没有固定栏的长图](docs/plain.png) | 720 × 4860 |

扣除顶部 139 像素和底部 101 像素，正文 **3,499,200 个像素逐一相同**。这只验证了这份样例。欢迎用[独立测试页](fixture)在自己的设备上复现。

大片空白、重复条目、视频和动态广告都可能影响对齐。受系统保护的窗口无法截取。切换窗口、超过 90 秒或达到帧数及图像长度上限时会停止。[「可能还有内容」](docs/partial.png)表示无法确认完整性，「已截取部分内容」表示末尾确实有像素被裁掉。保存前请复核。

## 权限和隐私

[无障碍服务](app/src/main/res/xml/capture_service.xml)有权读取窗口布局、截取画面并模拟滑动。配置音量键快捷操作后，服务还会监听按键事件。请只给你信任的版本授权。用完可以在系统无障碍设置里关闭。

应用没有申请联网权限，拼接和 PNG 编码都在手机上完成。预览图暂存于应用缓存，分享后可能保留以便接收方读取。下次生成长图时会尝试清理超过 24 小时的缓存图。保存后是否备份取决于你自己的相册设置。分享会让接收应用读取该图。

## 构建

安装与 Gradle Wrapper 兼容的 JDK 及 Android SDK 37，配置 `ANDROID_HOME`。在项目根目录运行以下命令。

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

复现用的测试页单独构建，不会打进主应用。调试包用于本机测试。遇到拼接问题，请优先提供手机型号、Android 版本、自动或手动模式和出错行号，无需分享聊天记录。
