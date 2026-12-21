package com.html2apk.builder

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.html2apk.builder.engine.BuildConfig2
import com.html2apk.builder.engine.BuildEngine
import com.html2apk.builder.engine.EngineManager
import com.html2apk.builder.engine.ManifestGenerator
import com.html2apk.builder.file.FileService
import com.html2apk.builder.install.ApkInstaller
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

@SuppressLint("SetJavaScriptEnabled")
class MainActivity : Activity() {

    private lateinit var webView: WebView
    private lateinit var rootView: FrameLayout
    private lateinit var engineManager: EngineManager
    private var lastApkPath: String? = null
    private var lastPublicPath: String? = null
    private var isBuilding = false
    private var pendingPickCallback: String? = null

    // Edge-to-edge：页面就绪状态与最近一次注入给 Web 的安全区（px）
    private var pageReady = false
    private var lastInsetLeft = -1
    private var lastInsetTop = -1
    private var lastInsetRight = -1
    private var lastInsetBottom = -1
    private var lastImeBottom = 0
    private var lastInjectedJs = ""
    private val mainHandler = Handler(Looper.getMainLooper())

    /** 键盘弹出后把聚焦的输入框滚进 WebView 可视区（原生收窄 WebView 后兜底） */
    private val focusScrollRunnable = Runnable {
        if (!::webView.isInitialized || !pageReady || isFinishing || isDestroyed) return@Runnable
        evalJs(
            "(function(){try{var el=document.activeElement;if(!el)return;" +
                "var t=el.tagName;" +
                "if(t==='INPUT'||t==='TEXTAREA'||t==='SELECT'||el.isContentEditable){" +
                "try{el.scrollIntoView({block:'center',inline:'nearest'});}" +
                "catch(e1){try{el.scrollIntoView();}catch(e2){}}" +
                "}}catch(e){}})();"
        )
    }

    companion object {
        private const val REQ_PICK_HTML = 1001
        private const val REQ_PICK_FOLDER = 1002
        private const val REQ_INSTALL_PERM = 1003
        private const val REQ_PICK_ICON = 1004
        private const val REQ_STORAGE_PERM = 1005
        private const val DEFAULT_CALLBACK = "onPickResult"
        private const val PAPER_COLOR = 0xFFF1F4F3.toInt()
        private const val IME_SCROLL_DELAY_MS = 180L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 先开启 edge-to-edge：状态栏/导航栏透明，内容延伸到系统栏后面
        applyEdgeToEdgeWindow()
        engineManager = EngineManager(this)

        webView = WebView(this)
        webView.setBackgroundColor(PAPER_COLOR)
        val s = webView.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.allowFileAccess = true
        s.allowContentAccess = true
        s.allowFileAccessFromFileURLs = true
        s.allowUniversalAccessFromFileURLs = true
        s.setSupportZoom(false)
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.cacheMode = WebSettings.LOAD_DEFAULT
        s.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest): Boolean {
                val url = request.url?.toString() ?: return false
                return !(url.startsWith("file:///android_asset/ui/") || url.startsWith("about:"))
            }

