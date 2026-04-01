package com.appcloner.util

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Date
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages a file-based PKCS12 keystore for APK signing.
 * We can't use Android Keystore because apksig needs
 * exportable private key bytes for signing.
 */
@Singleton
class SigningKeyManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        private const val KEYSTORE_FILE = "appcloner.p12"
        private const val KEY_ALIAS = "appcloner_signing_key"
        private const val KEYSTORE_PASSWORD = "appcloner"
    }

    private val keystoreFile: File
        get() = File(context.filesDir, KEYSTORE_FILE)

    private val password: CharArray
        get() = KEYSTORE_PASSWORD.toCharArray()

    fun getOrCreateSigningKey(): PrivateKey {
        val ks = loadOrCreateKeyStore()
        return ks.getKey(KEY_ALIAS, password) as PrivateKey
    }

    fun getSigningCertificate(): X509Certificate {
        val ks = loadOrCreateKeyStore()
        return ks.getCertificate(KEY_ALIAS) as X509Certificate
    }

    private fun loadOrCreateKeyStore(): KeyStore {
        val ks = KeyStore.getInstance("PKCS12")

        if (keystoreFile.exists()) {
            FileInputStream(keystoreFile).use { ks.load(it, password) }
            if (ks.containsAlias(KEY_ALIAS)) {
                return ks
            }
        } else {
            ks.load(null, password)
        }

        // Generate a new RSA-2048 key pair
        val keyPairGen = KeyPairGenerator.getInstance("RSA")
        keyPairGen.initialize(2048)
        val keyPair: KeyPair = keyPairGen.generateKeyPair()

        // Create a self-signed certificate
        val cert = generateSelfSignedCert(keyPair)

        ks.setKeyEntry(KEY_ALIAS, keyPair.private, password, arrayOf(cert))

        // Save to disk
        FileOutputStream(keystoreFile).use { ks.store(it, password) }

        return ks
    }

    private fun generateSelfSignedCert(keyPair: KeyPair): X509Certificate {
        val issuer = X500Name("CN=AppCloner")
        val serial = BigInteger.valueOf(System.currentTimeMillis())
        val notBefore = Date()
        val notAfter = Date(System.currentTimeMillis() + 25L * 365 * 24 * 60 * 60 * 1000)

        val certBuilder: X509v3CertificateBuilder = JcaX509v3CertificateBuilder(
            issuer,
            serial,
            notBefore,
            notAfter,
            issuer,
            keyPair.public
        )

        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        val certHolder = certBuilder.build(signer)

        return JcaX509CertificateConverter().getCertificate(certHolder)
    }
}
