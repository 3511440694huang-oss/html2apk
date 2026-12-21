# HTML2APK v2.0.0 — 手机上把 HTML 打包成 APK 的工具

> 在 Android 设备上**完全离线**地把单个 HTML 文件或整个网页文件夹打包成可安装的 APK。
> 无需电脑、无需 Termux、无需云端构建。

## 本版更新（v2.0.0）

- **前端全量重写为「定稿台」**：冷调描图纸底色 `#F1F4F3`、墨蓝 `#152530`、单一信号色黄绿 `#C9F04E`；serif 标题 + sans 正文 + mono 数据；尺寸线、对位十字、黄绿装订线与勾形签发块构成签名视觉。旧工业复古 UI 的暖纸 `#f0ede4`、橙红 `#e4572e`、Courier 等宽正文、粗黑边硬投影、印章、编号与英文大写小标签全部移除。
- **动效系统**：新增 CSS motion tokens（`--dur-*`、`--ease-out`）与 `ui.js` 表现层 helper；首次加载分段入场、来源分段滑动指示器、可打断的 `details` 高度过渡（展开 320ms / 收起 420ms）、`data-reveal` 面板入场、结果面板错峰入场与勾线描画、按压缩放、日志行入场、页内 Toast、构建中进度轨。`prefers-reduced-motion` 下全量降级；`:focus-visible` 即时可见；不使用 `transition: all`、`ease-in`、`scale(0)` 入场或装饰性循环动画。
- **新启动图标**：`res/drawable/ic_launcher.xml` 重绘为墨蓝底上的一张带折角与两行源文的纸页，右下角由黄绿签发块与墨色勾线封存（与页面品牌标记同一语义）。生成的 APK 默认图标仍由 `ManifestGenerator` 程序化绘制，本版未改。
- **底色与状态栏**：构建器界面底色由 `#f0ede4` 调整为 `#F1F4F3`，同步到 `themes.xml`（窗口/冷启动/闪屏）、`MainActivity.PAPER_COLOR`、CSS `--bg` 与 `<meta name="theme-color">`；沿用 v1.2.1 的 edge-to-edge、透明系统栏与深色状态栏/导航栏图标、安全区与 IME 适配。
- **生成 APK 的兜底色**：`app.js` 传给 `startBuild()` 的 `statusBarColor / navBarColor / backgroundColor` 兜底值由 `#f0ede4` 改为 `#F1F4F3`。产物壳代码本版未改（仍为 1.2.1，`template.dex` 哈希不变、引擎 `VERSION` 仍为 9）；`Config.java` / `BuildConfig2.kt` 中的默认背景值仍为 `#f0ede4`，页面取色与旧配置兼容逻辑不变。
- **文案与表现层钩子**：引擎状态、构建按钮、失败/日志标签等改为中文；Toast 改为页内 `#toast` 优先（仅缺少 `#toast` 时才回退原生 Toast）；新增来源分段同步（`setSource`）、`#dock.is-building`、`details.acc`、`data-reveal` / `.reveal-in` 等钩子，业务逻辑与原生桥契约未变。
- **版本**：构建器 `2.0.0`（versionCode 9）；产物壳 `1.2.1`；引擎资产刷新号 `assets/engine/VERSION` 仍为 9。

设计、动效、组件状态、JS 钩子与验收结果的完整说明见
[`定稿台-v2.0.0.md`](docs/定稿台-v2.0.0.md)。

## 版本历史

| 版本 | 构建器 | 重点 | 文档 |
|---|---|---|---|
| v2.0.0 | 2.0.0 / 9 | 「定稿台」前端重写、动效系统、新启动图标、底色 `#F1F4F3` | [`定稿台-v2.0.0.md`](docs/定稿台-v2.0.0.md) |
| v1.2.1 | 1.2.1 / 8 | 主应用 edge-to-edge/状态栏配色、安全区/IME；生成壳主题取色与动态更新 | [`状态栏全屏与配色修复-v1.2.1.md`](docs/状态栏全屏与配色修复-v1.2.1.md) |
| v1.2.0 | 1.2.0 / 7 | 用户反馈 5 类问题：下载保存、localStorage/表单恢复、文件选择、白屏、构建失败 | [`用户反馈修复说明-v1.2.md`](docs/用户反馈修复说明-v1.2.md) |

