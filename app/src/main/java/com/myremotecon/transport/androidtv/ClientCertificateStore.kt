package com.myremotecon.transport.androidtv

import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Principal
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManager
import javax.net.ssl.X509ExtendedKeyManager
import javax.net.ssl.X509TrustManager

class ClientCertificateStore(
    private val file: File,
    private val subjectName: String,
) {
    private val password = "myremotecon".toCharArray()
    private val bc = BouncyCastleProvider()

    fun certificate(): X509Certificate {
        ensure()
        return keyStore().getCertificate(ALIAS) as X509Certificate
    }

    fun sslContext(): SSLContext {
        ensure()
        val store = keyStore()
        val keyManager = ClientKeyManager(store, ALIAS, password)
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        return SSLContext.getInstance("TLSv1.2").apply {
            init(arrayOf(keyManager), arrayOf<TrustManager>(trustAll), SecureRandom())
        }
    }

    private fun ensure() {
        if (file.exists() && file.length() > 0L) {
            val store = runCatching { keyStore() }.getOrNull()
            if (store?.containsAlias(ALIAS) == true && store.getKey(ALIAS, password) != null) {
                return
            }
        }
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val keyPair = generator.generateKeyPair()
        val now = System.currentTimeMillis()
        val builder = JcaX509v3CertificateBuilder(
            X500Name("CN=$subjectName"),
            BigInteger(160, SecureRandom()),
            Date(now - 86_400_000L),
            Date(now + 10L * 365 * 86_400_000L),
            X500Name("CN=$subjectName"),
            keyPair.public,
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").setProvider(bc).build(keyPair.private)
        val certificate = JcaX509CertificateConverter().setProvider(bc).getCertificate(builder.build(signer))
        val store = KeyStore.getInstance("PKCS12")
        store.load(null, password)
        store.setKeyEntry(ALIAS, keyPair.private, password, arrayOf(certificate))
        file.parentFile?.mkdirs()
        file.outputStream().use { store.store(it, password) }
    }

    private fun keyStore(): KeyStore {
        val store = KeyStore.getInstance("PKCS12")
        file.inputStream().use { store.load(it, password) }
        return store
    }

    companion object {
        private const val ALIAS = "client"
    }
}

private class ClientKeyManager(
    private val keyStore: KeyStore,
    private val alias: String,
    private val password: CharArray,
) : X509ExtendedKeyManager() {
    override fun getClientAliases(keyType: String?, issuers: Array<Principal>?): Array<String> = arrayOf(alias)

    override fun chooseClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        socket: Socket?,
    ): String = alias

    override fun chooseEngineClientAlias(
        keyType: Array<out String>?,
        issuers: Array<out Principal>?,
        engine: SSLEngine?,
    ): String = alias

    override fun getServerAliases(keyType: String?, issuers: Array<Principal>?): Array<String> = arrayOf(alias)

    override fun chooseServerAlias(keyType: String?, issuers: Array<Principal>?, socket: Socket?): String = alias

    override fun getCertificateChain(alias: String?): Array<X509Certificate> {
        return keyStore.getCertificateChain(this.alias)
            ?.map { it as X509Certificate }
            ?.toTypedArray()
            ?: emptyArray()
    }

    override fun getPrivateKey(alias: String?): PrivateKey {
        return keyStore.getKey(this.alias, password) as PrivateKey
    }
}
