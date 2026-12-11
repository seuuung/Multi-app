package com.multiclone.app.engine.apk

import android.content.Context
import com.android.apksig.ApkSigner
import com.multiclone.app.engine.security.KeystoreSecretBox
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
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
import java.util.Base64
import java.util.Date

data class SigningKeyMaterial(
    val privateKey: PrivateKey,
    val certificate: X509Certificate,
    val sha256Fingerprint: String
)

/**
 * 기기별 자체 RSA 서명 키스토어를 관리하고,
 * Google apksig로 APK Signature Scheme v1/v2/v3 서명을 수행합니다.
 */
class ApkSignerManager(
    private val keystoreFile: File,
    private val passwordProvider: () -> CharArray
) {

    constructor(context: Context) : this(
        keystoreFile = File(File(context.filesDir, "keystore").apply { mkdirs() }, KEYSTORE_FILE_NAME),
        passwordProvider = { loadOrCreateKeystorePassword(context) }
    )

    @Synchronized
    fun getOrCreateKeyMaterial(): SigningKeyMaterial {
        val password = passwordProvider()
        if (keystoreFile.exists()) {
            return loadKeyMaterial(password)
        }
        return generateAndSaveKeyMaterial(password)
    }

    @Synchronized
    fun regenerateKeyMaterial(): SigningKeyMaterial {
        if (keystoreFile.exists()) {
            keystoreFile.delete()
        }
        return generateAndSaveKeyMaterial(passwordProvider())
    }

    fun signApk(inputApk: File, outputApk: File, minSdkVersion: Int = 24) {
        val material = getOrCreateKeyMaterial()
        outputApk.parentFile?.mkdirs()

        val signerConfig = ApkSigner.SignerConfig.Builder(
            KEY_ALIAS,
            material.privateKey,
            listOf(material.certificate)
        ).build()

        val signer = ApkSigner.Builder(listOf(signerConfig))
            .setInputApk(inputApk)
            .setOutputApk(outputApk)
            .setMinSdkVersion(minSdkVersion)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()

        signer.sign()
    }

    private fun loadKeyMaterial(password: CharArray): SigningKeyMaterial {
        val keyStore = KeyStore.getInstance(KEYSTORE_TYPE)
        FileInputStream(keystoreFile).use { fis ->
            keyStore.load(fis, password)
        }
        val key = keyStore.getKey(KEY_ALIAS, password) as PrivateKey
        val cert = keyStore.getCertificate(KEY_ALIAS) as X509Certificate
        return SigningKeyMaterial(
            privateKey = key,
            certificate = cert,
            sha256Fingerprint = computeSha256Fingerprint(cert)
        )
    }

    private fun generateAndSaveKeyMaterial(password: CharArray): SigningKeyMaterial {
        val keyPairGen = KeyPairGenerator.getInstance("RSA")
        keyPairGen.initialize(2048, SecureRandom())
        val keyPair = keyPairGen.generateKeyPair()

        val now = System.currentTimeMillis()
        val notBefore = Date(now - 24L * 60 * 60 * 1000)
        val notAfter = Date(now + 25L * 365 * 24 * 60 * 60 * 1000)
        val serial = BigInteger(128, SecureRandom()).abs()
        val subject = X500Name("CN=MultiClone Local Signer, O=MultiClone, C=KR")

        val bcProvider = BouncyCastleProvider()
        val certBuilder = JcaX509v3CertificateBuilder(
            subject,
            serial,
            notBefore,
            notAfter,
            subject,
            keyPair.public
        )
        val contentSigner = JcaContentSignerBuilder("SHA256WithRSA")
            .setProvider(bcProvider)
            .build(keyPair.private)
        val certHolder = certBuilder.build(contentSigner)
        val certificate = JcaX509CertificateConverter()
            .setProvider(bcProvider)
            .getCertificate(certHolder)

        val keyStore = KeyStore.getInstance(KEYSTORE_TYPE)
        keyStore.load(null, null)
        keyStore.setKeyEntry(KEY_ALIAS, keyPair.private, password, arrayOf(certificate))

        keystoreFile.parentFile?.mkdirs()
        FileOutputStream(keystoreFile).use { fos ->
            keyStore.store(fos, password)
        }

        return SigningKeyMaterial(
            privateKey = keyPair.private,
            certificate = certificate,
            sha256Fingerprint = computeSha256Fingerprint(certificate)
        )
    }

    private fun computeSha256Fingerprint(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.joinToString(":") { byte -> "%02X".format(byte) }
    }

    companion object {
        private const val KEYSTORE_TYPE = "PKCS12"
        private const val KEYSTORE_FILE_NAME = "multiclone_signer.p12"
        private const val KEY_ALIAS = "multiclone_local_key"
        private const val PREF_NAME = "multiclone_signing_prefs"
        private const val PREF_KEY_PASS_LEGACY = "keystore_secret"
        private const val PREF_KEY_PASS_ENC = "keystore_secret_enc"
        private const val SECRET_KEY_ALIAS = "multiclone_signer_pass_aes_key"

        private fun loadOrCreateKeystorePassword(context: Context): CharArray {
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val secretBox = KeystoreSecretBox(SECRET_KEY_ALIAS)

            // 1) 이미 Keystore로 암호화된 비밀번호가 있으면 복호화해 반환
            val encrypted = prefs.getString(PREF_KEY_PASS_ENC, null)
            if (!encrypted.isNullOrEmpty()) {
                val decrypted = runCatching { secretBox.decrypt(encrypted) }.getOrNull()
                if (!decrypted.isNullOrEmpty()) {
                    return decrypted.toCharArray()
                }
            }

            // 2) 기존 평문 키가 있으면 기존 복제본 서명 호환을 유지하며 즉시 암호화 마이그레이션
            val legacyPlain = prefs.getString(PREF_KEY_PASS_LEGACY, null)
            if (!legacyPlain.isNullOrEmpty()) {
                runCatching {
                    val migrated = secretBox.encrypt(legacyPlain)
                    prefs.edit()
                        .putString(PREF_KEY_PASS_ENC, migrated)
                        .remove(PREF_KEY_PASS_LEGACY)
                        .apply()
                }
                return legacyPlain.toCharArray()
            }

            // 3) 신규 무작위 비밀번호 생성 후 Android Keystore(AES-256-GCM)로 암호화 저장
            val randomBytes = ByteArray(24)
            SecureRandom().nextBytes(randomBytes)
            val generated = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes)
            val cipherText = secretBox.encrypt(generated)
            prefs.edit()
                .putString(PREF_KEY_PASS_ENC, cipherText)
                .remove(PREF_KEY_PASS_LEGACY)
                .apply()
            return generated.toCharArray()
        }
    }
}