v1.2.0 修复的 5 类问题：打包后保存 JSON/文件没反应；输入后刷新即丢、大项目尤其明显；`<input type="file">` 无反应；打包成功但安装后白屏；一直构建失败。

## 功能

- 📄 **两种输入**：单个 HTML 文件 / 文件夹（含 CSS、JS、图片、子目录，保持相对结构）
- 🎯 **入口文件选择**：文件夹里有多个 HTML 时自动列出，默认根目录 `index.html`，可手动切换
- 🎨 **自定义封面图标**：超大图片自动降采样，不会再把构建拖垮
- 🧱 **自包含构建引擎**：PIE `aapt2`（含运行时依赖库）+ 纯 Kotlin zipalign + apksig 签名库 + 固定壳 `classes.dex`
- 💾 **产物保存**：`Download/HTML2APK/<应用名>-v<版本>.apk`（Android 10+ 走 MediaStore，无需存储权限）
- 🚀 **一键安装**：产物支持直接拉起系统安装器
- 🧪 **自检 APK**：`tests/out/html2apk-selftest.apk` 可逐项验证下列能力

## 产物壳（生成的 App）新增能力

| 能力 | 说明 |
|---|---|
| 下载 / 保存文件 | 拦截 `<a download>`、`blob:`、`data:`；分块（256KB）写入 `Download/HTML2APK`，不受 1MB Binder 限制；`showSaveFilePicker` 也做了 polyfill |
| 大容量 localStorage | `Storage.prototype` 代理到原生落盘存储，突破 WebView 5–10MB 配额；首次启动自动迁移旧数据 |
| 文件选择 | `WebChromeClient.onShowFileChooser` + `parseResult`，支持多选与 accept 类型；`showOpenFilePicker` 也可用 |
| 现代网页 | 页面通过虚拟 HTTPS origin（`https://appassets.androidplatform.net`）加载，ES Module / fetch / IndexedDB / 安全上下文都正常，**不再用 `file://`** |
| 子目录入口 | `ht2a.config` 里的 `entryFile` 是相对路径（如 `dist/index.html`），不再只取文件名 |
| 刷新不丢输入 | 刷新时自动恢复表单值（同一进程内，基于 session 存储；重启 App 清空） |
| 白屏诊断 | 页面加载失败 / 404 / 渲染进程崩溃会显示可复制的错误页；调试模式下脚本错误会显示红色横幅 |
| 状态栏 / 导航栏配色 | 状态栏跟随页面 `<meta name="theme-color">`（支持 `prefers-color-scheme` 媒体查询）或页面实际背景色，导航栏跟随页面背景色，均动态更新；图标按底色明暗自动选深/浅色；取不到颜色时回退 `ht2a.config`（壳内默认 `#f0ede4`；v2.0.0 起 Builder 传入 `#F1F4F3`），旧配置仍兼容 |

## 架构

```
┌─ HTML2APK App（com.html2apk.builder）───────────────────┐
│ WebView UI（assets/ui/） ↕ window.html2apk.* JS Bridge  │
│ 原生层：                                                │
│  · FileService    SAF 选择 → work/input + HTML 入口扫描  │
│  · BuildEngine    preflight → aapt2 compile/link →       │
│                   mergeDex → ZipAligner → apksig →      │
│                   MediaStore 发布 → Download/HTML2APK    │
│  · EngineManager  PIE aapt2 + .so 依赖解压/验证           │
└─────────────────────────────────────────────────────────┘
构建产物（每个 APK）：
  assets/ 用户页面 + ht2a.config
  classes.dex  固定壳（MainActivity / AssetServer / Storage /
               FileSaver / Config / Shim）
```

