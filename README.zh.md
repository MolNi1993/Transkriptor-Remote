<p align="center">
  <img src="docs/icon.png" width="112" alt="Transkriptor Remote 应用图标">
</p>

<h1 align="center">Transkriptor Remote</h1>

<p align="center">
  <b>把 Android 手机上的录音发送到电脑，再把文字收回来</b><br>
  从任意应用分享 · 说话人识别 · 阅读、搜索和分享转写稿 · Wi-Fi 与 Tailscale · 11 种语言 · 无需云端
</p>

<p align="center">
  <a href="LICENSE"><img alt="许可证：Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 10+" src="https://img.shields.io/badge/Android-10%2B-3DDC84">
  <a href="../../releases/latest"><img alt="版本 1.0" src="https://img.shields.io/badge/Version-1.0-success"></a>
  <img alt="网络：只连接你自己的电脑" src="https://img.shields.io/badge/Internet-your%20own%20PC%20only-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <b>中文</b> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

本应用是 Windows 转写程序 [Transkriptor](https://github.com/MolNi1993/Transkriptor) 的遥控器。电脑用自己的处理器或显卡运行 Whisper 完成转写；手机负责发送录音、显示进度和完成的文字。没有云端，也没有账号：手机直接与你的电脑通信。

**下载：** APK 在[发布页面](../../releases/latest)。需要 Android 10 或更高版本，以及 Windows 电脑上的 [Transkriptor 3.0 或更高版本](https://github.com/MolNi1993/Transkriptor/releases/latest)。

## 屏幕截图

| 用二维码配对 | 分享录音 | 正在转写 |
|---|---|---|
| ![用二维码配对](docs/screenshots/zh/01-pair.png) | ![分享录音](docs/screenshots/zh/02-send.png) | ![正在转写](docs/screenshots/zh/03-recordings.png) |

| 完成的转写稿 | 阅读转写稿 | 设置 |
|---|---|---|
| ![完成的转写稿](docs/screenshots/zh/04-transcripts.png) | ![阅读转写稿](docs/screenshots/zh/05-read.png) | ![设置](docs/screenshots/zh/06-settings.png) |

## 功能

- **发送：** 从录音机、相册、WhatsApp 或任何其他应用分享录音，或选择音频和视频文件
- **视频：** 只发送声音，节省时间和流量；转写结果相同
- **每个录音单独设置：** 发送时选择录音语言（德语、法语、英语、卢森堡语、自动）和说话人识别
- **控制：** 开始、暂停、继续和取消；显示进度和剩余时间，也可在通知中查看
- **外出时：** 电脑忙碌时发送的录音会在其后立即开始；连接不上电脑时，应用会等待并稍后发送。中断的传输会从原处继续
- **阅读：** 带说话人和时间戳的转写稿，可在全部文字中搜索；加载过一次后，没有连接也能阅读
- **转发：** 复制文字、分享给其他应用（例如 AI 助手），或以 TXT 或 PDF 保存到 `Downloads/Transkriptor`
- **电脑设置：** 模型、计算设备、输出格式、时间戳和说话人，无需走到电脑前
- **11 种语言：** 英语、德语、普通话、印地语、西班牙语、法语、阿拉伯语、孟加拉语、葡萄牙语、俄语和乌尔都语，首次启动时选择；支持浅色和深色主题

## 连接

| 方式 | 使用场合 | 前提 |
|---|---|---|
| Wi-Fi | 手机和电脑在同一网络 | 无 |
| Tailscale | 外出时，无需在路由器上开放端口 | 手机和电脑都安装 [Tailscale](https://tailscale.com)，使用同一账号 |

1. 在电脑的 Transkriptor 中打开 *设置 → 远程访问（Android）*，勾选 *开启远程访问*，然后选择 *显示二维码*。
2. 如果 Windows 防火墙阻止访问，请在同一窗口点击 *在 Windows 防火墙中放行*。
3. 在应用中点击 *扫描二维码*。只需操作一次。

应用会同时检查所有已知地址，优先使用 Wi-Fi，并在网络变化时自动切换。

## 隐私与安全

- 应用只连接已配对的电脑。没有广告、没有分析、没有第三方服务。
- 连接经过加密（TLS）。应用只接受指纹与二维码中一致的证书。
- 二维码中的一次性代码五分钟内有效，且只能配对一次。每部手机都有自己的访问密钥，可随时在电脑上移除。
- 从列表中移除录音时，电脑会删除收到的文件，最迟在 Transkriptor 下次启动时删除。尚未转写的录音会保留。
- 解除配对会删除应用中保存的转写稿。保存在“下载”文件夹中的文件会保留。
- 相机只用于扫描二维码；也可以粘贴代码。

接口的技术细节（英语）：Transkriptor 仓库中的 [Remote access](https://github.com/MolNi1993/Transkriptor/blob/main/docs/REMOTE-ACCESS.md)。

## 从源代码构建

需要 JDK 17 或更高版本以及 Android SDK（平台 37）。

```
./gradlew :app:assembleGithubRelease
./gradlew :app:testGithubDebugUnitTest
```

没有 `signing/signing.properties` 文件时，APK 不会签名。`tests/device_test.py` 会在设备或模拟器上用 Transkriptor 的真实服务器测试完成的 APK，并用模拟程序代替 Whisper。加上 `--screenshots` 会生成上面的图片，其中的录音都是虚构的。

## 项目结构

```
app/src/main/java/app/transkriptorremote/
  data/      配对、电脑状态、已保存的转写稿
  net/       加密连接、线路选择、传输、视频的音轨
  service/   转写期间的通知
  ui/        界面（Jetpack Compose）
app/src/main/res/values*/   11 种语言的文本
app/src/test/               单元测试
tests/device_test.py        在设备或模拟器上测试完成的 APK
```

## 许可证

[Apache License 2.0](LICENSE)。所用的库列在 [`THIRD_PARTY_LICENSES.md`](THIRD_PARTY_LICENSES.md) 中，全部采用同一许可证。

## 已知限制

- 电脑必须开机并运行 Transkriptor；应用无法唤醒电脑。
- 手机或电脑上的其他 VPN 可能会阻断连接。Android 同一时间只允许一个 VPN。
- 应用本身不进行转写；没有电脑时，只能查看之前加载过的文字。
