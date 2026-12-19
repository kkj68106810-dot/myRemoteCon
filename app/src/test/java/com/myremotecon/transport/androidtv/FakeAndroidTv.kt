package com.myremotecon.transport.androidtv

import com.myremotecon.protocol.Framing
import com.myremotecon.protocol.ProtobufReader
import com.myremotecon.protocol.ProtobufWriter
import com.myremotecon.protocol.androidtv.PairingSecret
import com.myremotecon.protocol.androidtv.PoloMessages
import com.myremotecon.protocol.androidtv.PoloPayload
import com.myremotecon.protocol.androidtv.RemoteFeature
import com.myremotecon.protocol.androidtv.RemoteIncomingType
import com.myremotecon.protocol.androidtv.RemoteMessages
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.util.Date
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread

class FakeAndroidTv {
    private val bc = BouncyCastleProvider()
    private val password = "tv".toCharArray()
    private val serverStore = createServerStore()
    val serverCertificate: X509Certificate = serverStore.getCertificate("tv") as X509Certificate
    private val running = AtomicBoolean(false)
    private val pairedClients = CopyOnWriteArrayList<ByteArray>()
    val presentedClientCerts = CopyOnWriteArrayList<X509Certificate>()
    val injectedKeys = CopyOnWriteArrayList<Int>()
    @Volatile var pairingCode: String = ""
        private set
    @Volatile var pairingNonce: ByteArray = byteArrayOf(0x1A, 0x2B)
    lateinit var pairSocket: SSLServerSocket
        private set
    lateinit var remoteSocket: SSLServerSocket
        private set

    val pairPort: Int get() = pairSocket.localPort
    val remotePort: Int get() = remoteSocket.localPort

    fun startServer() {
        running.set(true)
        pairSocket = serverSocket()
        remoteSocket = serverSocket()
        thread(name = "fake-tv-pair", isDaemon = true) { acceptLoop(pairSocket, pairing = true) }
        thread(name = "fake-tv-remote", isDaemon = true) { acceptLoop(remoteSocket, pairing = false) }
    }

    fun stop() {
        running.set(false)
        runCatching { pairSocket.close() }
        runCatching { remoteSocket.close() }
    }

    private fun acceptLoop(server: SSLServerSocket, pairing: Boolean) {
        while (running.get()) {
            val socket = try {
                server.accept() as SSLSocket
            } catch (_: Exception) {
                break
            }
            thread(isDaemon = true) {
                runCatching {
                    socket.soTimeout = 8_000
                    socket.startHandshake()
                    val clientCert = socket.session.peerCertificates.first() as X509Certificate
                    presentedClientCerts += clientCert
                    if (pairing) {
                        handlePairing(socket, clientCert)
                    } else {
                        handleRemote(socket, clientCert)
                    }
                }
                runCatching { socket.close() }
            }
        }
    }

    private fun handlePairing(socket: SSLSocket, clientCert: X509Certificate) {
        val input = socket.inputStream
        val output = socket.outputStream
        val request = PoloMessages.parse(Framing.readFrame(input))
        check(request.payload == PoloPayload.PAIRING_REQUEST)
        write(output, outer(11, ByteArray(0)))
        val options = PoloMessages.parse(Framing.readFrame(input))
        check(options.payload == PoloPayload.OPTIONS)
        write(output, outer(20, optionsPayload()))
        val configuration = PoloMessages.parse(Framing.readFrame(input))
        check(configuration.payload == PoloPayload.CONFIGURATION)
        write(output, outer(31, ByteArray(0)))
        pairingCode = issueCode(clientCert)
        val secretMessage = PoloMessages.parse(Framing.readFrame(input))
        check(secretMessage.payload == PoloPayload.SECRET)
        val expected = PairingSecret.compute(clientCert, serverCertificate, pairingCode)
        check(expected.checksumMatches)
        check(secretMessage.secret?.contentEquals(expected.secret) == true)
        pairedClients += clientCert.encoded
        write(output, secretAck(expected.secret))
    }

