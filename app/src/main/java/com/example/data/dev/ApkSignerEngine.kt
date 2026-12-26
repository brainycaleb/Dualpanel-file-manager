package com.example.data.dev

import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.example.data.ops.OperationLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bouncycastle.asn1.x500.X500NameBuilder
import org.bouncycastle.asn1.x500.style.BCStyle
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
import java.security.Security
import java.security.cert.X509Certificate
import java.util.Date

data class KeystoreAliasInfo(
    val alias: String,
    val subjectDn: String,
    val validFrom: Date?,
    val validUntil: Date?,
    val sha256Fingerprint: String
)

data class ApkSignResult(
    val outputFile: File,
    val v1Signed: Boolean,
    val v2Signed: Boolean,
    val v3Signed: Boolean,
    val signerDn: String,
    val sha256Fingerprint: String
)

data class ApkSignerCertInfo(
    val subjectDn: String,
    val issuerDn: String,
    val validFrom: Date?,
    val validUntil: Date?,
    val sha256Fingerprint: String,
    val sha1Fingerprint: String,
    val serialHex: String
)

data class ApkVerificationReport(
    val fileName: String,
    val isVerified: Boolean,
    val v1Verified: Boolean,
    val v2Verified: Boolean,
    val v3Verified: Boolean,
    val v31Verified: Boolean,
    val signers: List<ApkSignerCertInfo>,
    val errors: List<String>,
    val warnings: List<String>
)

/**
 * Real Android APK Signer & Verifier powered by Google's `apksig` library and BouncyCastle
 * X.509 certificate generation. Supports APK Signature Schemes v1 (JAR), v2, and v3.
 *
 * Security notes:
 * - Keystore & key passwords are held strictly in memory for the duration of the call and never persisted or logged.
 * - Signed APKs are written to a new output file so the source APK is never overwritten destructively.
 */
object ApkSignerEngine {

