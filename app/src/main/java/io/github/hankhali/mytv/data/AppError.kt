package io.github.hankhali.mytv.data

import io.github.hankhali.mytv.data.api.NotDataException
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

/**
 * Every error the user can see, already worded for the screen: plain words, no codes,
 * and what to do next.
 */
sealed class AppError(message: String, val title: String) : Exception(message) {
    class WrongLogin : AppError(
        "The username or password isn't right. Check them against the details from your provider.",
        "Login not accepted",
    )

    class AccountExpired(val expiredAt: Long?) : AppError(
        if (expiredAt != null) {
            "Your subscription ended on ${formatDate(expiredAt)}. Contact your provider to renew it."
        } else {
            "Your subscription has ended. Contact your provider to renew it."
        },
        "Subscription ended",
    )

    class AccountDisabled(status: String) : AppError(
        "Your provider has marked this login as $status. Contact your provider.",
        "Login switched off",
    )

    class InvalidServer : AppError(
        "That server address doesn't look complete. It usually looks like tv.example.com:8080",
        "Check the server address",
    )

    class NotXtreamServer : AppError(
        "We reached that address, but it isn't a TV service. Check the server address with your provider.",
        "Check the server address",
    )

    class ServerNotFound : AppError(
        "We can't find that server. Check the server address for typing mistakes, and check the internet.",
        "Can't find the server",
    )

    class ServerUnreachable : AppError(
        "Can't connect. Check the internet and try again.",
        "Can't connect",
    )

    class Timeout : AppError(
        "Your provider is taking too long to answer. Try again in a moment.",
        "Taking too long",
    )

    class ServerError(val code: Int) : AppError(
        "Your provider's service is having problems right now. Try again later.",
        "Provider not answering",
    )

    /** [shown] is the title or text of what came back instead of data, when there was any. */
    class BadData(shown: String? = null) : AppError(
        if (shown == null) {
            "Your provider sent something we couldn't read. Try again later."
        } else {
            "Your provider's address sent back a page instead of your channels: \"$shown\". " +
                "Usually this means your internet is blocking it, or your provider has moved to a new address."
        },
        "Something's not right",
    )

    class EmptyList(what: String) : AppError(
        "Your provider sent an empty $what list just now, so we kept the one you had. Try again later.",
        "Nothing new from your provider",
    )

    class FreeListUnavailable : AppError(
        "We couldn't get the free channel list right now. Check the internet and try again in a moment.",
        "Free channels not available",
    )

    class NotFound : AppError(
        "Your provider doesn't have this one any more. It may have been removed or replaced.",
        "Not available",
    )

    class Unknown : AppError("Something went wrong. Try again.", "Something's not right")
}

fun Throwable.toAppError(): AppError = when (this) {
    is AppError -> this
    is UnknownHostException -> AppError.ServerNotFound()
    is InterruptedIOException -> AppError.Timeout()
    is ConnectException, is NoRouteToHostException, is SSLException -> AppError.ServerUnreachable()
    is HttpException -> when (code()) {
        401, 403 -> AppError.WrongLogin()
        else -> AppError.ServerError(code())
    }
    is NotDataException -> AppError.BadData(shown)
    is SerializationException -> AppError.BadData()
    is IOException -> AppError.ServerUnreachable()
    else -> AppError.Unknown()
}

/** Like runCatching, but never swallows coroutine cancellation and turns failures into [AppError]. */
inline fun <T> appCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e.toAppError())
}
