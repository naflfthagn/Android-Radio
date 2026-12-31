package com.mineradio.mobile.ui

import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** 保留接口返回的业务提示，把 OkHttp 等底层网络异常转换为可读的中文。 */
internal fun Throwable.userFacingMessage(fallback: String): String = when (this) {
    is UnknownHostException -> "网络连接失败，请检查网络后重试"
    is SocketTimeoutException -> "请求超时，请检查网络后重试"
    is IOException -> "网络不稳定，请检查网络后重试"
    else -> message?.trim()?.takeIf { it.isNotEmpty() } ?: fallback
}

/** 与 runCatching 不同，这里会让协程取消继续向上传播。 */
internal suspend fun <T> runApiCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