### 关键设计（踩坑记录）

| 问题 | 方案 |
|---|---|
| **Android 10+ 拒绝执行非 PIE ELF**（旧 aapt2/zipalign 报 `unexpected e_type: 2`） | 换用 Termux 构建的 **PIE（ET_DYN）aapt2**；zipalign 彻底移除 |
| aapt2 动态依赖（libprotobuf/absl/libc++_shared/libz/libexpat/libpng/libfmt） | 打包进 `assets/engine/lib/`，首次运行解压到 `filesDir/engine/lib`，子进程用 `LD_LIBRARY_PATH` 加载 |
| Android 15/16 禁止从 app data 执行 ELF | aapt2 放 `jniLibs` → 安装后位于 `applicationInfo.nativeLibraryDir`；`extractNativeLibs=true` |
| Android 11+ 写公共 `Download/` 失败（Scoped Storage） | 构建产物先落 `filesDir/out`（可安装），再用 MediaStore 发布；发布失败不影响安装 |
| targetSdk 30+ 要求 `resources.arsc` 不压缩且 4 字节对齐 | link `-0 arsc`；mergeDex 写 STORED；纯 Kotlin ZipAligner 精确补齐 extra 字段 |
| 旧壳用 `file://` 加载：ES Module / fetch / IndexedDB 均被 CORS/opaque origin 挡住 | 自建 `shouldInterceptRequest` 资源服务器，虚拟 HTTPS origin，字节级注入 shim |
| 旧壳 `ht2a.config` 只写文件名，子目录入口 404 → 白屏 | `entryFile` 写相对路径；构建时扫描候选并由 UI 选择 |
| WebView localStorage 配额约 5–10MB | `Storage.prototype` 方法代理到原生文件存储（每个 key 单独文件 + fsync） |
| blob 下载 `DownloadListener` 拿不到内容 | 注入 JS：拦截 anchor click / `window.open` / `showSaveFilePicker`，分块过桥写 MediaStore |
| 大图标 decode OOM 导致构建失败 | 先读 bounds，按 1024px 降采样；异常回退默认图标 |
| 应用名/版本号含 `&`、引号导致 aapt2 失败 | manifest/strings.xml 分别做 XML / Android string 转义 |
| 主应用顶部留白、状态栏与页面底色割裂（原 `#0B1020` / 黑底，内容不进状态栏） | 显式 edge-to-edge：状态栏透明、API 29+ 导航栏透明（API 26–28 用底色不透明导航栏）；`themes.xml`、窗口、根布局、WebView、冷启动全部用页面底色并设深色系统栏图标；顶部由固定 `.status-shield`（高 = 顶部安全区，底色 = `--bg`）遮盖，顶栏随滚动让位（v2.0.0 底色 `#F1F4F3`，v1.2.1 为 `#f0ede4`） |
| Android WebView 的 `env(safe-area-inset-*)` 不可靠（部分版本恒为 0；部分即使未 edge-to-edge 也返回非 0） | 原生按 `systemBars ∪ displayCutout` 计算安全区，除以 density 换算为 CSS 像素后注入 `--h2a-inset-*`（页面提交可见、加载完成与 insets 变化时刷新）；CSS 以 `var(..., env(...))` 兜底，不再单独依赖 `env()` |
| 主应用 edge-to-edge 后键盘遮挡输入框 / 底部安全区与键盘叠加 | `WindowInsetsCompat.Type.ime()`：键盘弹出时以 `bottomMargin` 在原生层收窄 WebView（物理 px），底部 CSS 变量置 0 防叠加；约 180ms 后把焦点输入框滚动到可视区；API < 30 额外清掉 legacy `systemWindowInsets` 中的键盘高度 |
| 旧 UI 工业复古设计过时、缺少完整动效系统（v2.0.0） | 前端全量重写为「定稿台」：颜色/字体/圆角/动效全部进 `:root` tokens，系统字体零请求；动效由 CSS + `ui.js`（`details.acc` 高度过渡、`data-reveal` 入场）实现；`prefers-reduced-motion` 全量降级；旧类/旧色/等宽正文/印章/编号/英文大写小标签全部移除（详见 [`定稿台-v2.0.0.md`](docs/定稿台-v2.0.0.md)） |
| `details` 展开/收起直接跳变（v2.0.0） | `ui.js` 用 WAAPI 对 `.acc-body` 高度做展开 320ms / 收起 420ms 过渡（可打断；外部把 `open` 置 false 时清理 inline 高度）；`prefers-reduced-motion` 或不支持 WAAPI 时保留原生 `details` 即时展开 |
| 生成 APK 状态栏固定 `#111111`、不跟随页面 | Builder 默认不再写死颜色；壳启动时预读入口 HTML 前 64 KB 的 `theme-color` 作首帧色；shim 监听 meta / 页面背景 / `prefers-color-scheme`，100ms 防抖后经严格 `#RRGGBB` 桥回传；导航栏统一跟随页面背景色（与手势导航窗口背景一致） |
| 状态栏/导航栏图标明暗误判 | 按 sRGB 线性化后的相对亮度决定（阈值 0.179，取黑/白图标中对比度更高者）；API 24–25 无 `LIGHT_NAVIGATION_BAR`，浅色导航栏自动压暗约 35% 保证白色按键可读 |
| Android 15/16 起对更高 targetSdk 强制 edge-to-edge | 本版构建器 targetSdk 34、产物壳 targetSdk 33，均不触发强制（强制条件为 targetSdk 35+；Android 16 起 targetSdk 36 无法 opt-out）；主应用仍主动实现 edge-to-edge，并把挖孔模式设为 `always`（API 30+）以兼容未来 targetSdk 提升 |
| `pm install -r` 后残留旧引擎资产 | `assets/engine/VERSION` 不一致时全量刷新（当前 v9） |
| 内置 keystore 的 PKCS12 在部分 ROM 不可用 | 打包 PKCS8 DER 私钥 + X.509 DER 证书，运行时直接构建 |

