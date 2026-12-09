package com.markbencze.apktoolkit.engine

import android.content.Context
import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.markbencze.apktoolkit.model.SignatureAnalysisResult
import com.markbencze.apktoolkit.model.SignerCertInfo
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ApkSignerEngine(private val context: Context) {

    private val keystoreFile: File
        get() = File(context.filesDir, "keystore/apktoolkit_debug.p12")

    private val storePassword = "apktoolkit".toCharArray()
    private val keyAlias = "apktoolkit_key"

    /**
     * Generates or loads a persistent PKCS#12 test signing keypair on-device so APKs can be
     * signed and installed immediately without external keystores.
     */
    fun getOrCreateSignerConfig(): ApkSigner.SignerConfig {
        keystoreFile.parentFile?.mkdirs()
        val keyStore = KeyStore.getInstance("PKCS12")

        if (keystoreFile.exists()) {
            FileInputStream(keystoreFile).use { fis ->
                keyStore.load(fis, storePassword)
            }
        } else {
            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048, SecureRandom())
            val keyPair = kpg.generateKeyPair()

            val now = System.currentTimeMillis()
            val startDate = Date(now - 86_400_000L)
            val endDate = Date(now + 365L * 25 * 86_400_000L)
            val dnName = X500Name("CN=APK Toolkit Local Signer, O=APK Toolkit, C=CA")
            val serial = BigInteger(64, SecureRandom())

            val certBuilder = JcaX509v3CertificateBuilder(
                dnName,
                serial,
                startDate,
                endDate,
                dnName,
                keyPair.public
            )
            val contentSigner = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
            val cert = JcaX509CertificateConverter().getCertificate(certBuilder.build(contentSigner))

            keyStore.load(null, null)
            keyStore.setKeyEntry(keyAlias, keyPair.private, storePassword, arrayOf(cert))
            FileOutputStream(keystoreFile).use { fos ->
                keyStore.store(fos, storePassword)
            }
        }

        val privateKey = keyStore.getKey(keyAlias, storePassword) as PrivateKey
        val certChain = keyStore.getCertificateChain(keyAlias)
            .map { it as X509Certificate }

        return ApkSigner.SignerConfig.Builder("APKToolkit", privateKey, certChain).build()
    }

    fun signApk(
        alignedInputApk: File,
        signedOutputApk: File,
        enableV1: Boolean = true,
        enableV2: Boolean = true,
        enableV3: Boolean = true,
        onLog: (String) -> Unit = {}
    ): Boolean {
        return try {
            onLog("[Signer] Loading signing certificate...")
            val signerConfig = getOrCreateSignerConfig()

            onLog("[Signer] Signing ${alignedInputApk.name} (v1=$enableV1, v2=$enableV2, v3=$enableV3)...")
            val signer = ApkSigner.Builder(listOf(signerConfig))
                .setInputApk(alignedInputApk)
                .setOutputApk(signedOutputApk)
                .setV1SigningEnabled(enableV1)
                .setV2SigningEnabled(enableV2)
                .setV3SigningEnabled(enableV3)
                .setCreatedBy("APK Toolkit")
                .build()

            signer.sign()
            onLog("[Signer] Signed APK ready: ${signedOutputApk.name}")
            true
        } catch (e: Exception) {
            onLog("[Signer] Error: ${e.message}")
            false
        }
    }

    fun analyzeSignatures(apkFile: File): SignatureAnalysisResult {
        return try {
            val verifier = ApkVerifier.Builder(apkFile).build()
            val result = verifier.verify()

            val schemes = buildList {
                if (result.isVerifiedUsingV1Scheme) add("V1 (JAR Signature)")
                if (result.isVerifiedUsingV2Scheme) add("V2 (APK Signature Scheme v2)")
                if (result.isVerifiedUsingV3Scheme) add("V3 (Key Rotation Support)")
                if (result.isVerifiedUsingV4Scheme) add("V4 (Streaming Signature)")
            }

            val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val certs = result.signerCertificates.map { cert ->
                SignerCertInfo(
                    subjectDn = cert.subjectX500Principal.name,
                    issuerDn = cert.issuerX500Principal.name,
                    serialNumberHex = cert.serialNumber.toString(16).uppercase(Locale.US),
                    validFrom = dateFmt.format(cert.notBefore),
                    validUntil = dateFmt.format(cert.notAfter),
                    sha256Fingerprint = digestHex(cert.encoded, "SHA-256"),
                    sha1Fingerprint = digestHex(cert.encoded, "SHA-1"),
                    publicKeyAlgorithm = cert.publicKey.algorithm
                )
            }

            val errors = result.allErrors.map { it.toString() }

            SignatureAnalysisResult(
                fileName = apkFile.name,
                isValid = result.isVerified,
                verifiedSchemes = schemes,
                signerCertificates = certs,
                errors = errors
            )
        } catch (e: Exception) {
            SignatureAnalysisResult(
                fileName = apkFile.name,
                isValid = false,
                verifiedSchemes = emptyList(),
                signerCertificates = emptyList(),
                errors = listOf(e.message ?: "Unknown verification error")
            )
        }
    }

    private fun digestHex(data: ByteArray, algorithm: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(data)
        return digest.joinToString(":") { "%02X".format(it) }
    }
}
