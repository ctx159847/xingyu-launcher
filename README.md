![设置页](screenshots/settings.png) ![深空桌面](screenshots/home-esports.png) ![樱花桌面](screenshots/home-sakura.png) ![星屿AI](screenshots/ai.png) ![应用抽屉](screenshots/drawer.jpg)

# 星屿桌面 (Xingyu Launcher)

用 AI 做的 Android 手机桌面软件，当前版本 **1.37.0**。

## 功能

- 自定义桌面：应用抽屉、图标选择、桌面皮肤/主题、壁纸
- 桌面小组件：时钟、便签、性能监控（Perf HUD）、音乐感知
- AI 角色陪伴：AI 对话（需自备 API Key，在设置中填写）、本地大脑、角色问候生成、桌宠
- 游戏中心：街机模式、游戏统计
- 画中画（PiP）卡片、主页切换、系统栏定制

## 结构

- `src/com/bai/handheldreplica/` — Java 源码（31 个文件）
- `build_apk.ps1` — Windows 构建脚本（apktool + apksigner，签名密码走环境变量 `XINGYU_KS_PASS`）
- `release/` — 最新 APK

## 下载

见 Releases：v1.37.0 `XingyuLauncher-1.37.0.apk`
