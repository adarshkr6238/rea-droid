package com.example.engine

import com.android.apksig.ApkSigner
import com.android.apksig.ApkVerifier
import com.example.data.local.SigningKeyEntity
import com.example.data.model.SignatureVerificationResult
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
import java.util.Date

object ApkSignerEngine {

  /**
   * Generates a self-signed PKCS#12 keystore directly on-device using BouncyCastle.
   */
  fun generateKeystore(
    outputFile: File,
    alias: String,
    commonName: String,
    organization: String,
    storePassword: String,
    keyPassword: String,
    validityYears: Int = 25,
  ): SigningKeyEntity {
    outputFile.parentFile?.mkdirs()
    val keyPairGen = KeyPairGenerator.getInstance("RSA")
    keyPairGen.initialize(2048, SecureRandom())
    val keyPair = keyPairGen.generateKeyPair()

    val now = System.currentTimeMillis()
    val notBefore = Date(now - 60_000L)
    val notAfter = Date(now + validityYears.toLong() * 365L * 24L * 60L * 60L * 1000L)
    val subject = X500Name("CN=$commonName, O=$organization, C=US")
    val serial = BigInteger(64, SecureRandom())

    val certBuilder = JcaX509v3CertificateBuilder(
      subject,
      serial,
      notBefore,
      notAfter,
      subject,
      keyPair.public,
    )
    val contentSigner = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
    val certHolder = certBuilder.build(contentSigner)
    val cert = JcaX509CertificateConverter().getCertificate(certHolder)

    val keyStore = KeyStore.getInstance("PKCS12")
    keyStore.load(null, null)
    keyStore.setKeyEntry(alias, keyPair.private, keyPassword.toCharArray(), arrayOf(cert))
    FileOutputStream(outputFile).use { fos ->
      keyStore.store(fos, storePassword.toCharArray())
    }

    return SigningKeyEntity(
      label = "$commonName ($alias)",
      alias = alias,
      algorithm = "RSA-2048 / SHA256",
      subjectDn = "CN=$commonName, O=$organization",
      keystorePath = outputFile.absolutePath,
      storeType = "PKCS12",
      isActive = false,
    )
  }

  /**
   * Inspects an imported keystore (.jks / .p12 / .bks) to discover its first key alias.
   */
  fun inspectImportedKeystore(
    keystoreFile: File,
    storePassword: String,
    preferredAlias: String?,
  ): Pair<String, String> {
    val types = listOf("PKCS12", "JKS", "BKS")
    for (type in types) {
      try {
        val ks = KeyStore.getInstance(type)
        FileInputStream(keystoreFile).use { fis -> ks.load(fis, storePassword.toCharArray()) }
        val aliases = ks.aliases().toList()
        val chosen = preferredAlias?.takeIf { it.isNotBlank() && ks.containsAlias(it) }
          ?: aliases.firstOrNull { ks.isKeyEntry(it) }
          ?: aliases.firstOrNull()
        if (chosen != null) return type to chosen
      } catch (_: Throwable) {
      }
    }
    throw IllegalArgumentException("Could not unlock keystore with provided password or unsupported format.")
  }

  fun signApk(
    inputApk: File,
    outputApk: File,
    keyEntity: SigningKeyEntity,
    storePassword: String,
    keyPassword: String,
    minSdk: Int = 24,
  ): SignatureVerificationResult {
    val ks = KeyStore.getInstance(keyEntity.storeType)
    FileInputStream(File(keyEntity.keystorePath)).use { fis ->
      ks.load(fis, storePassword.toCharArray())
    }
    val privateKey = ks.getKey(keyEntity.alias, keyPassword.toCharArray()) as? PrivateKey
      ?: throw IllegalStateException("Alias '${keyEntity.alias}' does not contain a private key.")
    val certs = ks.getCertificateChain(keyEntity.alias)
      ?.mapNotNull { it as? X509Certificate }
      .orEmpty()
    if (certs.isEmpty()) {
      throw IllegalStateException("No X.509 certificate chain found for alias '${keyEntity.alias}'.")
    }

    outputApk.parentFile?.mkdirs()
    val signerConfig = ApkSigner.SignerConfig.Builder("CERT", privateKey, certs).build()
    val apkSigner = ApkSigner.Builder(listOf(signerConfig))
      .setInputApk(inputApk)
      .setOutputApk(outputApk)
      .setMinSdkVersion(minSdk.coerceAtLeast(24))
      .setV1SigningEnabled(true)
      .setV2SigningEnabled(true)
      .setV3SigningEnabled(true)
      .build()
    apkSigner.sign()

    return verifyApk(outputApk)
  }

  fun verifyApk(apkFile: File): SignatureVerificationResult {
    if (!apkFile.exists()) {
      return SignatureVerificationResult(
        isSigned = false,
        verified = false,
        schemes = emptyList(),
        signerSubject = "None",
        sha256Fingerprint = "-",
        details = "APK file not found",
      )
    }
    return try {
      val result = ApkVerifier.Builder(apkFile).build().verify()
      val schemes = buildList {
        if (result.isVerifiedUsingV1Scheme) add("v1")
        if (result.isVerifiedUsingV2Scheme) add("v2")
        if (result.isVerifiedUsingV3Scheme) add("v3")
        if (result.isVerifiedUsingV4Scheme) add("v4")
      }
      val cert = result.signerCertificates.firstOrNull()
      val sha256 = cert?.let { sha256Hex(it.encoded) } ?: "-"
      val subject = cert?.subjectX500Principal?.name ?: "Unsigned"
      val errorMsg = result.errors.joinToString("; ") { it.toString() }
      SignatureVerificationResult(
        isSigned = cert != null || schemes.isNotEmpty(),
        verified = result.isVerified,
        schemes = schemes,
        signerSubject = subject,
        sha256Fingerprint = sha256,
        details = if (result.isVerified) {
          "Verified (${schemes.joinToString("+").ifEmpty { "signed" }})"
        } else {
          errorMsg.ifBlank { "APK is unsigned or signature verification failed" }
        },
      )
    } catch (t: Throwable) {
      SignatureVerificationResult(
        isSigned = false,
        verified = false,
        schemes = emptyList(),
        signerSubject = "Unknown",
        sha256Fingerprint = "-",
        details = t.message ?: "Verification error",
      )
    }
  }

  private fun sha256Hex(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString(":") { "%02X".format(it) }
  }
}
