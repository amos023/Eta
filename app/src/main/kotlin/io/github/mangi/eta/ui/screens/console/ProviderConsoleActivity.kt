package io.github.mangi.eta.ui.screens.console

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.os.Message
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import io.github.mangi.eta.data.repository.AppearanceSettingsRepository
import io.github.mangi.eta.ui.app.AgentAppTheme
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 供应商控制台的独立网页窗口。
 *
 * 只做一件事：把供应商自己的网站打开，让用户在里面登录、看余额、充值。
 * 登录态由 WebView 自己持久化，关掉再开仍然是登录状态。
 */
class ProviderConsoleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val url = intent.getStringExtra(EXTRA_URL).orEmpty()
        if (url.isBlank()) {
            finish()
            return
        }
        enableEdgeToEdge()
        lifecycleScope.launch {
            val initialAppearance = AppearanceSettingsRepository.settings()
            setContent {
                val appearance by AppearanceSettingsRepository.settingsFlow()
                    .collectAsState(initial = initialAppearance)
                AgentAppTheme(appearance = appearance, applyInterfaceScale = true) {
                    ProviderConsoleScreen(
                        title = title.ifBlank { url },
                        initialUrl = url,
                        onBack = ::finish,
                    )
                }
            }
        }
    }

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_URL = "url"

        fun createIntent(context: Context, title: String, url: String): Intent =
            Intent(context, ProviderConsoleActivity::class.java).apply {
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_URL, url)
            }
    }
}

@Composable
internal fun ProviderConsoleScreen(
    title: String,
    initialUrl: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val host = remember(initialUrl) {
        runCatching { initialUrl.toHttpUrl().host }.getOrNull().orEmpty()
    }
    // 有上次停留的地址就用它：控制台的根地址多半是登录页或介绍页，
    // 直接落到上次那个页面，省掉「打开后再点一下」。
    val entryUrl = remember(initialUrl, host) {
        ProviderConsoleMemory.lastUrl(context, host) ?: initialUrl
    }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableStateOf(0f) }
    var pageTitle by remember { mutableStateOf(title) }

    BackHandler {
        val view = webView
        if (view != null && view.canGoBack()) view.goBack() else onBack()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
            Text(
                text = pageTitle,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MiuixTheme.textStyles.body1,
                color = MiuixTheme.colorScheme.onSurface,
            )
            IconButton(onClick = { webView?.reload() }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新")
            }
            IconButton(onClick = { webView?.let { clearConsoleData(context, it) } }) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = "清除登录状态")
            }
        }
        if (progress < 1f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.coerceIn(0f, 1f))
                        .height(2.dp)
                        .background(MiuixTheme.colorScheme.primary),
                )
            }
        }
        AndroidView(
            factory = { ctx ->
                buildConsoleWebView(
                    context = ctx,
                    host = host,
                    initialUrl = initialUrl,
                    entryUrl = entryUrl,
                    onTitle = { pageTitle = it },
                    onProgress = { progress = it },
                ).also { webView = it }
            },
            onRelease = { view ->
                webView = null
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
private fun buildConsoleWebView(
    context: Context,
    host: String,
    initialUrl: String,
    entryUrl: String,
    onTitle: (String) -> Unit,
    onProgress: (Float) -> Unit,
): WebView {
    val webView = WebView(context)
    webView.layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )
    with(webView.settings) {
        javaScriptEnabled = true
        domStorageEnabled = true
        useWideViewPort = true
        loadWithOverviewMode = true
        setSupportZoom(true)
        builtInZoomControls = true
        displayZoomControls = false
        // 控制台侧栏大量用 target="_blank" / window.open 打开二级页（模型广场、日志等），
        // 不打开多窗口时这些点击会被直接忽略，表现为「点了没反应」。
        setSupportMultipleWindows(true)
        // 保留系统默认 UA：伪装成桌面或自报家门会被部分控制台拦掉。
    }
    CookieManager.getInstance().apply {
        setAcceptCookie(true)
        // 登录常跨多个域（单点登录、支付回调），第三方 cookie 一起放开。
        setAcceptThirdPartyCookies(webView, true)
    }
    webView.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url
            val scheme = url.scheme?.lowercase()
            if (scheme == "http" || scheme == "https") return false
            // alipays:// 微信支付这类交给系统，否则网页里点了没反应。
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, url)) }
            return true
        }

        override fun onPageFinished(view: WebView, url: String) {
            view.title?.takeIf { it.isNotBlank() }?.let(onTitle)
            CookieManager.getInstance().flush()
            // 记住实际停留的位置，下次直接打开这里。
            ProviderConsoleMemory.remember(context, host, url)
        }

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: WebResourceError,
        ) {
            if (!request.isForMainFrame) return
            val failedUrl = request.url.toString()
            // 记忆的地址失效（改版、被删）时退回站点首页，别一直卡在空白页。
            if (host.isNotBlank() && failedUrl != initialUrl) {
                ProviderConsoleMemory.forget(context, host)
                Toast.makeText(context, "上次的页面打不开，已退回首页", Toast.LENGTH_SHORT).show()
                view.loadUrl(initialUrl)
                return
            }
            Toast.makeText(context, "页面加载失败：${error.description}", Toast.LENGTH_SHORT).show()
        }
    }
    webView.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            onProgress(newProgress / 100f)
        }

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message,
        ): Boolean {
            // 用一个临时 WebView 接住新窗口，把它要打开的地址转回当前页面，
            // 这样「模型广场」这类二级页会原地打开，不用再开一个新 Activity。
            val probe = WebView(context)
            probe.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                    view.loadUrl(request.url.toString())
                    return true
                }

                @Deprecated("Deprecated in Java")
                override fun shouldOverrideUrlLoading(v: WebView, url: String): Boolean {
                    view.loadUrl(url)
                    return true
                }
            }
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            transport.webView = probe
            resultMsg.sendToTarget()
            return true
        }
    }
    webView.loadUrl(entryUrl)
    return webView
}

private fun clearConsoleData(context: Context, webView: WebView) {
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
    WebStorage.getInstance().deleteAllData()
    webView.clearCache(true)
    webView.clearHistory()
    webView.reload()
    Toast.makeText(context, "已清除登录状态与缓存", Toast.LENGTH_SHORT).show()
}
