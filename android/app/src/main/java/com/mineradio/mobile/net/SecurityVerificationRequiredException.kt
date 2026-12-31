package com.mineradio.mobile.net

import com.mineradio.mobile.model.SecurityVerification

/** 登录接口返回 -462：本次请求必须先在网易云官方页面完成人机验证。 */
internal class SecurityVerificationRequiredException(
    val verification: SecurityVerification
) : IllegalStateException("网易云要求完成安全验证，请打开官方 App 完成验证")