## 目录结构

```
html2apk/
├── app/                           # App 本体（Kotlin，AGP 8.8.2，minSdk 26 / target 34）
│   ├── src/main/
│   │   ├── java/com/html2apk/builder/
│   │   │   ├── MainActivity.kt          # WebView 壳 + JS Bridge + edge-to-edge/安全区/IME
│   │   │   ├── engine/
│   │   │   │   ├── EngineManager.kt     # 引擎资产/PIE aapt2 执行/LD_LIBRARY_PATH
│   │   │   │   ├── BuildEngine.kt       # 构建流水线 + 日志 + MediaStore 发布
│   │   │   │   ├── ZipAligner.kt        # 纯 Java/Kotlin zipalign
│   │   │   │   ├── ManifestGenerator.kt # manifest/res/图标
│   │   │   │   └── ApkSignerRunner.kt   # apksig v2/v3
│   │   │   ├── file/FileService.kt      # SAF 拷贝 + 入口扫描
│   │   │   └── install/ApkInstaller.kt
│   │   ├── assets/
│   │   │   ├── ui/                      # 定稿台 UI（index.html / app.css / app.js / ui.js）
│   │   │   └── engine/                  # android.jar / template.dex / lib/*.so / VERSION
│   │   ├── res/values/themes.xml      # 页面底色 #F1F4F3 窗口/闪屏、深色系统栏图标
│   │   ├── res/drawable/ic_launcher.xml # 定稿台启动图标（纸页 + 黄绿签发勾）
│   │   ├── jniLibs/arm64-v8a/libaapt2.so
│   │   └── res/raw/release_{key,cert}
│   └── libs/apksig-8.5.2.jar
├── shell-tpl/                     # 产物壳（Java 8）
│   ├── src/com/html2apk/shell/
│   │   ├── MainActivity.java      # WebView/下载/文件选择/错误页/全屏视频/系统栏取色
│   │   ├── AssetServer.java       # 虚拟 HTTPS 资源服务器 + shim 注入
│   │   ├── Storage.java           # 大容量 localStorage 后端
│   │   ├── FileSaver.java         # 分块写 MediaStore / 旧版下载目录
│   │   ├── Config.java            # ht2a.config（颜色留空 = 跟随页面）
│   │   └── shim.js                # 注入脚本（下载/存储/表单/诊断/主题取色上报）
│   ├── gen-shim.py                # shim.js → Shim.java（构建时生成）
│   └── build-dex.sh               # javac + d8
├── tools/                         # 本地构建/测试脚本（无需 adb）
│   ├── build-shell-dex.sh
│   ├── build-test-apk.sh
│   ├── prepare-aapt2.sh
│   └── ZipAlign.java
├── tests/
│   ├── fixtures/                  # save-json / file-input / big-storage / esm / nested / blank / theme-color
│   ├── fixtures/selftest/         # 汇总自检页（index.html）
│   ├── shim-test.js               # Node 单测：存储/下载/FS API/表单恢复
│   ├── verify-apk.py              # APK 静态校验
│   └── out/html2apk-selftest.apk  # 可安装自检 APK
├── docs/                          # 版本说明（v1.2 用户反馈 / v1.2.1 状态栏配色 / v2.0.0 定稿台）
├── build-tools/collect-engine.sh  # 采集引擎资产（开发期）
└── README.md
```