    private fun ensureBcProvider() {
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(BouncyCastleProvider())
        }
    }

    private fun openKeyStore(keystoreFile: File, storePassword: CharArray): KeyStore {
        require(keystoreFile.exists() && keystoreFile.isFile) { "Keystore not found: ${keystoreFile.name}" }
        val ext = keystoreFile.extension.lowercase()
        val order = if (ext == "p12" || ext == "pfx") {
            listOf("PKCS12", "JKS", "BKS")
        } else if (ext == "jks" || ext == "keystore") {
            listOf("JKS", "PKCS12", "BKS")
        } else {
            listOf("PKCS12", "JKS", "BKS")
        }
        var lastErr: Exception? = null
        for (type in order) {
            try {
                val ks = KeyStore.getInstance(type)
                FileInputStream(keystoreFile).use { fis ->
                    ks.load(fis, storePassword)
                }
                return ks
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw IllegalArgumentException(
            lastErr?.message ?: "Unable to unlock keystore. Check password or keystore format (.p12 / .jks / .bks)."
        )
    }

    suspend fun listAliases(
        keystoreFile: File,
        storePassword: String
    ): Result<List<KeystoreAliasInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val pwd = storePassword.toCharArray()
            try {
                val ks = openKeyStore(keystoreFile, pwd)
                val out = mutableListOf<KeystoreAliasInfo>()
                val aliases = ks.aliases()
                while (aliases.hasMoreElements()) {
                    val alias = aliases.nextElement()
                    if (!ks.isKeyEntry(alias)) continue
                    val cert = ks.getCertificate(alias) as? X509Certificate
                    out.add(
                        KeystoreAliasInfo(
                            alias = alias,
                            subjectDn = cert?.subjectX500Principal?.name ?: "Unknown",
                            validFrom = cert?.notBefore,
                            validUntil = cert?.notAfter,
                            sha256Fingerprint = cert?.let { fingerprint(it, "SHA-256") }.orEmpty()
                        )
                    )
                }
                out
            } finally {
                pwd.fill('\u0000')
            }
        }
    }

    suspend fun generateKeystore(
        outputFile: File,
        alias: String,
        commonName: String,
        organization: String,
        country: String,
        storePassword: String,
        keyPassword: String,
        keySizeBits: Int = 2048,
        validityYears: Int = 25
    ): Result<KeystoreAliasInfo> = withContext(Dispatchers.IO) {
        runCatching {
            ensureBcProvider()
            val cleanAlias = alias.trim().ifBlank { "panevault" }
            require(storePassword.length >= 6) { "Keystore password must be at least 6 characters." }
            val effectiveKeyPwd = if (keyPassword.isBlank()) storePassword else keyPassword
            require(effectiveKeyPwd.length >= 6) { "Key password must be at least 6 characters." }
            val validSize = if (keySizeBits == 4096) 4096 else 2048
            val years = validityYears.coerceIn(1, 50)

            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(validSize, SecureRandom())
            val keyPair = kpg.generateKeyPair()

            val cn = commonName.trim().ifBlank { "PaneVault Developer" }
            val org = organization.trim().ifBlank { "Independent" }
            val c = country.trim().uppercase().take(2).ifBlank { "US" }
            val dn = X500NameBuilder(BCStyle.INSTANCE)
                .addRDN(BCStyle.CN, cn)
                .addRDN(BCStyle.O, org)
                .addRDN(BCStyle.C, c)
                .build()

            val now = System.currentTimeMillis()
            val notBefore = Date(now - 60_000L)
            val notAfter = Date(now + years.toLong() * 365L * 24L * 3600L * 1000L)
            val rawSerial = BigInteger(128, SecureRandom()).abs()
            val serial = if (rawSerial.signum() <= 0) BigInteger.ONE else rawSerial

            val builder = JcaX509v3CertificateBuilder(
                dn,
                serial,
                notBefore,
                notAfter,
                dn,
                keyPair.public
            )
            val signer = JcaContentSignerBuilder("SHA256withRSA")
                .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                .build(keyPair.private)
            val cert = JcaX509CertificateConverter()
                .setProvider(BouncyCastleProvider.PROVIDER_NAME)
                .getCertificate(builder.build(signer))

            val storePwdChars = storePassword.toCharArray()
            val keyPwdChars = effectiveKeyPwd.toCharArray()
            try {
                val ks = KeyStore.getInstance("PKCS12")
                ks.load(null, null)
                ks.setKeyEntry(cleanAlias, keyPair.private, keyPwdChars, arrayOf(cert))
                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { fos ->
                    ks.store(fos, storePwdChars)
                }
            } finally {
                storePwdChars.fill('\u0000')
                keyPwdChars.fill('\u0000')
            }

            OperationLog.action("ApkSigner", "Generated PKCS12 keystore", target = outputFile.name, detail = "alias=$cleanAlias, rsa=$validSize, years=$years")
            KeystoreAliasInfo(
                alias = cleanAlias,
                subjectDn = cert.subjectX500Principal.name,
                validFrom = cert.notBefore,
                validUntil = cert.notAfter,
                sha256Fingerprint = fingerprint(cert, "SHA-256")
            )
        }.onFailure { err ->
            OperationLog.error("ApkSigner", "Keystore generation failed: ${outputFile.name}", err)
        }
    }

    suspend fun signApk(
        inputApk: File,
        outputApk: File,
        keystoreFile: File,
        storePassword: String,
        alias: String,
        keyPassword: String,
        enableV1: Boolean = true,
        enableV2: Boolean = true,
        enableV3: Boolean = true
    ): Result<ApkSignResult> = withContext(Dispatchers.IO) {
        runCatching {
            require(inputApk.exists() && inputApk.isFile) { "Input APK not found: ${inputApk.name}" }
            require(enableV1 || enableV2 || enableV3) { "Enable at least one signature scheme (v1, v2, or v3)." }
            require(outputApk.canonicalPath != inputApk.canonicalPath) {
                "Choose a different output filename so the original APK is preserved."
            }

            val storePwdChars = storePassword.toCharArray()
            val keyPwdChars = (if (keyPassword.isBlank()) storePassword else keyPassword).toCharArray()
            try {
                val ks = openKeyStore(keystoreFile, storePwdChars)
                val targetAlias = alias.trim().ifBlank {
                    ks.aliases().toList().firstOrNull { ks.isKeyEntry(it) }
                        ?: error("No private key entries found in keystore.")
                }
                val privateKey = ks.getKey(targetAlias, keyPwdChars) as? PrivateKey
                    ?: error("Could not unlock key alias \"$targetAlias\". Check key password.")
                val chain = ks.getCertificateChain(targetAlias)
                    ?.mapNotNull { it as? X509Certificate }
                    ?.takeIf { it.isNotEmpty() }
                    ?: listOfNotNull(ks.getCertificate(targetAlias) as? X509Certificate)
                require(chain.isNotEmpty()) { "No X.509 certificate found for alias \"$targetAlias\"." }

                val signerConfig = ApkSigner.SignerConfig.Builder(targetAlias, privateKey, chain).build()
                val outParent = outputApk.absoluteFile.parentFile ?: error("Invalid output path")
                outParent.mkdirs()
                val tmpOut = File(outParent, ".pv_sign_${System.currentTimeMillis()}.apk")
                try {
                    ApkSigner.Builder(listOf(signerConfig))
                        .setInputApk(inputApk)
                        .setOutputApk(tmpOut)
                        .setV1SigningEnabled(enableV1)
                        .setV2SigningEnabled(enableV2)
                        .setV3SigningEnabled(enableV3)
                        .setCreatedBy("PaneVault APK Signer")
                        .build()
                        .sign()
                    if (!tmpOut.renameTo(outputApk)) {
                        if (outputApk.exists()) outputApk.delete()
                        if (!tmpOut.renameTo(outputApk)) {
                            tmpOut.copyTo(outputApk, overwrite = true)
                            tmpOut.delete()
                        }
                    }
                } finally {
                    if (tmpOut.exists()) tmpOut.delete()
                }

                val leaf = chain.first()
                OperationLog.action(
                    "ApkSigner",
                    "Signed APK",
                    target = outputApk.name,
                    detail = "input=${inputApk.name}, v1=$enableV1, v2=$enableV2, v3=$enableV3, alias=$targetAlias"
                )
                ApkSignResult(
                    outputFile = outputApk,
                    v1Signed = enableV1,
                    v2Signed = enableV2,
                    v3Signed = enableV3,
                    signerDn = leaf.subjectX500Principal.name,
                    sha256Fingerprint = fingerprint(leaf, "SHA-256")
                )
            } finally {
                storePwdChars.fill('\u0000')
                keyPwdChars.fill('\u0000')
            }
        }.onFailure { err ->
            OperationLog.error("ApkSigner", "APK signing failed: ${inputApk.name}", err)
        }
    }

    suspend fun verifyApk(apkFile: File): Result<ApkVerificationReport> = withContext(Dispatchers.IO) {
        runCatching {
            require(apkFile.exists() && apkFile.isFile) { "APK not found: ${apkFile.name}" }
            val result = ApkVerifier.Builder(apkFile)
                .build()
                .verify()
            val signers = result.signerCertificates.map { cert ->
                ApkSignerCertInfo(
                    subjectDn = cert.subjectX500Principal.name,
                    issuerDn = cert.issuerX500Principal.name,
                    validFrom = cert.notBefore,
                    validUntil = cert.notAfter,
                    sha256Fingerprint = fingerprint(cert, "SHA-256"),
                    sha1Fingerprint = fingerprint(cert, "SHA-1"),
                    serialHex = cert.serialNumber.toString(16).uppercase()
                )
            }
            val errors = result.errors.map { it.toString() }
            val warnings = result.warnings.map { it.toString() }
            OperationLog.action(
                "ApkSigner",
                "Verified APK signature",
                target = apkFile.name,
                detail = "verified=${result.isVerified}, v1=${result.isVerifiedUsingV1Scheme}, v2=${result.isVerifiedUsingV2Scheme}, v3=${result.isVerifiedUsingV3Scheme}, errors=${errors.size}"
            )
            ApkVerificationReport(
                fileName = apkFile.name,
                isVerified = result.isVerified,
                v1Verified = result.isVerifiedUsingV1Scheme,
                v2Verified = result.isVerifiedUsingV2Scheme,
                v3Verified = result.isVerifiedUsingV3Scheme,
                v31Verified = result.isVerifiedUsingV31Scheme,
                signers = signers,
                errors = errors,
                warnings = warnings
            )
        }.onFailure { err ->
            OperationLog.error("ApkSigner", "APK verification failed: ${apkFile.name}", err)
        }
    }

    private fun fingerprint(cert: X509Certificate, algorithm: String): String {
        val md = MessageDigest.getInstance(algorithm)
        return md.digest(cert.encoded).joinToString(":") { b -> "%02X".format(b) }
    }
}
