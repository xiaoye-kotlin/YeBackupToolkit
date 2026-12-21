# Ye 备份工具箱

一个基于 [YeUI](https://github.com/xiaoye-kotlin/YeUI) 的 Android Root 备份 / 恢复工具。
面向「换机、刷机、跨版本来回切换」场景，追求极简交互与 Telegram 风格弹性手感。

![预览](docs/preview.png)

## 核心能力

- **完整应用数据备份**
  - APK：`base.apk` 与所有 `split_*.apk`
  - 内部私有目录：`/data/user/<用户>/<包名>`
  - 设备加密私有目录：`/data/user_de/<用户>/<包名>`
  - 外部私有目录：`/data/media/<用户>/Android/data`、`Android/media`
  - OBB 扩展数据：`/data/media/<用户>/Android/obb`
  - 使用 root `tar --selinux` 归档，完整保留 uid/gid、权限、时间戳、软硬链接与 SELinux MCS 类别

- **AID / SSAID 保留**
  - 采集应用原始 AID（`u0_a449` = 10449）、sharedUserId、GID、SELinux 上下文
  - 恢复时可选择「还原原 AID」（修改 `packages.xml`，短暂重启 `system_server`，失败自动回滚）或「免重启 UID 重映射」
  - 采集并保留 SSAID / Android ID，减少应用掉登录、设备指纹变化

- **root 关联文件发现**
  - 按包名关键字与 AID 归属扫描 `/data/user`、`/data/user_de`、`/data/media`、`/data/misc`、`/data/local/tmp`、`/data/adb/modules` 等目录
  - 在应用详情页预览「关联目录」，一并打包，避免漏掉散落的配置文件

- **多版本快照**
  - 每个应用可保存任意多个版本，每个版本支持自定义备注
  - 版本列表支持恢复、备注编辑、相邻版本对比、导出 / 导入、删除
  - 支持批量勾选备份、批量勾选恢复，随时来回切换历史版本
  - **导出包自包含**：自动把备份工具箱自身的 APK 与私有数据一起打进 tar.gz，接收方可直接安装并导入
  - **一键压缩并分享**：导出后通过 MediaStore 发布到公共 Download 目录，再调用系统分享，QQ 等第三方应用可直接读取
  - **批量导出所选**：多选版本后一次性导出，完成后自动拉起系统多选分享，每个包都自带工具箱
  - **导入兼容**：直接导入别人发来的自包含压缩包的 manifest 结构与 Toolbox 信息，无需手工改包名

- **即时反馈**
  - 点击备份 / 恢复 / 导出 / 导入 / 扫描关联目录后，立即弹出 Snackbar 提示
  - 顶部常驻弹簧动画进度浮层，实时显示阶段、进度百分比与取消按钮
  - 按钮加载态、列表错峰入场、按压回弹，操作不会「点了没反应」

- **体验**
  - YeUI 液态玻璃导航栏、弹簧动效、按压回弹、列表错峰入场
  - 未授权 root 时也能预览应用列表与图标，便于先熟悉界面
  - 兼容 Android 8~17（API 26+），避开 Android 17 已移除的隐藏接口 `IPackageManager.getInstalledPackages(JI)`
  - 支持 KernelSU / Magisk / APatch / 传统 su

## 目录结构

```
app/src/main/kotlin/com/xiaoye/backuptoolkit/
├── core/            # Root 执行、AID/SSAID、路径发现、tar.gz、备份/恢复引擎
├── model/           # 数据模型与 JSON 持久化
├── ui/              # YeUI 界面、动画、ViewModel
└── MainActivity.kt
YeUI/                # YeUI 模块源码（MIT，见 YeUI_LICENSE）
```

## 构建

需要 JDK 17、Android SDK Platform 35、Gradle 8.14.5（仓库自带 wrapper）。

```bash
git clone https://github.com/xiaoye-kotlin/YeBackupToolkit.git
cd YeBackupToolkit
./gradlew assembleDebug
# 输出：app/build/outputs/apk/debug/app-debug.apk
```

安装后请在 KernelSU / Magisk / APatch 中为 `com.xiaoye.backuptoolkit` 授予 root 权限，再进入应用点击「重新检测」。

## 安全说明

- 恢复原 AID 会临时修改 `/data/system/packages.xml` 并重启 `system_server`（**不会重启整机**）；写入前会自动备份，校验失败或超时会自动回滚。
- 使用「恢复原 AID」时请保持电量充足，不要强制关机。
- 备份文件默认位于 `/sdcard/Backups/YeBackupToolkit/AppBackup/<包名>/<版本时间戳>/`，可在设置中修改。
- Keystore 完整快照为高级选项，覆盖 `persistent.sqlite` 会影响其他应用，请谨慎使用。

## 致谢

UI 基于 [xiaoye-kotlin/YeUI](https://github.com/xiaoye-kotlin/YeUI)（MIT License），保留其模块源码与许可证文件。
