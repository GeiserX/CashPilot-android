package com.cashpilot.android

import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsParameters
import com.sun.net.httpserver.HttpsServer
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.net.InetSocketAddress
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

internal fun ed25519(): KeyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()

internal fun ec(curve: String = "secp256r1"): KeyPair =
    KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec(curve)) }.generateKeyPair()

internal fun raw(kp: KeyPair): ByteArray = SubjectPublicKeyInfo.getInstance(kp.public.encoded).publicKeyData.octets

private fun hex(b: ByteArray) = b.joinToString("") { "%02x".format(it.toInt() and 0xff) }

private val notBefore = Date(1767225600000L) // 2026-01-01
private val notAfter = Date(253402300799000L) // 9999-12-31T23:59:59Z

internal fun identityCert(id: KeyPair, signer: KeyPair = id): X509Certificate {
    val name = X500Name("CN=${hex(raw(id))}")
    val holder = JcaX509v3CertificateBuilder(name, BigInteger.ONE, notBefore, notAfter, name, id.public)
        .addExtension(Extension.basicConstraints, true, BasicConstraints(0))
        .addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.keyCertSign))
        .build(JcaContentSignerBuilder("Ed25519").build(signer.private))
    return JcaX509CertificateConverter().getCertificate(holder)
}

internal fun leafCert(id: KeyPair, leaf: KeyPair, signer: KeyPair = id): X509Certificate {
    val name = X500Name("CN=${hex(raw(id))}")
    val holder = JcaX509v3CertificateBuilder(name, BigInteger.TWO, notBefore, notAfter, name, leaf.public)
        .addExtension(Extension.basicConstraints, true, BasicConstraints(false))
        .addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.digitalSignature))
        .build(JcaContentSignerBuilder("Ed25519").build(signer.private))
    return JcaX509CertificateConverter().getCertificate(holder)
}

internal class TestFleetIdentity(val id: KeyPair, val leaf: KeyPair, val chain: List<X509Certificate>) {
    val pin: String get() = hex(raw(id))
}

internal fun testFleetIdentity(): TestFleetIdentity {
    val id = ed25519()
    val leaf = ec()
    return TestFleetIdentity(id, leaf, listOf(leafCert(id, leaf), identityCert(id)))
}

/** A loopback HTTPS fixture with the fleet port's certificate chain and TLS version. */
internal fun testFleetServer(
    identity: TestFleetIdentity,
    versions: Array<String> = arrayOf("TLSv1.3"),
): HttpsServer {
    val ks = KeyStore.getInstance("PKCS12").apply {
        load(null, null)
        setKeyEntry("leaf", identity.leaf.private, CharArray(0), identity.chain.toTypedArray())
    }
    val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(ks, CharArray(0)) }
    val tls = SSLContext.getInstance("TLS").apply { init(kmf.keyManagers, null, null) }
    val http = HttpsServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    http.httpsConfigurator = object : HttpsConfigurator(tls) {
        override fun configure(params: HttpsParameters) {
            params.setSSLParameters(tls.defaultSSLParameters.apply { protocols = versions })
        }
    }
    return http
}
