package com.example.telecom

import com.example.calling.IceServerSpec
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import java.net.URI
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class PstnInitiateRequest(
    val callerFeeCallId: String,
    val destinationE164: String,
    val regionType: String,
    val verifiedCallerId: String? = null
)

@JsonClass(generateAdapter = true)
data class PstnInitiateResponse(
    val callSid: String = "",
    val status: String = "UNAVAILABLE", // INITIATED, BUSY, REJECTED, UNREACHABLE, SUBSIDY_DEPLETED, UNAVAILABLE
    val sipProvider: String = "",
    val estimatedRatePerMinuteUsd: Double = 0.0,
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class IceServerDto(
    val urls: List<String> = emptyList(),
    val username: String = "",
    val credential: String = ""
)

@JsonClass(generateAdapter = true)
data class IceServersResponse(
    val iceServers: List<IceServerDto> = emptyList(),
    val ttlSeconds: Int = 3600
)

@JsonClass(generateAdapter = true)
data class DeviceTokenRequest(
    val fcmToken: String,
    val platform: String = "android"
)

@JsonClass(generateAdapter = true)
data class DeviceTokenResponse(
    val registered: Boolean = false
)

interface FeeCallTelecomApi {
    @POST("v1/calls/pstn/initiate")
    suspend fun initiatePstnCall(
        @Header("Authorization") bearerToken: String,
        @Body request: PstnInitiateRequest
    ): PstnInitiateResponse

    @GET("v1/ice-servers")
    suspend fun fetchIceServers(
        @Header("Authorization") bearerToken: String
    ): IceServersResponse

    @POST("v1/devices/register")
    suspend fun registerDeviceToken(
        @Header("Authorization") bearerToken: String,
        @Body request: DeviceTokenRequest
    ): DeviceTokenResponse
}

/**
 * Connects strictly to an authorized owner-hosted FreeSWITCH / Asterisk / SIP trunk HTTPS gateway.
 * Never fakes PSTN connectivity when no gateway URL is provisioned.
 */
class TelecomGatewayClient(private val rawGatewayUrl: String) {
    val isConfigured: Boolean = isValidHttpsGateway(rawGatewayUrl)

    private val api: FeeCallTelecomApi? by lazy {
        if (!isConfigured) return@lazy null
        val normalized = if (rawGatewayUrl.endsWith("/")) rawGatewayUrl else "$rawGatewayUrl/"
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val client = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl(normalized)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(FeeCallTelecomApi::class.java)
    }

    suspend fun requestSubsidizedPstnCall(
        firebaseIdToken: String,
        request: PstnInitiateRequest
    ): Result<PstnInitiateResponse> {
        val service = api ?: return Result.failure(
            IllegalStateException("No authorized SIP/PSTN trunk gateway is connected yet.")
        )
        return try {
            val response = service.initiatePstnCall("Bearer $firebaseIdToken", request)
            Result.success(response)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchEphemeralIceServers(firebaseIdToken: String): Result<List<IceServerSpec>> {
        val service = api ?: return Result.failure(
            IllegalStateException("No HTTPS backend configured for dynamic TURN credentials.")
        )
        return try {
            val response = service.fetchIceServers("Bearer $firebaseIdToken")
            val specs = response.iceServers.map { dto ->
                val isTurn = dto.urls.any { it.startsWith("turn:", true) || it.startsWith("turns:", true) }
                val isTls = dto.urls.any { it.startsWith("turns:", true) || it.startsWith("stuns:", true) }
                IceServerSpec(
                    urls = dto.urls,
                    username = dto.username,
                    credential = dto.credential,
                    isTurn = isTurn,
                    isTls = isTls
                )
            }
            Result.success(specs)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun registerDeviceToken(firebaseIdToken: String, fcmToken: String): Result<Boolean> {
        val service = api ?: return Result.failure(
            IllegalStateException("No HTTPS backend configured for FCM token registration.")
        )
        return try {
            val resp = service.registerDeviceToken(
                "Bearer $firebaseIdToken",
                DeviceTokenRequest(fcmToken = fcmToken.trim())
            )
            Result.success(resp.registered)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun isValidHttpsGateway(url: String): Boolean {
        if (url.isBlank()) return false
        return try {
            val uri = URI(url.trim())
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }
}
