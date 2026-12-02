package io.karelisio.orbit.wenn

import io.karelisio.orbit.data.api.awaitText
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Réponse brute de Wenn : code HTTP ([status] 0 = injoignable) et corps texte. */
data class WennResponse(val status: Int, val body: String?)

/** Routes `/orbit/…` de l’API de Wenn (jeton `orb_…` en Bearer), isolées pour les tests. */
interface WennClient {
    /** `GET /orbit/summary` : résumé du cycle. */
    suspend fun summary(token: String): WennResponse

    /** `POST /orbit/register` : jeton FCM de ce téléphone, pour les push `{type:"cycle"}`. */
    suspend fun register(token: String, fcmToken: String): WennResponse

    /** `DELETE /orbit/register` : retire ce jeton FCM. */
    suspend fun unregister(token: String, fcmToken: String): WennResponse
}

/** Client OkHttp de l'API de Wenn (`BuildConfig.WENN_API_URL`). Ne lève jamais : erreur réseau = statut 0. */
class WennApi(baseUrl: String, httpClient: OkHttpClient? = null) : WennClient {
    private val baseUrl = baseUrl.trimEnd('/')

    private val http: OkHttpClient = httpClient ?: OkHttpClient.Builder()
        .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    override suspend fun summary(token: String): WennResponse = call("GET", "/orbit/summary", token, null)

    override suspend fun register(token: String, fcmToken: String): WennResponse =
        call("POST", "/orbit/register", token, fcmToken)

    override suspend fun unregister(token: String, fcmToken: String): WennResponse =
        call("DELETE", "/orbit/register", token, fcmToken)

    private suspend fun call(method: String, path: String, token: String, fcmToken: String?): WennResponse {
        val body = fcmToken?.let {
            buildJsonObject { put("fcm_token", it) }.toString().toRequestBody(JSON)
        }
        val request = Request.Builder()
            .url(baseUrl + path)
            .method(method, body)
            .header("Authorization", "Bearer $token")
            .build()
        return try {
            val (status, text) = http.newCall(request).awaitText()
            WennResponse(status, text)
        } catch (_: IOException) {
            WennResponse(0, null)
        }
    }

    private companion object {
        const val TIMEOUT_SECONDS = 20L
        val JSON = "application/json; charset=utf-8".toMediaType()
    }
}
