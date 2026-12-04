package com.cashpilot.android.util

import android.os.Build
import com.cashpilot.android.model.HeartbeatJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.SendingRequest
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import okhttp3.ConnectionSpec
import okhttp3.Protocol
import okhttp3.TlsVersion
import org.conscrypt.Conscrypt
import java.io.IOException
import java.net.Socket
import java.security.Provider
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.X509ExtendedTrustManager

private val EnforceServerUrlPolicy = createClientPlugin("EnforceServerUrlPolicy") {
    // This hook runs before each send, including requests created by a redirect.
    on(SendingRequest) { request, _ ->
        if (!ServerUrlPolicy.allowsToken(request.url.buildString())) {
            throw IOException("Server URL policy blocked the HTTP request")
        }
    }
}

/** A pinned client sends only over https: plain http would skip the pin. */
private val RequireHttps = createClientPlugin("RequireHttps") {
    on(SendingRequest) { request, _ ->
        if (request.url.protocol.name != "https") {
            throw IOException("A pinned server is reached over https only")
        }
    }
}

/**
 * A client for the CashPilot server. With [pin], the 32 bytes of the server's
 * endpoint id (`CASHPILOT_UI_KEY`), it talks to the server's fleet port as
 * docs/fleet-transport.md section 5 defines: TLS 1.3 only, HTTP/1.1, and the
 * server's chain accepted only by [FleetPin.verifyChain]. No certificate
 * authority and no host name check, because the pin is the whole check.
 * OkHttp's CertificatePinner is not used: it pins inside a CA-validated chain,
 * and these chains have no CA.
 *
 * Without a pin, https is checked the usual way, against the system's
 * certificate authorities, for a server behind a reverse proxy.
 */
internal fun newServerHttpClient(pin: ByteArray? = null) = HttpClient(OkHttp) {
    install(EnforceServerUrlPolicy)
    if (pin != null) install(RequireHttps)
    engine {
        config {
            // Let Ktor handle redirects so the policy checks each destination.
            followRedirects(false)
            if (pin != null) {
                val trust = PinnedServerTrust(pin)
                val tls = SSLContext.getInstance("TLS", fleetTlsProvider() ?: SSLContext.getDefault().provider)
                tls.init(null, arrayOf(trust), null)
                sslSocketFactory(tls.socketFactory, trust)
                // The pin replaces the name: the leaf names the endpoint id, not a host.
                hostnameVerifier { _, _ -> true }
                connectionSpecs(listOf(ConnectionSpec.Builder(ConnectionSpec.RESTRICTED_TLS).tlsVersions(TlsVersion.TLS_1_3).build()))
                protocols(listOf(Protocol.HTTP_1_1))
            }
        }
    }
    install(ContentNegotiation) { json(HeartbeatJson) }
    install(HttpTimeout) {
        requestTimeoutMillis = 15_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 10_000
    }
}

/**
 * The TLS provider for the fleet port. The platform stack has TLS 1.3 only from
 * Android 10 (API 29), and the app supports Android 8, so API 26 to 28 use the
 * bundled Conscrypt for this connection. It is not installed as a global
 * provider, so every other connection keeps the platform's stack. On the JVM
 * that runs the unit tests SDK_INT is 0, and the JVM's own TLS 1.3 is used.
 */
internal var fleetTlsProvider: () -> Provider? = {
    if (Build.VERSION.SDK_INT in 1 until Build.VERSION_CODES.Q) Conscrypt.newProvider() else null
}

/**
 * Accepts a server chain only by the pin (section 5.2, checks 1 to 5). An
 * [X509ExtendedTrustManager], so Android's TLS stack calls it as it is and adds
 * no host name check of its own. The phone is never a TLS server here.
 */
internal class PinnedServerTrust(private val pin: ByteArray) : X509ExtendedTrustManager() {
    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) =
        FleetPin.verifyChain(chain.orEmpty().map { it.encoded }, pin)

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) =
        checkServerTrusted(chain, authType)

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) =
        checkServerTrusted(chain, authType)

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) =
        throw CertificateException("this phone accepts no TLS clients")

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, socket: Socket?) =
        checkClientTrusted(chain, authType)

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?, engine: SSLEngine?) =
        checkClientTrusted(chain, authType)

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
