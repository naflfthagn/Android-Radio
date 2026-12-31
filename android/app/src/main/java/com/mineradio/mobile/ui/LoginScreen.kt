package com.mineradio.mobile.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mineradio.mobile.model.QrLoginState
import com.mineradio.mobile.model.UserProfile
import com.mineradio.mobile.net.NeteaseApi
import com.mineradio.mobile.net.NeteaseCrypto
import com.mineradio.mobile.net.SecurityVerificationRequiredException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Three ways to sign in. The direct QR/password APIs are kept for compatibility, but when NetEase
 * answers those legacy clients with a risk challenge (-462), authentication moves to the official
 * web page in a WebView. That page completes its own verification and issues the session cookies.
 */
@Composable
fun LoginScreen(
    api: NeteaseApi,
    isAppForeground: Boolean,
    onLoginSuccess: (UserProfile) -> Unit,
    onSkipAsGuest: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) } // 0 direct QR, 1 password, 2 official web login
    var qrState by remember { mutableStateOf(QrLoginState()) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var account by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var countryCode by remember { mutableStateOf("86") }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf("") }
    var showWebLogin by remember { mutableStateOf(false) }

    val textFieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White,
        unfocusedTextColor = Color(0xFFD5E1F5),
        focusedBorderColor = Color(0xFF67EFFF),
        unfocusedBorderColor = Color(0xFF394664),
        focusedLabelColor = Color(0xFF67EFFF),
        unfocusedLabelColor = Color(0xFF8C9BB8)
    )

    /** Stop legacy polling and hand authentication to the real official web origin. */
    fun openOfficialWebLogin() {
        // The gallery/old WebView session is never reused for a new login attempt.
        OfficialWebSession.clearCookies()
        if (qrState.key.isNotBlank()) {
            qrState = QrLoginState()
            qrBitmap = null
        }
        selectedTab = 2
        errorMsg = ""
        showWebLogin = true
    }

    fun fetchQr() {
        scope.launch {
            loading = true
            errorMsg = ""
            qrState = QrLoginState()
            qrBitmap = null
            try {
                val state = runApiCall { api.createQrLogin() }.getOrElse { err ->
                    errorMsg = "获取二维码失败：${err.userFacingMessage("请检查手机网络")}"
                    return@launch
                }
                qrState = state
                qrBitmap = withContext(Dispatchers.Default) {
                    NeteaseCrypto.generateQrBitmap(state.qrUrl, 512)
                }
            } finally {
                loading = false
            }
        }
    }

    fun submitPasswordLogin() {
        val trimmedAccount = account.trim()
        if (trimmedAccount.isEmpty() || password.isEmpty()) {
            errorMsg = "请输入手机号/邮箱和密码"
            return
        }
        scope.launch {
            loading = true
            errorMsg = ""
            val result = api.loginByPassword(
                account = trimmedAccount,
                password = password,
                countryCode = countryCode.trim().ifEmpty { "86" }
            )
            loading = false
            result.onSuccess { profile ->
                password = ""
                onLoginSuccess(profile)
            }.onFailure { err ->
                if (err is SecurityVerificationRequiredException) {
                    // The desktop-style password request cannot consume the app-bound challenge.
                    // A fresh, same-origin browser session can; switch there instead of retrying it.
                    password = ""
                    openOfficialWebLogin()
                } else {
                    errorMsg = err.userFacingMessage("登录失败，请检查账号密码，或改用网页登录")
                }
            }
        }
    }

    // Poll only a pending legacy QR while its tab is visible in the foreground.
    LaunchedEffect(qrState.key, selectedTab, isAppForeground) {
        val key = qrState.key
        if (!isAppForeground || selectedTab != 0 || key.isBlank()) return@LaunchedEffect
        while (true) {
            delay(2200)
            val checkResult = runApiCall { api.checkQrLogin(key) }
            val checked = checkResult.getOrNull()
            if (checked == null) {
                val error = checkResult.exceptionOrNull()
                if (error is SecurityVerificationRequiredException) {
                    // A challenge issued to an emulated desktop EAPI request cannot be completed
                    // in the Android app (the server reports 环境校验异常). Abandon that request
                    // and let the official H5 page create and verify its own session.
                    openOfficialWebLogin()
                } else {
                    val reason = error?.userFacingMessage("请刷新二维码重试") ?: "请刷新二维码重试"
                    errorMsg = "获取扫码状态失败：$reason"
                }
                break
            }
            errorMsg = ""
            qrState = qrState.copy(code = checked.code, message = checked.message, cookie = checked.cookie)
            if (checked.code == 803) {
                loading = true
                errorMsg = ""
                try {
                    val profile = runApiCall { api.loginStatus() }.getOrNull()
                    if (profile != null) {
                        onLoginSuccess(profile)
                    } else {
                        errorMsg = "扫码成功但获取用户资料失败，请刷新二维码或改用网页登录"
                    }
                } finally {
                    loading = false
                }
                break
            } else if (checked.code == 800) {
                break
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF06080F), Color(0xFF10172A), Color(0xFF080A12))
                )
            )
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0x88161C2E))
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "AndroidRadio",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "OpenGL ES 3.0 · 独立直连网易云音乐",
                color = Color(0xFF9FB4D6),
                fontSize = 13.sp
            )

            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color(0xFF0C101C),
                contentColor = Color.White,
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = Color(0xFF67EFFF)
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        errorMsg = ""
                    },
                    text = { Text("扫码", fontSize = 13.sp, maxLines = 1, softWrap = false) }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        errorMsg = ""
                    },
                    text = { Text("密码", fontSize = 13.sp, maxLines = 1, softWrap = false) }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        errorMsg = ""
                    },
                    text = { Text("网页", fontSize = 13.sp, maxLines = 1, softWrap = false) }
                )
            }

            if (selectedTab == 0) {
                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0C101C)),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        loading -> CircularProgressIndicator(color = Color(0xFF67EFFF))
                        qrBitmap != null -> Image(
                            bitmap = qrBitmap!!.asImageBitmap(),
                            contentDescription = "网易云登录二维码",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        )
                        else -> Text(
                            text = "点击下方按钮生成二维码",
                            color = Color(0xFF7D8AA8),
                            fontSize = 13.sp
                        )
                    }
                }
                Text(
                    text = errorMsg.ifEmpty { qrState.message },
                    color = if (errorMsg.isNotEmpty()) Color(0xFFFF7A8A) else Color(0xFFC5D5EE),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "遇到安全验证时，会自动打开官方网页登录",
                    color = Color(0xFF8C9BB8),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = { fetchQr() },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A7AFE))
                ) {
                    Text(if (qrBitmap == null) "获取登录二维码" else "刷新二维码", color = Color.White)
                }
            } else if (selectedTab == 1) {
                Spacer(Modifier.height(2.dp))
                OutlinedTextField(
                    value = account,
                    onValueChange = { account = it },
                    label = { Text("手机号 / 网易邮箱") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                    colors = textFieldColors
                )
                if (!account.contains("@")) {
                    OutlinedTextField(
                        value = countryCode,
                        onValueChange = { countryCode = it.filter(Char::isDigit).take(4) },
                        label = { Text("国家区号（默认 86）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        colors = textFieldColors
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("密码") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPassword) "隐藏密码" else "显示密码",
                                tint = Color(0xFF9FB4D6)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = textFieldColors
                )
                if (errorMsg.isNotEmpty()) {
                    Text(text = errorMsg, color = Color(0xFFFF7A8A), fontSize = 13.sp, textAlign = TextAlign.Center)
                } else {
                    Text(
                        text = "提示：遇到安全验证时，会自动切换到“网页”登录",
                        color = Color(0xFF8C9BB8),
                        fontSize = 11.sp
                    )
                }
                Button(
                    onClick = { submitPasswordLogin() },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A7AFE))
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text("登录", color = Color.White)
                    }
                }
            } else {
                Text(
                    text = "使用网易云官方网页登录",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "登录页由网易云官方提供，可直接在页内完成滑块等安全验证，无需跳转到其他应用。",
                    color = Color(0xFF9FB4D6),
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .size(width = 180.dp, height = 84.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0C101C)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "music.163.com\n官方登录页",
                        color = Color(0xFF8FDFFF),
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Medium
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x660C101C))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "1. 点击下方按钮，在本应用内打开官方登录页",
                        color = Color(0xFFB8C7DF),
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                    Text(
                        text = "2. 在官方页面登录并完成它要求的验证",
                        color = Color(0xFFB8C7DF),
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                    Text(
                        text = "3. 登录成功后保持页面打开，自动同步账号并进入播放器",
                        color = Color(0xFFB8C7DF),
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
                if (errorMsg.isNotEmpty()) {
                    Text(text = errorMsg, color = Color(0xFFFF7A8A), fontSize = 13.sp, textAlign = TextAlign.Center)
                }
                Button(
                    onClick = { openOfficialWebLogin() },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3A7AFE))
                ) {
                    Text("打开官方网页登录", color = Color.White)
                }
            }

            TextButton(onClick = onSkipAsGuest) {
                Text("暂不登录，先预览视觉效果", color = Color(0xFF9FB4D6), fontSize = 13.sp)
            }
        }
    }

    if (showWebLogin) {
        OfficialWebLoginDialog(
            api = api,
            isAppForeground = isAppForeground,
            onDismiss = { showWebLogin = false },
            onLoginSuccess = onLoginSuccess
        )
    }
}
