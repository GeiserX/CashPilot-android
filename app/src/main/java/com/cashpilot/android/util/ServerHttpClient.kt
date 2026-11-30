package com.cashpilot.android.util

import com.cashpilot.android.model.HeartbeatJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.SendingRequest
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import java.io.IOException

private val EnforceServerUrlPolicy = createClientPlugin("EnforceServerUrlPolicy") {
    // This hook runs before each send, including requests created by a redirect.
    on(SendingRequest) { request, _ ->
        if (!ServerUrlPolicy.allowsToken(request.url.buildString())) {
            throw IOException("Server URL policy blocked the HTTP request")
        }
    }
}

internal fun newServerHttpClient() = HttpClient(OkHttp) {
    install(EnforceServerUrlPolicy)
    engine {
        config {
            // Let Ktor handle redirects so the policy checks each destination.
            followRedirects(false)
        }
    }
    install(ContentNegotiation) { json(HeartbeatJson) }
    install(HttpTimeout) {
        requestTimeoutMillis = 15_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 10_000
    }
}
