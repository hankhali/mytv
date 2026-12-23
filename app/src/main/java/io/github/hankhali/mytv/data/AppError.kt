package io.github.hankhali.mytv.data

import io.github.hankhali.mytv.util.formatDate
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.coroutines.cancellation.CancellationException

/** Every error the user can see, already worded for the screen. */
sealed class AppError(message: String) : Exception(message) {
    class WrongLogin : AppError("Wrong username or password. Check them and try again.")

    class AccountExpired(val expiredAt: Long?) : AppError(
        if (expiredAt != null) {
            "This account expired on ${formatDate(expiredAt)}. Renew it with your provider."
        } else {
            "This account has expired. Renew it with your provider."
        },
    )

    class AccountDisabled(status: String) : AppError("This account is $status. Contact your provider.")

    class InvalidServer : AppError("That server address isn't valid. It should look like http://example.com:8080")

    class NotXtreamServer : AppError(
        "The server answered, but not like an Xtream Codes IPTV server. Check the server address and port.",
    )

    class ServerUnreachable : AppError("Can't reach the server. Check the server address and your internet connection.")

    class Timeout : AppError("The server took too long to answer. Try again in a moment.")

    class ServerError(val code: Int) : AppError("The server had a problem (error $code). Try again later.")

    class BadData : AppError("The server sent data the app couldn't read. Try again later.")

    class EmptyList(what: String) : AppError(
        "The server sent an empty $what list, so your saved list was kept. Try again later.",
    )

    class Unknown(detail: String) : AppError("Something went wrong ($detail). Try again.")
}

fun Throwable.toAppError(): AppError = when (this) {
    is AppError -> this
    is InterruptedIOException -> AppError.Timeout()
    is UnknownHostException, is ConnectException, is NoRouteToHostException, is SSLException ->
        AppError.ServerUnreachable()
    is HttpException -> when (code()) {
        401, 403 -> AppError.WrongLogin()
        else -> AppError.ServerError(code())
    }
    is SerializationException -> AppError.BadData()
    is IOException -> AppError.ServerUnreachable()
    else -> AppError.Unknown(javaClass.simpleName)
}

/** Like runCatching, but never swallows coroutine cancellation and turns failures into [AppError]. */
inline fun <T> appCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e.toAppError())
}