## 开发期构建

在本机（已装 JDK17 / Gradle / Android SDK）上：

```bash
cd /storage/emulated/0/WORK/01-开发项目/HTML2APK

# 1) 重新生成产物壳 classes.dex（改了 shell-tpl 后必须）
JAVA_HOME=/data/data/com.dsharnessmobile.shell/files/usr/lib/jvm/java-17-openjdk \
  bash shell-tpl/build-dex.sh \
  /storage/emulated/0/WORK/02-工具链/android-sdk/platforms/android-36/android.jar \
  /storage/emulated/0/WORK/02-工具链/android-sdk/build-tools/35.0.0/d8

# 2) 同步到引擎资产；壳/模板变化时把 VERSION +1（当前为 9；v2.0.0 未改壳，无需递增）
cp shell-tpl/out/classes.dex app/src/main/assets/engine/template.dex
printf '9\n' > app/src/main/assets/engine/VERSION

# 3) 构建 App 本体（aapt2 必须是 PIE，且文件名必须以 aapt2 结尾；
#    LD_LIBRARY_PATH 指向 aapt2 依赖库）
JAVA_HOME=... GRADLE_USER_HOME=... LD_LIBRARY_PATH=... \
  bash .../gradle-8.11.1/bin/gradle --no-daemon \
  -Pandroid.aapt2FromMavenOverride=/path/to/aapt2 \
  :app:assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

> 本仓库的开发环境还提供了 `tools/build-shell-dex.sh`（自动生成 Shim.java）和
> `tools/build-test-apk.sh`（不依赖 Gradle/adb，直接产出并签名测试 APK）。

## 测试

```bash
# 产物壳 JS 逻辑单测（Node，无需设备）
node tests/shim-test.js

# 构建一个测试产物 APK（含新壳 + 指定 assets）
bash tools/build-test-apk.sh com.html2apk.selftest \
  tests/fixtures/selftest shell-tpl/test/res tests/out/html2apk-selftest.apk

# 静态校验：包名/入口/arsc 对齐/签名/壳 dex/aapt2 ET_DYN
python3 tests/verify-apk.py tests/out/html2apk-selftest.apk

