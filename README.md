<div align="center">

# 达小助

**课表、成绩、学习通、校历、提醒——一个 App 装下你的升达日常**

面向郑州升达经贸管理学院的校园工具，数据只存本机、纯只读、无广告。
用 Kotlin + Jetpack Compose 原生重写，安装包只有约 2 MB。

[![下载最新版](https://img.shields.io/badge/下载-v2.2.26-green.svg?style=for-the-badge)](https://github.com/JOSNIPER/shengda-daxiaozhu/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg?style=for-the-badge)](LICENSE)

</div>

## 界面一览

| 📅 课表 | 📚 学习通作业 | ⏰ 课前提醒 | 🎨 外观配色 |
| :---: | :---: | :---: | :---: |
| <a href="docs/screenshots/timetable.jpg"><img src="docs/screenshots/timetable.jpg" width="180" alt="课表周视图"></a> | <a href="docs/screenshots/homework.jpg"><img src="docs/screenshots/homework.jpg" width="180" alt="学习通未交作业"></a> | <a href="docs/screenshots/reminder.jpg"><img src="docs/screenshots/reminder.jpg" width="180" alt="课前通知设置"></a> | <a href="docs/screenshots/appearance.jpg"><img src="docs/screenshots/appearance.jpg" width="180" alt="显示设置与主题配色"></a> |
| 周 / 日视图，同步后离线看 | 未交作业按截止时间排 | 提前多久自己定 | 米白默认，多套配色可换 |

---

## 为什么做这个

教务系统要登网页、学习通作业藏得深、课前总忘记带书、课表截图存在相册里翻不到……
达小助把这几件高频小事收进一个 App：**打开就能看，同步一次离线也在，不代替你做任何操作。**

- 🔒 **只存本机**：账号密码加密保存在你的手机里，不上传、不经过我们的服务器；教务与学习通数据直连学校平台。
- 👀 **纯只读**：只读取教务和学习通的公开页面，绝不代替你提交作业、考试或签到。
- ⚡ **快且小**：原生 Compose 渲染，约 2 MB，冷启动秒开，无开屏广告。
- 🎨 **好看又能调**：玻璃质感 + 液态动效，多套配色自由搭配。

---

## 它能做什么

### 📅 课表

周视图 / 日视图双形态，左右滑周，点顶部看校历、跳到任意一周。
课程详情含时间、地点、教师、周次、学分；双击空白格可加自定义日程。
课表字独立三档，全局字号还能跟随系统。

### 📊 成绩

按学期查看，汇总已修 / 总学分；绩点趋势图从大一到大四正序，按分数高低分色。

### 📚 学习通

未交作业、签到活动一站查看，作业按截止时间排序，"紧急 / 较急"标色。
**章节进度一键刷新**，进度数字直接显示在课程列表里；登录学习通后自动刷一次。
内置浏览器可切电脑 / 手机 UA——但不注入外部脚本，不刷课、不代签、不答题。

### ⏰ 课前提醒

课程开始前 N 分钟通知，提前量可选 5 / 10 / 15 / 20 / 30 分钟，权限状态一目了然。

### 🚶 刷步数（Zepp Life / 华米）

手动输入步数一键同步，账号本机加密保存；可设每日定时刷，与手动互不冲突。
协议逆向自开源项目 [mimotion](https://github.com/TonyJiangWJ/mimotion)（TonyJiangWJ），在此致谢。

### 🎨 外观与备份

强调色、表面色独立可调，液态动效可关；整包 JSON 导出 / 导入，换机轻松恢复。

---

## 下载

👉 **[前往 Releases 下载最新版 v2.2.26](https://github.com/JOSNIPER/shengda-daxiaozhu/releases/latest)**（约 2 MB，Android 6.0+）

教务同步需处于校内网络环境；校外可用学校「零信任」VPN（aTrust，`atrust.shengda.edu.cn`）连接后再同步。课表 / 成绩 / 学习通 / 提醒等大部分功能同步一次后即可离线查看。

> 两条版本线包名相同、不能共存；如果装过旧版（1.x WebView 版），请先卸载。

---

## 数据与安全

> 这一节写给关心隐私的同学，以及需要核查的学校老师。

- 🔐 **凭据本机加密**：账号密码、Cookie、个人信息经 AES-256-GCM + Android Keystore 加密后存在手机里，密钥不可导出；没有服务器、没有上传。
- 🏫 **数据直连学校**：教务 / 学习通均直连学校官方平台，不经过作者服务器；App 只读，不代提交作业、考试、签到。
- 🌐 **网络收敛**：只访问 `*.shengda.edu.cn`、`*.chaoxing.com`、华米接口；内置浏览器只加载本校与学习通域名并显示当前域名，其余链接交系统浏览器。
- 📤 **备份脱敏**：导出的备份只含课表 / 待办 / 作息 / 自定义日程，不含姓名、学号、班级，也不含密码。
- 🚫 **无遥测**：没有统计、埋点、崩溃上报；不申请安装未知应用权限。

设计与来源细节见 [`DESIGN.md`](DESIGN.md)。

---

## 两条版本线

| 版本线 | 版本区间 | 技术栈 | 源码目录 | 现状 |
| --- | --- | --- | --- | --- |
| **Kotlin 原生（当前主线）** | 2.0 → **2.2.26** | Jetpack Compose + 玻璃 / 配色体系 | [`app-kt/`](app-kt/) | 持续更新，最新 2.2.26（code 293），约 2 MB（R8） |
| WebView 混合（历史） | 0.1.x → 1.33beta2 | Python 服务 + WebView / Java 壳 | 源码已移除，安装包见 [Releases](https://github.com/JOSNIPER/shengda-daxiaozhu/releases) | 已停止更新，约 566 KB，最轻 |

从 2.0 起界面改为 Compose 原生渲染，不再依赖 WebView 与本地 Python 服务。

> 仓库现仅保留 2.x Kotlin / Compose 主线源码；1.x 历史版源码已从仓库移除，安装包仍保留在 Releases。

---

## 自己构建

`app-kt/` 是完整 Gradle 工程，用 Android Studio 或本机 Gradle 8.6 打开：

```bash
cd app-kt
gradle assembleRelease     # 产物 app/build/outputs/apk/release/app-release.apk
```

需 JDK 17 + Android SDK（compileSdk 34 / minSdk 23 / targetSdk 34）。签名密钥不在仓库内，已开启 R8 代码与资源压缩。

1.x WebView 历史版源码已从仓库移除，安装包仍可在 [Releases](https://github.com/JOSNIPER/shengda-daxiaozhu/releases) 下载。

---

## 项目结构

```
├─ app-kt/         ★ 2.x 主线：Kotlin + Jetpack Compose 原生 App（Gradle 工程）
│  ├─ app/src/main/java/…   31 个 Kotlin 源文件（UI / 网络 / 数据 / 通知）
│  ├─ app/src/main/res/     图标、主题资源
│  └─ app/build.gradle.kts  模块构建配置（R8 已开启）
└─ docs/          界面截图
```

## 参与

欢迎提 issue / PR——功能建议、Bug、配色想法都行。抓包资料、账号、Cookie、真实学号这类信息请勿提交。
如果这个项目对你有用，点个 ⭐ Star 就是最好的支持。

## 许可与参考来源

- [MIT](LICENSE) 许可。当前 **2.x Kotlin / Compose 主线为独立重写**，界面与代码均未沿用航院通；历史 1.x WebView 版基于 [航院通](https://cnb.cool/Hobson2233/hangyuantong)（Hobson，MIT）改造，其版权声明按 MIT 要求保留在 [LICENSE](LICENSE) 中。
- 刷步数模块协议参考 [mimotion](https://github.com/TonyJiangWJ/mimotion)（TonyJiangWJ，MIT），感谢其逆向工作。
- 暖白配色与连续圆角参考 **FlClash** 及 `prism_ui`；早期设计记录随 1.x 源码一并归档，不再随仓库分发。
- 教务系统为青果 KINGOSOFT，认证走 CAS 单点登录；本项目与学校无隶属关系，使用请遵守学校相关规定。
