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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
        const val EXTRA_RELOGIN = "relogin"

        fun createIntent(
            context: android.content.Context,
            code: String,
            name: String,
            url: String,
            relogin: Boolean = false
        ): Intent = Intent(context, LoginActivity::class.java).apply {
            putExtra(EXTRA_CODE, code)
            putExtra(EXTRA_NAME, name)
            putExtra(EXTRA_URL, url)
            putExtra(EXTRA_RELOGIN, relogin)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cookieStore = CookieStore(this)

        val code = intent.getStringExtra(EXTRA_CODE) ?: ""
        val name = intent.getStringExtra(EXTRA_NAME) ?: "站点"
        val url = intent.getStringExtra(EXTRA_URL) ?: return
        val relogin = intent.getBooleanExtra(EXTRA_RELOGIN, false)

        // 允许第三方 Cookie（Discuz 跨子域登录常用）
        CookieManager.getInstance().setAcceptCookie(true)

        setContent {
            ForumSignInTheme(darkTheme = true) {
                LoginScreen(
                    code = code,
                    name = name,
                    targetUrl = url,
                    relogin = relogin,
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
    relogin: Boolean,
    cookieStore: CookieStore,
    onFinish: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var currentUrl by remember { mutableStateOf(targetUrl) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableStateOf(0) }
    // 仅表示"本机此前是否保存过该站登录态"，不代表当前页面已登录。
    // 不再用"页面里有任意 Cookie"来声称已登录——匿名会话同样有 Cookie，会误报。
    var hadSaved by remember { mutableStateOf(!relogin && cookieStore.get(code).isNotBlank()) }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        // 顶部栏
        Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp,
            modifier = Modifier.statusBarsPadding()) {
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

                    // 注入已保存的 Cookie（若有，免重复登录）。
                    // 重新登录（relogin=true）时跳过注入，确保显示干净的登录表单。
                    if (!relogin) {
                        val saved = cookieStore.get(code)
                        if (saved.isNotBlank()) {
                            try { CookieManager.getInstance().setCookie(targetUrl, saved) } catch (_: Exception) {}
                        }
                    }

                    webViewClient = object : WebViewClient() {
                        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                            loading = true
                            url?.let { currentUrl = it }
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            loading = false
                            url?.let { currentUrl = it }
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

        // 底部：保存动作完全由用户主动触发；App 不冒充"自动检测登录态"
        Surface(color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.navigationBarsPadding()) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    if (hadSaved) "本机已保存过该站 Cookie；在上方重新登录后可点按钮更新"
                    else "请在上方完成登录（账密/验证码/滑块），确认登录成功后再点下方按钮保存",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val raw = CookieManager.getInstance().getCookie(currentUrl) ?: ""
                        if (raw.isNotBlank()) {
                            cookieStore.save(code, raw)
                            hadSaved = true
                            Toast.makeText(context, "Cookie 已加密保存", Toast.LENGTH_SHORT).show()
                            onFinish()
                        } else {
                            Toast.makeText(context, "未获取到 Cookie，请先完成登录", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium
                ) { Text("我已完成登录，保存 Cookie") }
            }
        }
    }
}