# v1.2.1：构建状态栏/主题取色测试页（fixture 内的 ht2a.config 故意保留 #111111 作兜底验证）
bash tools/build-test-apk.sh com.html2apk.fixture.theme_color \
  tests/fixtures/theme-color shell-tpl/test/res tests/out/com.html2apk.fixture.theme_color.apk
python3 tests/verify-apk.py tests/out/com.html2apk.fixture.theme_color.apk
```

> `tests/out/` 中已有的 APK 可能由较早的壳构建；需要验证最新壳时先按上述命令重新构建。
> 本仓库的静态校验不安装/运行 APK，真机项见下一节与 `docs/状态栏全屏与配色修复-v1.2.1.md`。
> 若开发机缺少脚本默认的 JDK 路径，可用环境变量 `H2A_JDK`（或 `H2A_JAVA`）指向可用的 JDK 17，
> 必要时用 `H2A_APKSIGNER_JAR` 覆盖 `apksigner.jar` 路径。

v2.0.0 前端验收由独立 QA 台架完成（无头 Chromium + CDP + 原生桥桩）：
**40 项检查，PASS 37 / FAIL 0 / WARN 1 / INFO 2**（唯一 WARN 为 B17：键盘收窄瞬间聚焦输入的自动可见性，
CDP 模拟、需真机复核；原生 `MainActivity` 已有聚焦输入滚动兜底）。
构建器 Release APK 见 `app/build/outputs/apk/release/app-release.apk`
（31,544,258 bytes，SHA-256 `50fbf5a8816f4a6a3711754338eddafd7c2c0b7edd8a6014f78a8ef432ced22c`）；
项目根 `HTML2APK-v2.0.0.apk` 为同哈希副本。**未进行真机安装/运行验证。**

## 使用

1. 安装新的 `app/build/outputs/apk/release/app-release.apk`（或 debug 版）；本版 v2.0.0 的 Release 构建另存于项目根 `HTML2APK-v2.0.0.apk`。
2. 选择「HTML 文件」或「文件夹」；多个 HTML 时在「入口文件」里确认入口。
3. 填应用名称（必填）、包名、版本；可选封面图标；高级选项可开「调试模式」、选「屏幕方向」。
4. 点底部「生成 APK」→ 实时日志 → 成功后 APK 在 `Download/HTML2APK/`，也可直接安装。
5. 如果构建失败，点「复制日志」把完整日志发给开发者；日志同时保存在
   `files/out/build-last.log`（App 私有目录）和结果面板中。

### 验证历史问题是否修复

安装 `tests/out/html2apk-selftest.apk`，依次点击：

| 页面 | 预期 |
|---|---|
| 保存 JSON | 点按钮后显示已保存，文件出现在 `Download/HTML2APK/` |
| 文件选择 | 点按钮弹出系统文件选择器，选完显示文件名/大小/内容 |
| 8MB 存储 | 写入 8MB → 刷新 → 仍显示 PASS（旧壳会 QuotaExceeded） |
| ES Module | 显示 module + fetch 均 OK（旧壳白屏） |
| 子目录入口 | 显示 nested entry ok（旧壳 404 白屏） |
| 空白页 | 显示“空白页面”诊断横幅，可关闭 |

### 验证状态栏与主题取色（v1.2.1 起，真机手工项）

本版未在真机上执行以下项目；步骤与期望行为供验收使用（详细矩阵见
`docs/状态栏全屏与配色修复-v1.2.1.md`）：

1. 按「测试」一节构建并安装 `com.html2apk.fixture.theme_color`；
2. 冷启动与浅色页面：状态栏/导航栏为页面 `theme-color`（`#f5f7fa`），状态栏与导航栏图标为深色；
3. 点「切换 浅色 / 深色」：状态栏/导航栏变为 `#101418`，图标变为浅色；
4. 切换系统深色模式：`prefers-color-scheme` 对应的 `theme-color` 生效；
5. 点「临时清空 html/body 背景」：页面无可用颜色，状态栏/导航栏回退到 fixture 配置中的 `#111111`；
6. 主应用（HTML2APK 本体）：状态栏区域为页面底色（v2.0.0 为 `#F1F4F3`）且无额外留白，滚动内容不会从状态栏区域透出（固定 `.status-shield` 遮罩）；深色系统模式下仍为浅底 + 深色图标；旋转、分屏、三键/手势导航切换、软键盘弹出后布局与安全区不重叠。

