package com.appcloner.domain.pipeline

import com.android.apksig.ApkSigner
import com.appcloner.util.SigningKeyManager
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ApkSigner @Inject constructor(
    private val signingKeyManager: SigningKeyManager
) {
    /**
     * Signs a single APK. Returns the signed APK file.
     */
    fun signApk(patchedApk: File, workDir: File): File {
        val signedApk = File(workDir, "signed_${patchedApk.name}")
        signSingle(patchedApk, signedApk)
        return signedApk
    }

    /**
     * Signs multiple APKs (base + splits). Returns list of signed files.
     */
    fun signAllApks(patchedApks: List<File>, workDir: File): List<File> {
        return patchedApks.map { apk ->
            val signed = File(workDir, "signed_${apk.name}")
            signSingle(apk, signed)
            signed
        }
    }

    private fun signSingle(input: File, output: File) {
        val privateKey = signingKeyManager.getOrCreateSigningKey()
        val certificate = signingKeyManager.getSigningCertificate()

        val signerConfig = ApkSigner.SignerConfig.Builder(
            "AppCloner",
            privateKey,
            listOf(certificate)
        ).build()

        val apkSigner = ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(input)
            .setOutputApk(output)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(false)
            .build()

        apkSigner.sign()
    }
}
