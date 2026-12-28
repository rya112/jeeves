package io.github.rya112.jeeves

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import androidx.activity.result.ActivityResult
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import io.github.rya112.jeeves.core.CalendarChoices
import io.github.rya112.jeeves.core.FailureReason
import io.github.rya112.jeeves.core.GoogleData
import io.github.rya112.jeeves.core.GoogleError
import io.github.rya112.jeeves.core.GoogleReader
import io.github.rya112.jeeves.core.GoogleResponse
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import javax.net.ssl.HttpsURLConnection

private const val REVOKE_URL = "https://oauth2.googleapis.com/revoke"
private const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024
private const val MAX_DETAIL_LENGTH = 200
private const val CONNECT_TIMEOUT_MS = 10_000
private const val READ_TIMEOUT_MS = 30_000

/**
 * The person's Google account. The login is Android's own (Google Play Services), which keeps and
 * renews the token; the app never sees the password and does not store the token.
 *
 * - The permissions requested are all read-only: nothing can be changed even by mistake.
 * - The addresses are fixed (GoogleReader) and there is only GET, except for removing the access.
 * - The token only goes to Google, in the header or, to cancel it, in the body; it does not show up in
 *   logs or errors.
 *
 * Every function blocks: call them off the main thread. They throw [GoogleError].
 */
class GoogleClient(
    private val context: Context,
) {
    private val request =
        AuthorizationRequest
            .builder()
            .setRequestedScopes(
                listOf(
                    Scope("https://www.googleapis.com/auth/calendar.calendarlist.readonly"),
                    Scope("https://www.googleapis.com/auth/calendar.events.readonly"),
                    Scope("https://www.googleapis.com/auth/tasks.readonly"),
                ),
            ).build()

    private val client get() = Identity.getAuthorizationClient(context)

    /** Asks for the permissions. Returns Google's screen to open, or `null` if they were already given. */
    fun connect(activity: Activity): IntentSender? {
        val result = await(Identity.getAuthorizationClient(activity).authorize(request))
        val screen = result.pendingIntent
        if (result.hasResolution() && screen != null) return screen.intentSender
        checkGranted(result)
        return null
    }

    /** What the person answered on Google's screen. */
    fun finishConnect(answer: ActivityResult) {
        val data = answer.data ?: throw GoogleError(FailureReason.CANCELLED, "no result (${answer.resultCode})")
        val result =
            try {
                client.getAuthorizationResultFromIntent(data)
            } catch (e: ApiException) {
                val error = errorOf(e)
                val closed = answer.resultCode != Activity.RESULT_OK && error.reason == FailureReason.FAILED
                throw if (closed) GoogleError(FailureReason.CANCELLED, error.detail) else error
            }
        checkGranted(result)
    }

    private fun checkGranted(result: AuthorizationResult) {
        val wanted = request.requestedScopes.map { it.scopeUri }
        val granted = wanted.count { it in result.grantedScopes }
        if (result.accessToken != null && granted == wanted.size) return
        // On Google's screen, the person may leave some of the boxes unticked.
        val reason = if (granted > 0) FailureReason.PARTIAL else FailureReason.CANCELLED
        throw GoogleError(reason, "granted $granted of ${wanted.size}")
    }

    fun read(
        day: LocalDate,
        choices: CalendarChoices,
    ): GoogleData {
        var token = accessToken()
        var renewed = false
        return GoogleReader { url ->
            var response = send(url, token)
            if (response.status == HttpsURLConnection.HTTP_UNAUTHORIZED && !renewed) {
                // The token Android kept has expired or was refused: drop it and try a new one.
                renewed = true
                await(client.clearToken(ClearTokenRequest.builder().setToken(token).build()))
                token = accessToken()
                response = send(url, token)
            }
            response
        }.read(day, choices)
    }

    /** Removes the app's access from the Google account; tells whether Google confirmed. */
    fun disconnect(): Boolean {
        val token =
            try {
                accessToken()
            } catch (e: GoogleError) {
                // Without permission, the access is already gone.
                return e.reason == FailureReason.RECONNECT
            }
        return try {
            val revoked =
                send(REVOKE_URL, token = null, form = "token=${URLEncoder.encode(token, "UTF-8")}").status == HttpsURLConnection.HTTP_OK
            await(client.clearToken(ClearTokenRequest.builder().setToken(token).build()))
            revoked
        } catch (_: GoogleError) {
            false
        }
    }

    /** A read token, without opening any screen. */
    private fun accessToken(): String {
        val result = await(client.authorize(request))
        return result.accessToken?.takeIf { !result.hasResolution() } ?: throw GoogleError(FailureReason.RECONNECT)
    }

    private fun <T> await(task: Task<T>): T =
        try {
            Tasks.await(task, READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
        } catch (e: ExecutionException) {
            throw errorOf(e.cause)
        } catch (_: TimeoutException) {
            throw GoogleError(FailureReason.OFFLINE, "timeout")
        }

    private fun errorOf(e: Throwable?): GoogleError {
        if (e !is ApiException) return GoogleError(FailureReason.FAILED, e?.javaClass?.simpleName)
        val detail = (e.message ?: e.statusCode.toString()).take(MAX_DETAIL_LENGTH)
        // Google also reports a missing registration (package and SHA-1) as "cancelled" or as an
        // internal error: the text tells.
        if ("UNREGISTERED_ON_API_CONSOLE" in detail || "[28444]" in detail) return GoogleError(FailureReason.NOT_REGISTERED, detail)
        val reason =
            when (e.statusCode) {
                CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> FailureReason.OFFLINE
                CommonStatusCodes.DEVELOPER_ERROR -> FailureReason.NOT_REGISTERED
                CommonStatusCodes.CANCELED -> FailureReason.CANCELLED
                CommonStatusCodes.SIGN_IN_REQUIRED -> FailureReason.RECONNECT
                else -> FailureReason.FAILED
            }
        return GoogleError(reason, detail)
    }

    /** GET, or POST if there is a `form`. */
    private fun send(
        url: String,
        token: String?,
        form: String? = null,
    ): GoogleResponse {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            if (token != null) connection.setRequestProperty("Authorization", "Bearer $token")
            if (form != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.outputStream.use { it.write(form.encodeToByteArray()) }
            }
            val status = connection.responseCode
            val stream = if (status >= HttpsURLConnection.HTTP_BAD_REQUEST) connection.errorStream else connection.inputStream
            return GoogleResponse(status, stream?.use(::readLimited).orEmpty())
        } catch (_: IOException) {
            throw GoogleError(FailureReason.OFFLINE)
        } finally {
            connection.disconnect()
        }
    }

    private fun readLimited(stream: InputStream): String {
        val body = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val count = stream.read(buffer)
            if (count == -1) return body.toByteArray().decodeToString()
            if (body.size() + count > MAX_RESPONSE_BYTES) throw GoogleError(FailureReason.FAILED, "response too large")
            body.write(buffer, 0, count)
        }
    }
}