### 验证定稿台界面（v2.0.0）

- 独立 QA 台架使用无头 Chromium + 原生 CDP，直接运行 `index.html` + `ui.js` + `app.js`，以桩替代 10 个原生桥方法；
  覆盖 393×852、320×700、852×393 与 393×420 键盘收窄、安全区 top 28/bottom 24、`prefers-reduced-motion`，
  共 10 组场景（main / folder / failure / fault / narrow / landscape / safearea / reduced / options / keyboard）。
- 最终结果（40 项检查）：**PASS 37 / FAIL 0 / WARN 1 / INFO 2**；唯一 WARN 为 B17 键盘收窄瞬间的聚焦可见性
  （CDP 模拟，需真机复核；原生 `MainActivity` 已有 `focusScrollRunnable.scrollIntoView` 兜底）。
- 其余核对：运行时错误 0、对比度检查全部 ≥4.5:1（最小 5.02:1）、55 个去重可点元素全部 ≥48px、
  320/393/852 无横向溢出、reduce 下动画/形变/过渡归零、旧 UI 痕迹与旧色板 0 命中、BRIEF + CONTRACT-v2 钩子全通过。
- 结果、截图与视觉复核详见 [`定稿台-v2.0.0.md`](docs/定稿台-v2.0.0.md)；**不代表真机 Android WebView 已验收**。

以下为 2 张精选截图（其余见文档与 `docs/screenshots/`）。
**均为无头 Chromium 台架渲染，模拟安全区 top 28px / bottom 24px，非真机截图。**

![定稿台首屏：引擎就绪](docs/screenshots/v2-main.png)

![构建成功：结果面板与读数表](docs/screenshots/v2-result.png)

## 已知限制

- **仅 arm64 设备**：引擎 aapt2 只有 arm64-v8a 版本。
- **localStorage 直接属性访问**：`localStorage.setItem/getItem` 已无配额；但
  `localStorage.foo = '...'` / `localStorage['foo']` 是 WebView 的 exotic 属性，
  无法被 JS 拦截，超过 5MB 时仍可能失败。建议页面改用
  `localStorage.setItem('foo', ...)` 或 `HT2A_WEB.storage.set('foo', ...)`。
- 页面若注册 **Service Worker**，其请求可能绕过资源拦截；当前不保证可用。
- `webkitdirectory`（选择整个目录）WebView 不支持，会退化为普通文件选择。
  `showOpenFilePicker` 单文件上限 32MB（过桥 base64 的内存保护）。
- 默认内置签名密钥仅适合个人分发；自定义密钥导入尚未实现。
- 产物 minSdk 24（Android 7.0+）；构建器 minSdk 26。
- 自检 APK 与测试夹具使用 debug 签名，仅用于验证。
- **状态栏主题取色（产物壳）**：
  - 只识别 `theme-color` 与纯色背景；CSS 渐变、背景图片、Canvas/WebGL、纯透明背景等无法还原时会回退到兜底背景（壳内默认 `#f0ede4`；v2.0.0 起 Builder 传入 `#F1F4F3`；旧 `ht2a.config` 中显式配置的 `backgroundColor` 仍生效）。
  - `theme-color` 支持 `#rgb` / `#rgba` / `#rrggbb` / `#rrggbbaa` / `rgb()` / `rgba()`；命名色、`hsl()` 等会被忽略。
  - 动态更新覆盖 `meta` 改动、`html`/`body` 的 class/style 变化与系统深浅色切换；不监听外部样式表（`<link>`）替换或 `<style>` 文本变化。
  - 首帧预读只读取入口 HTML 前 64 KB，且只匹配 `prefers-color-scheme`；暗色页面冷启动仍可能出现一次浅→深过渡。
  - 导航栏统一使用页面背景色，旧配置里的 `navBarColor` 仍被解析，但不再单独决定导航栏颜色。
