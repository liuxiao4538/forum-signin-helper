package com.forumsignin.helper

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.forumsignin.helper.ui.theme.ForumSignInTheme

/**
 * 应用内 WebView 登录页（非系统浏览器）。
 * - 打开站点登录/签到页，用户自行输入账密、过验证码/滑块。
 * - 每次页面加载完成，从 CookieManager 抓取该域 Cookie。
 * - 用户点「完成并保存登录态」时落库加密保存，返回结果给调用方。
 * 基石：不代登录、不索要凭据、不绕过验证码——全部由用户在本页手动完成。
 */
class LoginActivity : ComponentActivity() {

    private lateinit var cookieStore: CookieStore

    companion object {
        const val EXTRA_CODE = "site_code"
        const val EXTRA_NAME = "site_name"
        const val EXTRA_URL = "site_url"

        fun createIntent(context: android.content.Context, code: String, name: String, url: String): Intent =
            Intent(context, LoginActivity::class.java).apply {
                putExtra(EXTRA_CODE, code)
                putExtra(EXTRA_NAME, name)
                putExtra(EXTRA_URL, url)
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cookieStore = CookieStore(this)

        val code = intent.getStringExtra(EXTRA_CODE) ?: ""
        val name = intent.getStringExtra(EXTRA_NAME) ?: "站点"
        val url = intent.getStringExtra(EXTRA_URL) ?: return

        // 允许第三方 Cookie（Discuz 跨子域登录常用）
        CookieManager.getInstance().setAcceptCookie(true)

        setContent {
            ForumSignInTheme(darkTheme = true) {
                LoginScreen(
                    code = code,
                    name = name,
                    targetUrl = url,
                    cookieStore = cookieStore,
                    onFinish = {
                        setResult(Activity.RESULT_OK)
                        finish()
                    },
                    onBack = { finish() }
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LoginScreen(
    code: String,
    name: String,
    targetUrl: String,
    cookieStore: CookieStore,
    onFinish: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var currentUrl by remember { mutableStateOf(targetUrl) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableStateOf(0) }
    var capturedCookie by remember { mutableStateOf(cookieStore.get(code)) }

    // 页面加载完成时抓取 Cookie（内存态，落库需用户点完成）
    fun captureCookie(url: String) {
        val raw = CookieManager.getInstance().getCookie(url) ?: ""
        if (raw.isNotBlank()) capturedCookie = raw
    }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        // 顶部栏
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                    }
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface)
                        Text("应用内登录 · 账密/验证码/滑块请在此完成", fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(onClick = onFinish) { Text("完成") }
                }
                if (loading) {
                    LinearProgressIndicator(progress = { progress / 100f }, Modifier.fillMaxWidth())
                }
            }
        }

        // WebView
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
                        "Chrome/120.0 Mobile Safari/537.36 ForumSignIn/1.0"

                    // 注入已保存的 Cookie（若有，免重复登录）
                    val saved = cookieStore.get(code)
                    if (saved.isNotBlank()) {
                        try { CookieManager.getInstance().setCookie(targetUrl, saved) } catch (_: Exception) {}
                    }

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            loading = true
                            url?.let { currentUrl = it }
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            url?.let { currentUrl = it; captureCookie(it) }
                        }
                    }
                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            progress = newProgress
                        }
                    }
                    loadUrl(targetUrl)
                }
            },
            modifier = Modifier.fillMaxSize().weight(1f)
        )

        // 底部：抓取状态 + 保存按钮
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    if (capturedCookie.isNotBlank()) "✓ 已获取登录态 Cookie（点下方按钮加密保存）"
                    else "登录成功后将自动识别 Cookie，再点下方按钮保存",
                    fontSize = 12.sp,
                    color = if (capturedCookie.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        captureCookie(currentUrl)
                        if (capturedCookie.isNotBlank()) {
                            cookieStore.save(code, capturedCookie)
                            Toast.makeText(context, "登录态已加密保存", Toast.LENGTH_SHORT).show()
                            onFinish()
                        } else {
                            Toast.makeText(context, "未检测到 Cookie，请先完成登录", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium
                ) { Text("完成并保存登录态") }
            }
        }
    }
}