    private fun handleRemote(socket: SSLSocket, clientCert: X509Certificate) {
        if (pairedClients.none { it.contentEquals(clientCert.encoded) }) {
            socket.close()
            return
        }
        val input = socket.inputStream
        val output = socket.outputStream
        write(output, RemoteMessages.configure(RemoteFeature.CLIENT_FEATURES))
        val configureReply = RemoteMessages.parse(Framing.readFrame(input))
        check(configureReply.type == RemoteIncomingType.CONFIGURE)
        write(output, setActive())
        val activeReply = RemoteMessages.parse(Framing.readFrame(input))
        check(activeReply.type == RemoteIncomingType.SET_ACTIVE)
        write(output, remoteStart())
        socket.soTimeout = 4_000
        while (running.get() && !socket.isClosed) {
            val incoming = try {
                Framing.readFrame(input)
            } catch (_: Exception) {
                break
            }
            val fields = ProtobufReader(incoming).fields()
            val keyField = fields.firstOrNull { it.number == 10 } ?: continue
            val key = ProtobufReader(keyField.bytes).first(1)?.asInt() ?: continue
            injectedKeys += key
        }
    }

    private fun issueCode(clientCert: X509Certificate): String {
        val clientKey = clientCert.publicKey as RSAPublicKey
        val serverKey = serverCertificate.publicKey as RSAPublicKey
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.update(PairingSecret.unsignedBytes(clientKey.modulus))
        digest.update(PairingSecret.unsignedBytes(clientKey.publicExponent))
        digest.update(PairingSecret.unsignedBytes(serverKey.modulus))
        digest.update(PairingSecret.unsignedBytes(serverKey.publicExponent))
        digest.update(pairingNonce)
        val hash = digest.digest()
        return "%02X%02X%02X".format(hash[0].toInt() and 0xFF, pairingNonce[0].toInt() and 0xFF, pairingNonce[1].toInt() and 0xFF)
    }

    private fun serverSocket(): SSLServerSocket {
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(serverStore, password)
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
                if (chain.isEmpty()) throw java.security.cert.CertificateException("client cert required")
            }
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val context = javax.net.ssl.SSLContext.getInstance("TLSv1.2")
        context.init(kmf.keyManagers, arrayOf<TrustManager>(trustAll), SecureRandom())
        val server = context.serverSocketFactory.createServerSocket(0) as SSLServerSocket
        server.needClientAuth = true
        server.enabledProtocols = arrayOf("TLSv1.2")
        return server
    }

    private fun createServerStore(): KeyStore {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val keyPair = generator.generateKeyPair()
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            X500Name("CN=fake-android-tv"),
            BigInteger(160, SecureRandom()),
            Date(now - 86_400_000L),
            Date(now + 86_400_000L * 30),
            X500Name("CN=fake-android-tv"),
            keyPair.public,
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").setProvider(bc).build(keyPair.private)
        val certificate = JcaX509CertificateConverter().setProvider(bc).getCertificate(builder.build(signer))
        val store = KeyStore.getInstance("PKCS12")
        store.load(null, password)
        store.setKeyEntry("tv", keyPair.private, password, arrayOf(certificate))
        return store
    }

    private fun write(output: java.io.OutputStream, payload: ByteArray) {
        output.write(Framing.encode(payload))
        output.flush()
    }

    private fun outer(field: Int, payload: ByteArray): ByteArray {
        return ProtobufWriter().apply {
            writeVarint(1, 2)
            writeVarint(2, 200)
            writeMessage(field, payload)
        }.toByteArray()
    }

    private fun optionsPayload(): ByteArray {
        val encoding = ProtobufWriter().apply {
            writeVarint(1, 3)
            writeVarint(2, 6)
        }.toByteArray()
        return ProtobufWriter().apply {
            writeMessage(2, encoding)
            writeVarint(3, 2)
        }.toByteArray()
    }

    private fun secretAck(secret: ByteArray): ByteArray {
        val payload = ProtobufWriter().apply { writeBytes(1, secret) }.toByteArray()
        return outer(41, payload)
    }

    private fun setActive(): ByteArray {
        val payload = ProtobufWriter().apply { writeVarint(1, RemoteFeature.CLIENT_FEATURES) }.toByteArray()
        return ProtobufWriter().apply { writeMessage(2, payload) }.toByteArray()
    }

    private fun remoteStart(): ByteArray {
        val payload = ProtobufWriter().apply { writeBool(1, true) }.toByteArray()
        return ProtobufWriter().apply { writeMessage(40, payload) }.toByteArray()
    }
}