- **Android 版本**：构建器 targetSdk 34、产物壳 targetSdk 33，均不触发 Android 15/16/17 对 targetSdk 35+ 的强制 edge-to-edge；主应用自行开启 edge-to-edge。Android 10–14 的手势导航由系统绘制导航栏（通常显示窗口背景），部分 ROM/版本会忽略 `setNavigationBarColor` 与浅色/深色图标设置，属平台限制。
- **API 24–25（产物壳）**：没有深色导航栏图标能力，浅色导航栏颜色会被压暗约 35% 以保证白色按键可读。
- **API < 30 的键盘处理路径**（清除 legacy IME inset + 原生收窄 WebView）尚未在真机验证。
- 主应用 UI 固定为浅色 `#F1F4F3` 底，不随系统深色模式切换；其状态栏/导航栏图标固定为深色。
- **定稿台前端（v2.0.0）**：
  - 标题的 serif 字体取自系统（`Noto Serif CJK SC` / `Noto Serif SC` / Georgia 等）；设备缺少中文衬线字体时回退到系统默认字体，字号与字重仍成立，编辑感会减弱。
  - `details` 高度过渡依赖 Web Animations API；旧 WebView 或 `prefers-reduced-motion` 下退回原生 `details` 的即时展开/收起（内容仍完整可用）。
  - 键盘收窄瞬间，聚焦输入框可能不自动滚入可视区（QA B17，CDP 模拟；真机 WebView/IME 行为可能不同，原生 `MainActivity` 在 `onApplyWindowInsets` 中已有 `focusScrollRunnable.scrollIntoView` 兜底）；若真机仍复现，可在 `app.js` 监听 `resize`/`visualViewport` 滚动聚焦控件或为输入添加 `scroll-margin-bottom`。
  - 结果读数中的长绝对路径按字符折行、构建开始后页面不自动滚到构建记录，是已知的非阻塞体验项（详见文档 §7.3、§8）。
  - 顶部淡网格使用 `mask-image` 渐隐；不支持该属性的旧内核会显示整屏淡网格（仍然很淡，不影响阅读）。
  - 本版只重写主应用前端、主题底色与启动图标；生成的产物壳/构建引擎未改，`Config.java` / `BuildConfig2.kt` 的默认背景仍是 `#f0ede4`（新构建由 Builder 显式传入 `#F1F4F3`），v1.2.1 中生成壳的已知限制继续适用。
  - 前端验收为无头 Chromium + 原生桥桩的自动化/静态检查，**未在真机 Android WebView 上验证**；顶部安全区、软键盘、性能与真实系统栏表现以真机为准。

## 相关文档

- [`docs/定稿台-v2.0.0.md`](docs/定稿台-v2.0.0.md)：v2.0.0 前端重写（定稿台）的设计方向、tokens/字体/签名元素、组件与全状态、动效系统、无障碍与安全区、JS 钩子、验收结果、已知限制与版本变更。
- [`docs/状态栏全屏与配色修复-v1.2.1.md`](docs/状态栏全屏与配色修复-v1.2.1.md)：v1.2.1 主应用全屏/状态栏与生成壳主题取色的根因、改动、验收矩阵与已知限制。
- `docs/用户反馈修复说明-v1.2.md`：逐条回应用户评论（v1.2.0，可直接发给用户）。
- `tools/README.md`：本地测试脚本与手动验收清单。
