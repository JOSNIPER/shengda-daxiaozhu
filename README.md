# 达小助

面向**郑州升达经贸管理学院**的校园工具 App：课表、成绩、校历、学习通、提醒，同步一次之后离线可看。

教务系统是青果（KINGOSOFT），走 CAS 单点登录；学习通是泛雅平台。这不是学校官方客户端，只是把本来要一次次打开网页才能看到的东西，收进一个手机上顺手的地方。**纯只读**——不会代替你提交任何教务、考试或签到操作。

## 三条版本线

仓库里并存三代实现，安装包都在 [Releases](https://github.com/JOSNIPER/shengda-daxiaozhu/releases)（当前最新 **2.2.26**）：

| 形态 | 版本区间 | 技术栈 | 源码目录 | 现状 |
| --- | --- | --- | --- | --- |
| ① WebView 混合 | 0.1.x → 1.33beta2 | Python 本地服务 + WebView / Java 壳 | 根目录 `web/`、`android/`、`*.py` | 已停止更新，约 566 KB，最轻 |
| ② Kotlin 原生（无材质） | **2.0.0beta** | Jetpack Compose，无背景材质 | 当年轻量模式的源码快照已不存在，仅保留 APK | 追求「秒启动」，安装包在 Releases |
| ③ Kotlin 原生 + 材质 | 2.0.x → **2.2.26** | Compose + 玻璃 / 配色体系 | [`app-kt/`](app-kt/) | 当前主线，最新 **2.2.26**（code 293），约 2 MB（已开 R8） |

> 从 2.0.0beta 起界面改为 Compose 原生渲染，不再依赖 WebView 与本地 Python 服务；背景材质、动态玻璃与多套配色是在 2.0 正式版更新中才加入的。
>
> 三代**包名相同、不能共存**，装新版前请先卸掉旧版。

---

## 2.x 功能（当前主线）

Kotlin + Jetpack Compose（Material 3）原生重写，全局统一组件风格、玻璃材质与液态切换动效。

### 课表

- **周视图 / 日视图**双形态，整块点击或胶囊切换，带液态滑动动效（可在显示设置关）。
- **左右滑周**、「跳到第几周」底部弹层（默认全展开、已避开系统三导航键）。
- 点顶部周次打开**校历**；「学期设置」里改开学日期，周次自动重算。
- 课程详情：上课时间、地点、教师、周次、学分；双击空白格可新建自定义日程 / 临时事件。
- 课表文字独立三档大小；全局字号可**跟随系统字体大小**，也可关掉手动调小 / 标准 / 大三档。

### 成绩

- 按学期查看，顶部汇总已修学分 / 总学分。
- 绩点趋势图（大一到大四正序）、按分数高低分色。

### 学习通

- 未交作业、签到活动一站查看；作业按截止时间排序，「紧急 / 较急」标色。
- **章节进度**：一键刷新全部课程，进度数字直接显示在课程列表「进入」按钮左边；登录学习通后自动刷一次。
- 内置 WebView 打开课程详情，可一键切换电脑 / 手机 UA；不注入外部脚本，不代替你刷课、签到或答题。

### 通知

- **课前提醒**：课程开始前 N 分钟通知，提前量可选 5 / 10 / 15 / 20 / 30 分钟（[我的 → 课前通知] 独立设置页）。
- 精确闹钟权限、通知权限状态都在同一页查看与开启；未开精确闹钟时会提示可能延迟。

### 刷步数（Zepp Life / 华米）

- 手动输入步数一键同步；账号密码本机加密保存，下次默认带出上次步数。
- 可设每日定时刷（固定或随机时间段），与手动刷互不冲突；华米按较高值计入。
- 独立 StepPage 页面。

### 外观与数据

- 多套配色：强调色、表面色独立可调；主题色覆盖卡片、列表与导航栏的玻璃材质。
- **备份数据与导入**：整包 JSON 导出 / 导入，换机恢复；导入前解析预览。
- 学号密码只存本机（Android Keystore / AES-256-GCM），所有教务、学习通数据直连学校平台。
- 「刷步数」会连接 Zepp Life（华米）——这是本项目唯一访问第三方服务的模块，账号仅用于该同步。

> 2.x 没有应用内在线更新，也不会后台检查或下载；新版本请到 [Releases](https://github.com/JOSNIPER/shengda-daxiaozhu/releases/latest) 查看。

### 2.x 构建

`app-kt/` 是一个完整的 Gradle / Kotlin 工程，用 Android Studio（或本机 Gradle 8.6）打开该目录：

```bash
cd app-kt
gradle assembleRelease     # 产物 app/build/outputs/apk/release/app-release.apk
```

需 JDK 17 + Android SDK（compileSdk 34 / minSdk 23 / targetSdk 34）。签名密钥不在仓库内，产物按惯例放到 `dist/`；已开启 R8 代码与资源压缩。

---

## ① WebView 混合版（历史，止于 1.33beta2）

以下内容只描述 **WebView 版**，不代表 Kotlin 主线的实现。这个形态约 566 KB、最轻，老设备可用 [1.33beta2](https://github.com/JOSNIPER/shengda-daxiaozhu/releases/tag/v1.33-webview-final)；想要 Compose 原生但不加载材质渲染层，用 [2.0.0beta](https://github.com/JOSNIPER/shengda-daxiaozhu/releases/tag/v2.0.0beta)。

### 能做什么

- **课表**：周 / 日视图，5 天或 7 天切换；每次打开回到当天所在周；课块两套配色、深色模式、暖白大圆角。
- **成绩**：按学期查看，汇总已修 / 总学分。
- **我的**：绑定 / 解绑教务账号，学籍信息（学号打码），账号管理、清缓存、界面设置；「检查更新」只是跳 Releases 的说明卡，不提供应用内更新。
- **数据与隐私**：学号密码本机加密，本地接口不返回明文密码；教务数据直连学校系统，不经第三方。

### 跑起来

网页版依赖 Python 3 与 `requests`、`pycryptodome`、`qrcode`（可用 `--no-qr` 关二维码）：

```bash
pip install requests pycryptodome qrcode
python bridge.py --port 8788
```

启动后终端打印电脑和手机各自该打开的地址；手机与电脑需同 Wi-Fi（校园网开了客户端隔离时，用电脑开热点最省事）。`python bridge.py --mock` 走离线 mock。

1.x APK 不用 Gradle，走 `aapt2 → javac → d8 → zipalign → apksigner`，需 JDK 17、build-tools 34、`android.jar` 及自己的签名 keystore：

```bash
python android/build_apk.py --clean           # 正式包：真实教务端点
python android/build_apk.py --clean --debug   # 调试包：连本机离线 mock
```

回归测试：

```bash
python tests/test_w2_kingo.py      # 登录链路（离线 mock）
node tests/parse_check.js          # 课表解析
```

### 1.x 限制

- 考试安排与空闲教室明确不做；智慧门户、一卡通、办事应用未适配。
- 直饮水整块删除（升达不用该平台）。
- `eams.py` / `portal.py` / `notice.py` / `chaoxing.py` 是上游遗留模块，端点指向另一所学校，**不代表升达已接入**。

---

## 项目结构

```
├─ app-kt/         ★ 2.x 主线：Kotlin + Jetpack Compose 原生 App（Gradle 工程）
│  ├─ app/src/main/java/…   31 个 Kotlin 源文件（UI / 网络 / 数据 / 通知）
│  ├─ app/src/main/res/     图标、主题资源
│  └─ app/build.gradle.kts  模块构建配置（R8 已开启）
├─ web/            1.x 界面：原生 HTML / CSS / JS，WebView 直接加载
├─ bridge.py       1.x 网页版本地服务（http.server + 路由）
├─ kingo.py        青果教务取数
├─ config/         升达端点 / 离线 mock 端点
├─ android/        1.x APK 壳：Java + 资源 + 命令行打包脚本
├─ site/           发布页模板
├─ tests/          回归测试与 Python / JS 对拍
└─ docs/           历史设计记录
```

技术栈：**2.x 为 Kotlin + Jetpack Compose（Material 3）原生**；1.x 为 Python 3 + requests（后端）、原生 HTML / CSS / JS（前端）、Java（Android WebView 与 HTTP 桥）。

## 参与

欢迎提 issue / PR。抓包资料、账号、Cookie、真实学号这类信息请勿提交进仓库。

## 许可与参考来源

- 本项目采用 [MIT](LICENSE) 许可；LICENSE 中保留了原作者的版权声明。
- 基于**航院通**（Hobson，MIT，<https://cnb.cool/Hobson2233/hangyuantong>）改造而来，界面骨架、取数层思路与早期设计记录源自该项目。
- 界面暖白配色、连续圆角与 Android 主题图标的实现参考了 **FlClash** 官网及其 `prism_ui`。
- 上游 2887 行设计记录完整归档在 [`docs/legacy-README.md`](docs/legacy-README.md)，仅作方法参考，不是升达的事实。
- 第三方库：[requests](https://github.com/psf/requests)、[PyCryptodome](https://github.com/Legrandin/pycryptodome)、[qrcode](https://github.com/lincolnloop/python-qrcode)。
- 教务系统为青果 KINGOSOFT，认证走 CAS 单点登录；本项目与学校无隶属关系，使用请遵守学校相关规定，风险由使用者自行承担。
