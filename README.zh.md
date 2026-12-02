# Teleprompter Pro (Android)

[English](README.md) · [Русский](README.ru.md) · [Español](README.es.md) · [Français](README.fr.md) · [Deutsch](README.de.md) · **中文**

提词器，适用于单人拍摄与直播：文字在分光镜（beam-splitter）玻璃后滚动
（X/Y/XY 镜像、颜色反转），悬浮窗覆盖其他应用，离线语音跟踪，
蓝牙遥控器（HID），以及用手机/笔记本电脑打开的网页控制面板。

## 界面

| 脚本库 | 编辑器 | 提词器 |
|---|---|---|
| ![列表](docs/images/01-list.png) | ![编辑器](docs/images/02-editor.png) | ![提词器](docs/images/03-prompter.png) |
| **网页遥控（QR）** | **网页面板** | **设置** |
| ![QR](docs/images/04-web-dialog.png) | ![面板](docs/images/05-web-panel.png) | ![设置](docs/images/06-settings.png) |

完整指南 — [docs/GUIDE.zh.md](docs/GUIDE.zh.md)。

## 构建

要求：JDK 17、带 `android-37.2` 平台的 Android SDK（compileSdk 37 + minor 2）、minSdk 26。

```powershell
# Windows
.\gradlew.bat assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
```

```bash
# Linux/macOS
./gradlew assembleDebug
```

检查项（测试、变异测试门禁、构建）见 `AGENTS.md` §6；CI 定义：
`.github/workflows/ci.yml`。

## Release 签名

没有 `keystore.properties` 时 release 以未签名方式构建（CI 即如此）。
要得到签名 APK：

1. 复制 `keystore.properties.example` → `keystore.properties`（不要提交）。
2. 用示例注释中的命令生成密钥。
3. `.\gradlew.bat assembleRelease` → `app/build/outputs/apk/release/teleprompter-pro-1.1.1.apk`。

## 安装

```powershell
adb install -r teleprompter-pro-1.1.1.apk
```

ASR 原生部分的 ABI 为 `arm64-v8a`（所有现代手机）。在无 arm64 的设备上
应用仍可运行：语音模式会如实报告模型加载错误，其余功能正常。

## 快速上手

1. 新建脚本（或通过 `.txt`/`.md`/`.docx` 导入 / 共享意图）；
   标签：`[暂停3秒]`、`[加速]`、`[减速]`。
2. 打开提词器：速度取自配置文件 WPM，聚焦线、镜像与反转在配置面板中，
   从上次位置继续。
3. “在玻璃中阅读” — 覆盖任意应用的悬浮窗。
4. MIC — 离线语音跟踪（俄语流式模型，约 28 MB，来自 assets）；
   术语词汇表在设置中配置。
5. 网页遥控：设置 → 网页遥控 → 二维码（同一 Wi-Fi）；面板支持
   播放/暂停、速度、重新开始、跳转到段落。脚本文本永不发送给面板 —
   只有段落编号和首词；凭令牌访问。
6. 蓝牙遥控器（HID 键盘）：设置 → 按键 → 分配。

## 许可证

© WTF Software。仓库代码与材料依
[Source-Available Free Use License (No Modification)](LICENSE) 分发：使用、运行与
分发未经修改的副本免费，包括商业目的；源代码可供审阅与审计。禁止对副本或
访问收费；修改须经 WTF Software 事先书面许可。

第三方组件（Sherpa-ONNX、ASR 模型及各库）保留其各自许可证 —
见 [THIRD-PARTY-LICENSES.md](THIRD-PARTY-LICENSES.md)。

## 真机检查清单

每次构建后的发布门槛；机器无法代验：

- [ ] 安装 debug 与 release APK，首次启动，空列表界面
- [ ] 从“文件”导入 `.docx`，从其他应用触发共享意图
- [ ] 提词器：开始/暂停，WPM 上调/下调，`[暂停3秒]` 处停顿
- [ ] 真实玻璃下的 X/Y/XY 镜像 + 反转（可读性）
- [ ] 3-2-1 倒计时，应用重启后从上次位置继续
- [ ] 悬浮窗：在备忘录之上启动，点击穿透，停止通知
- [ ] 语音：朗读保持锚点，静音 ≥3 秒 → 自动暂停，点按 = 手动锚点
- [ ] 用手机打开网页面板：播放/暂停/速度/跳转；错误令牌 → 401
- [ ] 蓝牙遥控：已分配按键可控（MASTER 中“真机验证”一行）
- [ ] 30 分钟以上会话：屏幕不灭，位置无漂移
