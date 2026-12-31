package com.mineradio.mobile.ui

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mineradio.mobile.model.UserProfile
import com.mineradio.mobile.net.NeteaseApi
import kotlinx.coroutines.delay

/**
 * Official NetEase H5 login inside the app's WebView.
 *
 * The page itself is the authority for authentication: its own JavaScript, cookies and official
 * risk-control flow stay on the page. We only read the resulting HttpOnly cookies from the native
 * CookieManager after the page has produced MUSIC_U, then validate those cookies with the server.
 * No CAPTCHA is replayed, forged, or bypassed by this client.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun OfficialWebLoginDialog(
    api: NeteaseApi,
    isAppForeground: Boolean,
    onDismiss: () -> Unit,
    onLoginSuccess: (UserProfile) -> Unit
) {
    val context = LocalContext.current
    var loadProgress by remember { mutableIntStateOf(0) }
    var pageError by remember { mutableStateOf("") }
    var syncing by remember { mutableStateOf(false) }
    var syncError by remember { mutableStateOf("") }
    var syncAttempt by remember { mutableIntStateOf(0) }
    var synced by remember { mutableStateOf(false) }

    val webView = remember(context) {
        WebView(context).apply {
            setBackgroundColor(AndroidColor.WHITE)
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                loadsImagesAutomatically = true
                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                setSupportZoom(false)
                builtInZoomControls = false
                displayZoomControls = false
            }
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    loadProgress = 100
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?
                ) {
                    if (request?.isForMainFrame == true) {
                        pageError = "登录页加载失败，请检查网络后重试"
                    }
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val scheme = request?.url?.scheme?.lowercase() ?: return false
                    // Keep the official page in this WebView. External app schemes are not launched
                    // from an authenticated web session.
                    return scheme != "http" && scheme != "https"
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    loadProgress = newProgress
                }
            }
            loadUrl(OfficialWebSession.LOGIN_URL)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.stopLoading()
            webView.destroy()
            OfficialWebSession.clearCookies()
        }
    }

    // CookieManager is the source of truth for HttpOnly MUSIC_U. Only the inactive app stops
    // checking; while the official page is open, a sub-second check adds no background work.
    LaunchedEffect(webView, isAppForeground, syncAttempt) {
        while (!synced) {
            delay(700)
            if (!isAppForeground) continue
            val rawCookies = OfficialWebSession.authCookieHeader()
            if (!OfficialWebSession.hasUsableToken(rawCookies, "MUSIC_U")) continue
            try {
                syncing = true
                syncError = ""
                val result = runApiCall { api.loginWithWebSession(rawCookies) }
                val profile = result.getOrNull()
                if (profile != null) {
                    synced = true
                    OfficialWebSession.clearCookies()
                    onLoginSuccess(profile)
                } else {
                    val reason = result.exceptionOrNull()?.userFacingMessage("同步账号失败，请重试")
                        ?: "同步账号失败，请重试"
                    syncError = "已检测到登录，但$reason"
                }
            } finally {
                syncing = false
            }
            break
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF080D18))
                .systemBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111827))
                    .padding(start = 18.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "网易云音乐官方登录",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "登录与安全验证由网易云官方页面完成",
                        color = Color(0xFF9FB4D6),
                        fontSize = 11.sp
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "关闭官方网页登录", tint = Color(0xFFD5E1F5))
                }
            }

            if (loadProgress in 1..99 && !syncing) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = Color(0xFF67EFFF),
                    trackColor = Color.Transparent
                )
            } else {
                Spacer(Modifier.height(2.dp))
            }

            if (syncError.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF3A2028))
                        .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = syncError,
                        color = Color(0xFFFFC2CB),
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { syncAttempt++ }) {
                        Text("重试同步", color = Color(0xFF8FDFFF))
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())

                if (syncing) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xCC080D18)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        CircularProgressIndicator(color = Color(0xFF67EFFF))
                        Spacer(Modifier.height(14.dp))
                        Text("正在同步登录状态…", color = Color.White, fontSize = 14.sp)
                    }
                } else if (pageError.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF080D18)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center
                    ) {
                        Text(pageError, color = Color(0xFFFFB4BE), fontSize = 14.sp)
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                pageError = ""
                                loadProgress = 0
                                webView.loadUrl(OfficialWebSession.LOGIN_URL)
                            },
                            modifier = Modifier.clip(RoundedCornerShape(12.dp))
                        ) { Text("重新加载官方登录页", color = Color.White) }
                    }
                }
            }
        }
    }
}

/** Native bridge to the WebView cookie jar; never reads credentials from page JavaScript. */
internal object OfficialWebSession {
    const val LOGIN_URL = "https://music.163.com/#/login"
    private const val COOKIE_URL = "https://music.163.com/"

    fun authCookieHeader(): String = CookieManager.getInstance().getCookie(COOKIE_URL).orEmpty()

    fun hasUsableToken(rawCookies: String, name: String): Boolean {
        val value = rawCookies.split(';').firstNotNullOfOrNull { part ->
            val idx = part.indexOf('=')
            if (idx > 0 && part.substring(0, idx).trim() == name) part.substring(idx + 1).trim() else null
        }
        return !value.isNullOrBlank() && !value.equals("deleted", ignoreCase = true)
    }

    /** Clear a previous account's browser session before opening a fresh official login page or logging out. */
    fun clearCookies() {
        val manager = CookieManager.getInstance()
        val expired = "MUSIC_U=deleted; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Secure; HttpOnly"
        manager.setCookie(COOKIE_URL, "$expired; Path=/")
        manager.setCookie(COOKIE_URL, "$expired; Path=/; Domain=.music.163.com")
        manager.removeAllCookies(null)
        manager.flush()
    }
}
