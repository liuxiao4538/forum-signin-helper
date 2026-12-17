package com.forumsignin.helper

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 应用内 WebView 页（非系统浏览器），两种模式：
 * - login：登录页，用户输账密/过验证码，完成后抓取并加密保存 Cookie。
 * - sign ：手动签到页（滑块站点），带 Cookie 打开签到页，用户手动过滑块+提交，
 *          点"我已完成签到"后返回结果，由调用方把该站标记为已签到。
 * 基石：不代登录、不索要凭据、不自动绕过滑块/验证码——全部由用户手动完成。
 */
class LoginActivity : ComponentActivity() {

    private lateinit var cookieStore: CookieStore

    companion object {
        const val EXTRA_CODE = "site_code"
        const val EXTRA_NAME = "site_name"
        const val EXTRA_URL = "site_url"
        const val EXTRA_RELOGIN = "relogin"
        const val EXTRA_MODE = "mode"
        const val EXTRA_SIGN_DONE = "sign_done"

        const val MODE_LOGIN = "login"
        const val MODE_SIGN = "sign"
        const val MODE_VIEW = "view"   // 只读查看签到页，不标记已签

        /** 登录/重新登录 */
        fun createIntent(
            context: android.content.Context,
            code: String,
            name: String,
            url: String,
            relogin: Boolean = false,
            mode: String = MODE_LOGIN
        ): Intent = Intent(context, LoginActivity::class.java).apply {
            putExtra(EXTRA_CODE, code)
            putExtra(EXTRA_NAME, name)
            putExtra(EXTRA_URL, url)
            putExtra(EXTRA_RELOGIN, relogin)
            putExtra(EXTRA_MODE, mode)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cookieStore = CookieStore(this)

        val code = intent.getStringExtra(EXTRA_CODE) ?: ""
        val name = intent.getStringExtra(EXTRA_NAME) ?: "站点"
        val url = intent.getStringExtra(EXTRA_URL) ?: return
        val relogin = intent.getBooleanExtra(EXTRA_RELOGIN, false)
        val mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_LOGIN

        // 允许第三方 Cookie（Discuz 跨子域登录常用）
        CookieManager.getInstance().setAcceptCookie(true)

        setContent {
            ForumSignInTheme(darkTheme = true) {
                WebPageScreen(
                    code = code,
                    name = name,
                    targetUrl = url,
                    relogin = relogin,
                    mode = mode,
                    cookieStore = cookieStore,
                    onFinish = { signDone ->
                        val data = Intent()
                        if (signDone) data.putExtra(EXTRA_SIGN_DONE, true)
                        setResult(Activity.RESULT_OK, data)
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
fun WebPageScreen(
    code: String,
    name: String,
    targetUrl: String,
    relogin: Boolean,
    mode: String,
    cookieStore: CookieStore,
    onFinish: (signDone: Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val isSign = mode == LoginActivity.MODE_SIGN
    val isView = mode == LoginActivity.MODE_VIEW
    var currentUrl by remember { mutableStateOf(targetUrl) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableStateOf(0) }
    var hadSaved by remember { mutableStateOf(!relogin && cookieStore.get(code).isNotBlank()) }
    val webView = remember { WebView(context) }

    // 测试版：把当前 WebView 页面的 HTML 导出到 Download，供用户上传做站点规则分析。
    // 只导出 DOM 结构（outerHTML），不涉及 Cookie；formhash/sid 等动态值在后续解析时按字段忽略。
    fun exportCurrentHtml() {
        webView.evaluateJavascript("document.documentElement.outerHTML") { raw ->
            val html = try {
                org.json.JSONObject(raw).getString("")
            } catch (e: Exception) {
                raw.trim('"')
            }
            if (html.isBlank()) {
                Toast.makeText(context, "导出失败：页面为空", Toast.LENGTH_SHORT).show()
                return@evaluateJavascript
            }
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val name = "page_${code}_${ts}.html"
            try {
                val resolver = context.contentResolver
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, name)
                        put(MediaStore.Downloads.MIME_TYPE, "text/html")
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri == null) { Toast.makeText(context, "导出失败：无法创建文件", Toast.LENGTH_SHORT).show(); return@evaluateJavascript }
                    resolver.openOutputStream(uri)?.use { it.write(html.toByteArray(Charsets.UTF_8)) }
                } else {
                    val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    if (!dir.exists()) dir.mkdirs()
                    java.io.File(dir, name).writeText(html, Charsets.UTF_8)
                }
                Toast.makeText(context, "已导出到 下载/$name", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "导出失败：${e.message ?: "未知错误"}", Toast.LENGTH_SHORT).show()
            }
        }
    }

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
                        Text(
                            if (isView) "查看签到状态 · 只读，不会标记已签"
                            else if (isSign) "手动签到 · 请在上方完成滑块验证并提交"
                            else "应用内登录 · 账密/验证码/滑块请在此完成",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (loading) {
                    LinearProgressIndicator(progress = { progress / 100f }, Modifier.fillMaxWidth())
                }
            }
        }

        // WebView
        AndroidView(
            factory = { ctx ->
                webView.apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.userAgentString =
                        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) " +
                        "Chrome/120.0 Mobile Safari/537.36 ForumSignIn/1.0"

                    // 注入已保存的 Cookie：签到/查看模式必须带登录态；登录模式在 relogin 时跳过
                    val shouldInject = if (isSign || isView) true else !relogin
                    if (shouldInject) {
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

        // 底部操作栏
        Surface(color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.navigationBarsPadding()) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text(
                    if (isView) "只读查看：在上方看真实签到状态。需要保存登录态可点下方「保存 Cookie」。"
                    else if (isSign)
                        "请在上方手动完成滑块验证并点网页内的「提交」；完成后点下方按钮，App 会把本站标记为已签到。"
                    else if (hadSaved) "本机已保存过该站 Cookie；在上方重新登录后可点按钮更新"
                    else "请在上方完成登录（账密/验证码/滑块），确认登录成功后再点下方按钮保存",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                // 独立保存 Cookie 按钮：三种模式都可见，解决"签到页找不到保存 Cookie"的问题
                OutlinedButton(
                    onClick = {
                        val raw = CookieManager.getInstance().getCookie(currentUrl) ?: ""
                        if (raw.isNotBlank()) {
                            cookieStore.save(code, raw)
                            hadSaved = true
                            Toast.makeText(context, "Cookie 已加密保存", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "未获取到 Cookie，请先完成登录", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("保存 Cookie") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { exportCurrentHtml() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("导出当前页 HTML（测试版·供分析）")
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        if (isSign) {
                            val raw = CookieManager.getInstance().getCookie(currentUrl) ?: ""
                            if (raw.isNotBlank()) cookieStore.save(code, raw)
                            Toast.makeText(context, "已标记签到完成", Toast.LENGTH_SHORT).show()
                            onFinish(true)
                        } else if (isView) {
                            // 查看模式：只读返回，不标记已签、不改状态
                            onFinish(false)
                        } else {
                            val raw = CookieManager.getInstance().getCookie(currentUrl) ?: ""
                            if (raw.isNotBlank()) {
                                cookieStore.save(code, raw)
                                hadSaved = true
                                Toast.makeText(context, "Cookie 已加密保存", Toast.LENGTH_SHORT).show()
                                onFinish(false)
                            } else {
                                Toast.makeText(context, "未获取到 Cookie，请先完成登录", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(if (isSign) "我已完成签到，标记已签"
                         else if (isView) "返回（不标记已签）"
                         else "我已完成登录，保存 Cookie")
                }
            }
        }
    }
}
