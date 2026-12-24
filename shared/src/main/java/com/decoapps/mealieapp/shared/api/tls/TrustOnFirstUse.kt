package com.decoapps.mealieapp.shared.api.tls

import android.annotation.SuppressLint
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.net.InetSocketAddress
import java.net.URI
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLPeerUnverifiedException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.time.Instant

// Trust on first use (TOFU) for self-signed or otherwise untrusted HTTPS servers.
//
// The user approves one exact certificate, identified by the SHA-256 of its DER
// encoding (the fingerprint browsers show). From then on the app trusts what
// Android trusts plus that one certificate, also when its name does not match
// the address (self-signed certificates are often used by IP). Any other
// certificate is refused with CertificatePinMismatchException.

/** "AB:CD:...": SHA-256 of the certificate's DER encoding. */
fun X509Certificate.sha256Fingerprint(): String =
    MessageDigest.getInstance("SHA-256").digest(encoded).joinToString(":") { "%02X".format(it) }

/** The server presented a certificate other than the one the user approved. */
class CertificatePinMismatchException(val expected: String, val actual: String) :
    CertificateException("Server certificate changed: expected $expected, got $actual")

/** What the user sees before trusting a certificate. */
data class CertificateInfo(
    val sha256: String,
    val subject: String,
    val issuer: String,
    val validFrom: Instant,
    val validUntil: Instant,
) {
    val selfSigned get() = subject == issuer

    companion object {
        fun of(certificate: X509Certificate) = CertificateInfo(
            sha256 = certificate.sha256Fingerprint(),
            subject = certificate.subjectX500Principal.name,
            issuer = certificate.issuerX500Principal.name,
            validFrom = Instant.fromEpochMilliseconds(certificate.notBefore.time),
            validUntil = Instant.fromEpochMilliseconds(certificate.notAfter.time),
        )
    }
}

/** Trusts what the system trusts, plus exactly the certificate with fingerprint [pinnedSha256]. */
class PinningTrustManager(
    private val pinnedSha256: String,
    private val system: X509TrustManager = systemTrustManager(),
) : X509TrustManager {

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        try {
            system.checkServerTrusted(chain, authType)
        } catch (e: CertificateException) {
            val actual = chain.firstOrNull()?.sha256Fingerprint() ?: throw e
            if (actual != pinnedSha256) throw CertificatePinMismatchException(pinnedSha256, actual)
        }
    }

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
        system.checkClientTrusted(chain, authType)

    override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
}

/**
 * OkHttp engine for a server. With [pinnedSha256] it also trusts that certificate,
 * whatever its name; without, it is the plain system trust.
 */
fun mealieEngine(pinnedSha256: String?): HttpClientEngine = OkHttp.create {
    if (pinnedSha256 != null) config { trustCertificate(pinnedSha256) }
}

/** Trusts what the system trusts, plus the certificate with this fingerprint, whatever its name. */
fun OkHttpClient.Builder.trustCertificate(pinnedSha256: String): OkHttpClient.Builder {
    val trustManager = PinningTrustManager(pinnedSha256)
    val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustManager), null) }
    return sslSocketFactory(context.socketFactory, trustManager)
        .hostnameVerifier(pinnedHostnameVerifier(pinnedSha256))
}

/** The system's name check, or the approved certificate whatever its name. */
fun pinnedHostnameVerifier(
    pinnedSha256: String,
    system: HostnameVerifier = HttpsURLConnection.getDefaultHostnameVerifier(),
) = HostnameVerifier { host, session ->
    system.verify(host, session) || runCatching {
        (session.peerCertificates.first() as X509Certificate).sha256Fingerprint() == pinnedSha256
    }.getOrDefault(false)
}

/** True when [this] failed because the server's certificate is not trusted (unknown issuer, or a name mismatch). */
fun Throwable.isUntrustedCertificate(): Boolean =
    causes().none { it is CertificatePinMismatchException } &&
        causes().any { it is CertificateException || it is SSLPeerUnverifiedException }

/** The [CertificatePinMismatchException] behind [this], if any. */
fun Throwable.pinMismatch(): CertificatePinMismatchException? =
    causes().filterIsInstance<CertificatePinMismatchException>().firstOrNull()

private fun Throwable.causes(): Sequence<Throwable> = generateSequence(this) { it.cause.takeIf { c -> c !== it } }.take(10)

/**
 * Reads the certificate [baseUrl]'s server presents, without trusting it, so the
 * user can decide. Nothing is sent over this connection.
 */
suspend fun fetchServerCertificate(baseUrl: String): CertificateInfo = withContext(Dispatchers.IO) {
    val uri = URI(baseUrl)
    val host = requireNotNull(uri.host) { "No host in $baseUrl" }
    val port = if (uri.port > 0) uri.port else 443
    val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(InspectOnly), null) }
    (context.socketFactory.createSocket() as SSLSocket).use { socket ->
        if (!host.isIpAddress()) {
            socket.sslParameters = socket.sslParameters.apply { serverNames = listOf(SNIHostName(host)) }
        }
        socket.connect(InetSocketAddress(host, port), PROBE_TIMEOUT_MS)
        socket.soTimeout = PROBE_TIMEOUT_MS
        socket.startHandshake()
        CertificateInfo.of(socket.session.peerCertificates.first() as X509Certificate)
    }
}

private const val PROBE_TIMEOUT_MS = 10_000

private fun String.isIpAddress() = ':' in this || all { it.isDigit() || it == '.' }

/** Accepts any certificate: used only to read the certificate and show it, never to send data. */
@SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
private object InspectOnly : X509TrustManager {
    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

private fun systemTrustManager(): X509TrustManager =
    TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        .apply { init(null as KeyStore?) }
        .trustManagers
        .filterIsInstance<X509TrustManager>()
        .first()
