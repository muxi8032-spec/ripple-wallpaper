# 水波壁纸

安卓动态壁纸工具。支持两张图片之间的水波和交叉淡化，可调节过渡速度并全屏预览。需要 Android 13 或更新版本，已在魅族 21（Flyme 12.7）上验证。

## 安装与使用

1. 下载并安装 [水波壁纸 v1.9.2](downloads/ripple-wallpaper-v1.9.2.apk)。
2. 打开应用，选择锁屏和桌面照片，选好转场效果和速度。点「默认 · 1.46 秒」可以恢复原速。
3. 先点「预览」查看效果。准备启用时，点「应用壁纸」，在系统页面选择「主屏幕和锁定屏幕」。

APK SHA-256

    18f253391775f70c5f6e7f8f31551fafd8476a1f9300c90569026d3ae053a839

## 构建

在 Windows 上安装 PowerShell 7、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.1，再运行：

```powershell
pwsh -File .\build.ps1 -SdkRoot 'D:\Android\sdk' -JdkRoot 'D:\Java\jdk-17'
```

如果已设置 `ANDROID_HOME` 和 `JAVA_HOME`，可以省略对应参数。构建输出文件为 `水波壁纸.apk`。构建脚本使用本机开发密钥签名，自行构建的 APK 若使用不同签名，需要单独安装。