            @Deprecated("deprecated in API 24")
            override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                if (url == null) return false
                return !(url.startsWith("file:///android_asset/ui/") || url.startsWith("about:"))
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                pageReady = false
                lastInjectedJs = ""
                mainHandler.removeCallbacks(focusScrollRunnable)
            }

            // DOM 已提交（通常早于首帧绘制）：尽早注入安全区，避免顶栏先跳一下
            override fun onPageCommitVisible(view: WebView?, url: String?) {
                super.onPageCommitVisible(view, url)
                onPageReady()
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                onPageReady()
            }
        }
        webView.webChromeClient = WebChromeClient()
        webView.addJavascriptInterface(Bridge(), "html2apk")

        // 根布局用纸色铺满整屏：状态栏/导航栏/挖孔/键盘后面露出的都是纸色
        rootView = FrameLayout(this).apply {
            setBackgroundColor(PAPER_COLOR)
            addView(webView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }
        setContentView(rootView)
        applySystemBarAppearance()
        installWindowInsetsListener()
        ViewCompat.requestApplyInsets(rootView)

        // UI 资产升级后清除 WebView 缓存，避免加载旧版界面
        webView.clearCache(true)
        webView.loadUrl("file:///android_asset/ui/index.html")

        // API 24-28 需要写公共下载目录的权限；29+ 走 MediaStore 不需要
        if (Build.VERSION.SDK_INT <= 28 &&
            checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            try {
                requestPermissions(
                    arrayOf(android.Manifest.permission.WRITE_EXTERNAL_STORAGE), REQ_STORAGE_PERM
                )
            } catch (_: Exception) {
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 旋转 / 分屏 / 导航模式变化：重新取一次 insets，重算安全区
        if (::rootView.isInitialized) {
            applySystemBarAppearance()
            rootView.post { ViewCompat.requestApplyInsets(rootView) }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_STORAGE_PERM) {
            if (grantResults.isEmpty() ||
                grantResults[0] != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                toastMsg("未授予存储权限：APK 会保存在应用内，仍可直接安装")
            }
        }
    }

    /* ------------------------------------------------------------------ */
    /* 选择文件 / 文件夹                                                    */
    /* ------------------------------------------------------------------ */

    private fun safeCallback(name: String?): String {
        return if (name != null && name.matches(Regex("^[A-Za-z_$][A-Za-z0-9_$]*$"))) name else DEFAULT_CALLBACK
    }

    private fun handlePick(uri: Uri, kind: String, callback: String?) {
        toastMsg(if (kind == "folder") "正在读取文件夹…" else "正在读取文件…")
        Thread {
            val copy = try {
                if (kind == "folder") FileService.copyTreeToBuildDir(this, uri)
                else FileService.copySingleToBuildDir(this, uri)
            } catch (e: Exception) {
                FileService.CopyResult(null, error = "读取失败: ${e.message}")
            }
            val path = copy.path
            var meta = ""
            if (!path.isNullOrBlank()) {
                val info = try {
                    FileService.describe(this, path, kind)
                } catch (e: Exception) {
                    FileService.PickInfo(path, kind, emptyList(), "index.html", listOf("扫描入口失败: ${e.message}"))
                }
                val warnings = ArrayList(info.warnings)
                if (copy.error.isNotBlank()) warnings.add(copy.error)
                meta = try {
                    val o = JSONObject()
                    o.put("path", path)
                    o.put("kind", kind)
                    o.put("defaultEntry", info.defaultEntry)
                    o.put("htmlFiles", JSONArray(info.htmlFiles))
                    o.put("warnings", JSONArray(warnings))
                    o.toString()
                } catch (e: Exception) {
                    ""
                }
            }
            val err = copy.error
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (!path.isNullOrBlank()) {
                    val cb = safeCallback(callback)
                    evalJs("window.$cb && window.$cb(${JSONObject.quote(path)}, ${JSONObject.quote(meta)})")
                } else {
                    if (err.isNotBlank()) toastMsg(err)
                    val cb = safeCallback(callback)
                    evalJs("window.$cb && window.$cb('')")
                }
            }
        }.start()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_INSTALL_PERM) return
        val cb = pendingPickCallback
        pendingPickCallback = null
        if (resultCode != RESULT_OK || data?.data == null) {
            if (cb != null) evalJs("window.$cb && window.$cb('')")
            return
        }
        val uri = data.data!!
        when (requestCode) {
            REQ_PICK_HTML -> handlePick(uri, "file", cb)
            REQ_PICK_FOLDER -> handlePick(uri, "folder", cb)
            REQ_PICK_ICON -> {
                val iconPath = FileService.copyIconToBuildDir(this, uri)
                val preview = iconPath?.let { ManifestGenerator.makePreviewDataUri(it) }
                if (cb != null) {
                    evalJs("window.$cb && window.$cb(${JSONObject.quote(iconPath ?: "")}, ${JSONObject.quote(preview ?: "")})")
                }
            }
        }
    }

    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(focusScrollRunnable)
        try {
            if (::webView.isInitialized) webView.destroy()
        } catch (_: Exception) {}
        super.onDestroy()
    }

    /** JS 桥：window.html2apk.* */
    inner class Bridge {
        @JavascriptInterface
        fun pickHtmlFile(callback: String) {
            runOnUiThread {
                pendingPickCallback = safeCallback(callback)
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(
                        Intent.EXTRA_MIME_TYPES,
                        arrayOf("text/html", "application/xhtml+xml", "text/plain", "application/octet-stream")
                    )
                }
                try {
                    startActivityForResult(intent, REQ_PICK_HTML)
                } catch (e: Exception) {
                    pendingPickCallback = null
                    toastMsg("无法打开文件选择器: ${e.message}")
                }
            }
        }

        @JavascriptInterface
        fun pickFolder(callback: String) {
            runOnUiThread {
                pendingPickCallback = safeCallback(callback)
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
                    putExtra("android.content.extra.SHOW_ADVANCED", true)
                }
                try {
                    startActivityForResult(intent, REQ_PICK_FOLDER)
                } catch (e: Exception) {
                    pendingPickCallback = null
                    toastMsg("无法打开文件夹选择器: ${e.message}")
                }
            }
        }

        @JavascriptInterface
        fun pickIcon(callback: String) {
            runOnUiThread {
                pendingPickCallback = safeCallback(callback)
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*"))
                }
                try {
                    startActivityForResult(intent, REQ_PICK_ICON)
                } catch (e: Exception) {
                    pendingPickCallback = null
                    toastMsg("无法打开图片选择器: ${e.message}")
                }
            }
        }

        @JavascriptInterface
        fun startBuild(configJson: String) {
            if (isBuilding) {
                toastMsg("正在构建中，请稍候")
                return
            }
            val cfg = try {
                BuildConfig2.fromJson(configJson)
            } catch (e: Exception) {
                toastMsg("配置解析失败: ${e.message}")
                return
            }
            if (cfg.appName.isBlank()) {
                toastMsg("请填写应用名称")
                return
            }
            if (cfg.appName.length > 60) {
                toastMsg("应用名称太长（最多 60 字）")
                return
            }
            if (!cfg.packageName.matches(Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$"))) {
                toastMsg("包名格式不正确（如 com.example.app）")
                return
            }
            if (cfg.inputDir.isBlank() || !File(cfg.inputDir).exists()) {
                toastMsg("输入文件已失效，请重新选择 HTML/文件夹")
                return
            }
            if (cfg.entryFile.contains("..")) {
                toastMsg("入口路径不合法")
                return
            }
            isBuilding = true
            Thread {
                val result = BuildEngine.build(this@MainActivity, engineManager, cfg) { step, msg ->
                    runOnUiThread {
                        evalJs(
                            "window.onBuildProgress && window.onBuildProgress(" +
                                "${JSONObject.quote(step)}, ${JSONObject.quote(msg)})"
                        )
                    }
                }
                runOnUiThread {
                    isBuilding = false
                    when (result) {
                        is BuildEngine.Result.Success -> {
                            lastApkPath = result.apkPath
                            lastPublicPath = result.publicPath
                            val o = JSONObject()
                            o.put("apkPath", result.apkPath)
                            o.put("sizeLabel", result.sizeLabel)
                            o.put("publicPath", result.publicPath)
                            o.put("publicUri", result.publicUri ?: "")
                            o.put("warning", result.warning)
                            o.put("durationMs", result.durationMs)
                            o.put("logPath", result.logPath)
                            evalJs(
                                "window.onBuildDone && window.onBuildDone(${JSONObject.quote(o.toString())})"
                            )
                        }
                        is BuildEngine.Result.Failure -> {
                            val d = JSONObject()
                            d.put("hint", result.hint)
                            d.put("log", result.log)
                            d.put("logPath", result.logPath ?: "")
                            evalJs(
                                "window.onBuildError && window.onBuildError(" +
                                    "${JSONObject.quote(result.message)}, ${JSONObject.quote(d.toString())})"
                            )
                        }
                    }
                }
            }.start()
        }

        @JavascriptInterface
        fun installApk() {
            val path = lastApkPath ?: run {
                toastMsg("还没有可安装的 APK")
                return
            }
            runOnUiThread {
                if (!File(path).isFile) {
                    toastMsg("APK 文件已不存在，请重新构建")
                    return@runOnUiThread
                }
                if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
                    toastMsg("请先允许安装未知应用")
                    try {
                        startActivityForResult(
                            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")),
                            REQ_INSTALL_PERM
                        )
                    } catch (e: Exception) {
                        toastMsg("无法打开安装权限设置")
                    }
                    return@runOnUiThread
                }
                val ok = ApkInstaller.install(this@MainActivity, path)
                if (!ok) toastMsg("安装失败，APK 位于: $path")
            }
        }

        @JavascriptInterface
        fun openApkFolder() {
            runOnUiThread {
                lastPublicPath?.let { toastMsg(it) }
                ApkInstaller.openDownloads(this@MainActivity)
            }
        }

        @JavascriptInterface
        fun getEngineStatus(): String {
            return try {
                val st = engineManager.status()
                val o = JSONObject()
                o.put("ready", st.ready)
                o.put("aapt2Version", st.aapt2Version)
                o.put("libCount", st.libCount)
                o.put("engineVersion", st.engineVersion)
                o.put("error", st.error)
                o.put("hint", st.hint)
                o.put("dir", engineManager.engineDir.absolutePath)
                o.toString()
            } catch (e: Exception) {
                "{\"ready\":false,\"error\":${JSONObject.quote(e.message ?: "引擎检查异常")}}"
            }
        }

        @JavascriptInterface
        fun getDownloadDir(): String {
            return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                .absolutePath + "/HTML2APK"
        }

        @JavascriptInterface
        fun copyText(text: String) {
            val s = text
            runOnUiThread {
                try {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    cm?.setPrimaryClip(ClipData.newPlainText("HTML2APK", s))
                    Toast.makeText(this@MainActivity, "已复制", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    toastMsg("复制失败")
                }
            }
        }

        @JavascriptInterface
        fun toast(msg: String) {
            toastMsg(msg)
        }
    }

    /* ------------------------------------------------------------------ */
    /* Edge-to-edge：窗口 / 系统栏 / 安全区（CSS 变量）/ IME                   */
    /* ------------------------------------------------------------------ */

    @Suppress("DEPRECATION")
    private fun applyEdgeToEdgeWindow() {
        // 所有受支持版本（minSdk 26）都显式开启 edge-to-edge，行为一致
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        // API 29+ 导航栏可可靠透明（并关闭对比蒙层）；26-28 透明导航栏会被系统加蒙层，
        // 用不透明纸色导航栏 + 深色图标更稳（内容虽在其后，但被导航栏纸色盖住）
        window.navigationBarColor =
            if (Build.VERSION.SDK_INT >= 29) Color.TRANSPARENT else PAPER_COLOR
        if (Build.VERSION.SDK_INT >= 29) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        // 刘海/挖孔区也画进去（API 28+ 才存在该属性）
        if (Build.VERSION.SDK_INT >= 28) {
            val attrs = window.attributes
            attrs.layoutInDisplayCutoutMode =
                if (Build.VERSION.SDK_INT >= 30) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            window.attributes = attrs
        }
    }

    private fun applySystemBarAppearance() {
        // UI 固定浅色纸底 → 状态栏/导航栏图标始终深色（不随系统深色模式翻转）
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
    }

    private fun installWindowInsetsListener() {
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val imeBottom = if (ime.bottom > 0) ime.bottom else 0
            applySystemInsets(bars.left, bars.top, bars.right, bars.bottom, imeBottom)
            // IME 已由原生收窄 WebView 处理；不再把 IME insets 传给 WebView，
            // 避免 WebView（M139+）再缩放一次视觉视口造成双倍压缩。
            val childInsets = WindowInsetsCompat.Builder(insets)
            if (Build.VERSION.SDK_INT >= 30) {
                childInsets.setInsets(WindowInsetsCompat.Type.ime(), Insets.NONE)
            } else {
                // API < 30 没有 Type.ime()，IME 混在 legacy systemWindowInsets.bottom 里；
                // 平台层把底部改回导航栏/挖孔高度，防止旧 WebView 再按键盘高度缩一次。
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                childInsets.setSystemWindowInsets(
                    Insets.of(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
                )
            }
            childInsets.build()
        }
    }

    private fun applySystemInsets(left: Int, top: Int, right: Int, bottom: Int, imeBottom: Int) {
        val l = left.coerceAtLeast(0)
        val t = top.coerceAtLeast(0)
        val r = right.coerceAtLeast(0)
        val ime = imeBottom.coerceAtLeast(0)
        // 键盘弹出时底部留白交给 IME（WebView 已收窄到键盘上沿），避免叠加导航栏高度
        val b = if (ime > 0) 0 else bottom.coerceAtLeast(0)

        // 等价的 adjustResize：键盘弹出时把 WebView 底部收到键盘上沿
        val lp = webView.layoutParams as? FrameLayout.LayoutParams
        if (lp != null && lp.bottomMargin != ime) {
            lp.bottomMargin = ime
            webView.layoutParams = lp
        }

        if (l != lastInsetLeft || t != lastInsetTop || r != lastInsetRight || b != lastInsetBottom) {
            lastInsetLeft = l
            lastInsetTop = t
            lastInsetRight = r
            lastInsetBottom = b
            injectCssInsets(force = false)
        }

        if (ime > 0 && lastImeBottom == 0) {
            // 键盘刚弹出：等布局稳定后把焦点输入框滚到可视区中间
            mainHandler.removeCallbacks(focusScrollRunnable)
            mainHandler.postDelayed(focusScrollRunnable, IME_SCROLL_DELAY_MS)
        } else if (ime == 0) {
            mainHandler.removeCallbacks(focusScrollRunnable)
        }
        lastImeBottom = ime
    }

    private fun onPageReady() {
        pageReady = true
        lastInjectedJs = ""
        injectCssInsets(force = true)
    }

    private fun injectCssInsets(force: Boolean) {
        if (!pageReady || !::webView.isInitialized || lastInsetTop < 0) return
        if (isFinishing || isDestroyed) return
        // WindowInsets 是物理像素；WebView 里 1 CSS px = 1 dp（initial-scale=1），
        // 注入 CSS 变量前必须除以 density，否则安全区会被放大 density 倍。
        val density = resources.displayMetrics.density.coerceAtLeast(0.01f)
        fun cssPx(px: Int): String =
            String.format(Locale.US, "%.2f", px / density) + "px"
        val js = "(function(){try{var s=document.documentElement.style;" +
            "s.setProperty('--h2a-inset-top','${cssPx(lastInsetTop)}');" +
            "s.setProperty('--h2a-inset-right','${cssPx(lastInsetRight)}');" +
            "s.setProperty('--h2a-inset-bottom','${cssPx(lastInsetBottom)}');" +
            "s.setProperty('--h2a-inset-left','${cssPx(lastInsetLeft)}');" +
            "}catch(e){}})();"
        if (!force && js == lastInjectedJs) return
        lastInjectedJs = js
        webView.evaluateJavascript(js, null)
    }

    private fun evalJs(js: String) {
        runOnUiThread {
            try {
                if (::webView.isInitialized) webView.evaluateJavascript(js, null)
            } catch (_: Exception) {
            }
        }
    }

    private fun toastMsg(msg: String) {
        runOnUiThread {
            try {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            } catch (_: Exception) {
            }
        }
    }
}
