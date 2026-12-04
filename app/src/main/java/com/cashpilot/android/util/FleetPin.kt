package com.cashpilot.android.util

import org.bouncycastle.asn1.ASN1ObjectIdentifier
import org.bouncycastle.asn1.x509.Certificate
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.security.cert.CertificateException

/**
 * The server's fleet identity, and the check a phone runs on the chain the
 * fleet port sends (docs/fleet-transport.md in the server repository,
 * sections 3.2, 4 and 5.2).
 *
 * The server's identity is an Ed25519 key. Its endpoint id is the 32-byte
 * public key as 64 lowercase hex characters, shown on the server's Fleet page
 * and copied as `CASHPILOT_UI_KEY`. The fleet port sends two certificates:
 * a TLS leaf with a P-256 key, then the identity certificate, self-signed with
 * the Ed25519 key, which also signs the leaf. The phone pins the Ed25519 key.
 * Names, dates and certificate authorities play no part.
 *
 * The certificates are read with BouncyCastle's ASN.1 parser and the Ed25519
 * signatures checked with its [Ed25519Signer], because Android 8 to 12 have no
 * Ed25519 in the platform.
 */
object FleetPin {

    private val ED25519 = ASN1ObjectIdentifier("1.3.101.112")
    private val EC_PUBLIC_KEY = ASN1ObjectIdentifier("1.2.840.10045.2.1")
    private val P256 = ASN1ObjectIdentifier("1.2.840.10045.3.1.7")
    private val HEX64 = Regex("[0-9a-f]{64}")

    /**
     * The 32 bytes of an endpoint id, or null when [value] is not one: after
     * trimming and lowercasing, exactly 64 characters from `0-9a-f`. The short
     * form and anything else are refused.
     */
    fun parseEndpointId(value: String): ByteArray? {
        val v = value.trim().lowercase()
        if (!HEX64.matches(v)) return null
        return ByteArray(32) { i -> v.substring(2 * i, 2 * i + 2).toInt(16).toByte() }
    }

    /** The stored form of an endpoint id typed as [value]: trimmed and lowercase. */
    fun normalise(value: String): String = value.trim().lowercase()

    /**
     * Checks 1 to 5 of section 5.2 on the DER certificates the server sent, in
     * the order it sent them. Throws [CertificateException] with the reason when
     * one fails. Check 6, that the handshake completes, is the TLS stack's: it
     * proves the server holds the leaf's private key.
     */
    @Throws(CertificateException::class)
    fun verifyChain(chain: List<ByteArray>, pinned: ByteArray) {
        // 1. Exactly two certificates: [leaf, identity certificate].
        if (chain.size != 2) throw PinMismatch("want 2 certificates, got ${chain.size}")
        val leaf = parse(chain[0])
        val identity = parse(chain[1])
        // 2. The identity certificate holds an Ed25519 key, and it is the pinned one.
        val idKey = identity.subjectPublicKeyInfo
        if (idKey.algorithm.algorithm != ED25519) throw PinMismatch("identity certificate key is not Ed25519")
        val raw = idKey.publicKeyData.octets
        if (raw.size != 32 || !raw.contentEquals(pinned)) throw PinMismatch("identity ${hex(raw).take(10)} is not the pinned server")
        val pub = Ed25519PublicKeyParameters(raw, 0)
        // 3. The identity certificate's self-signature verifies with that key.
        if (!signedBy(identity, pub)) throw PinMismatch("identity certificate self-signature does not verify")
        // 4. The leaf is signed by that key.
        if (!signedBy(leaf, pub)) throw PinMismatch("leaf is not signed by the pinned identity")
        // 5. The leaf's key is ECDSA P-256.
        val leafAlg = leaf.subjectPublicKeyInfo.algorithm
        if (leafAlg.algorithm != EC_PUBLIC_KEY || leafAlg.parameters?.toASN1Primitive() != P256) {
            throw PinMismatch("leaf key is not P-256")
        }
    }

    private fun parse(der: ByteArray): Certificate = try {
        Certificate.getInstance(der)
    } catch (e: Exception) {
        throw PinMismatch("certificate does not parse: ${e.javaClass.simpleName}")
    }

    private fun signedBy(cert: Certificate, key: Ed25519PublicKeyParameters): Boolean {
        if (cert.signatureAlgorithm.algorithm != ED25519) return false
        val tbs = cert.tbsCertificate.getEncoded("DER")
        val signer = Ed25519Signer()
        signer.init(false, key)
        signer.update(tbs, 0, tbs.size)
        return signer.verifySignature(cert.signature.octets)
    }

    private fun hex(b: ByteArray): String = b.joinToString("") { "%02x".format(it.toInt() and 0xff) }

    /** The server's chain failed the pin: it is not the server the phone was given. */
    class PinMismatch(reason: String) : CertificateException("fleet pin: $reason")
}
