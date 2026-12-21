package com.example

import com.example.engine.ApkSignerEngine
import com.example.engine.AxmlDecoder
import com.example.engine.JadxEngine
import com.example.engine.JavaCompilerEngine
import com.example.engine.SmaliToolchain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ReaToolchainTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  @Test
  fun `end to end java ecj d8 smali jadx axml and apksig pipeline works`() {
    val root = tempFolder.newFolder("rea_test")
    val javaDir = File(root, "java/com/rea/test").apply { mkdirs() }
    val classesDir = File(root, "classes")
    val dexDir = File(root, "dex")
    val stubJar = File(root, "stubs/android_stubs.jar")

    File(javaDir, "HelloRea.java").writeText(
      """
      package com.rea.test;

      public class HelloRea {
          public String greet(String name) {
              return "Hello " + name;
          }
      }
      """.trimIndent()
    )

    // 1. ECJ + D8 Java -> DEX
    val compileResult = JavaCompilerEngine.compileJavaToDex(
      javaSourceDir = File(root, "java"),
      classesOutputDir = classesDir,
      dexOutputDir = dexDir,
      stubJarFile = stubJar,
      minSdk = 24,
    )
    assertTrue("ECJ+D8 failed: ${compileResult.rawLog}", compileResult.success)
    val dexFile = compileResult.outputDexFile!!
    assertTrue("classes.dex must exist", dexFile.exists())

    // 2. Baksmali -> Smali -> Smali assemble
    val smaliDir = File(root, "smali")
    val classCount = SmaliToolchain.disassembleDex(dexFile, smaliDir)
    assertTrue("Expected >= 1 disassembled class", classCount >= 1)
    val smaliFile = File(smaliDir, "com/rea/test/HelloRea.smali")
    assertTrue("HelloRea.smali should exist", smaliFile.exists())

    val reassembledDex = File(root, "reassembled.dex")
    val assembleRes = SmaliToolchain.assembleSmaliDir(smaliDir, reassembledDex)
    assertTrue("Smali assemble failed: ${assembleRes.rawLog}", assembleRes.success)

    // 3. JADX Decompile DEX -> Java
    val jadxOutDir = File(root, "jadx_java")
    val jadxRes = JadxEngine.decompileSingleClass(reassembledDex, "com.rea.test.HelloRea", jadxOutDir)
    assertTrue("JADX decompile failed: ${jadxRes.errorMessage}", jadxRes.success)
    assertTrue("Expected greet method in JADX output", jadxRes.javaCode.contains("greet"))

    // 4. Binary AXML encode & decode
    val axmlBytes = AxmlDecoder.encodeSimpleManifest(
      packageName = "com.rea.test",
      appLabel = "REA Test",
      activityClassName = "com.rea.test.HelloRea",
    )
    val decoded = AxmlDecoder.decode(axmlBytes)
    assertEquals("com.rea.test", decoded.packageName)
    assertTrue(decoded.xmlText.contains("com.rea.test.HelloRea"))

    // 5. Package APK, generate PKCS12 keystore, sign with apksig & verify
    val unsignedApk = File(root, "unsigned.apk")
    ZipOutputStream(FileOutputStream(unsignedApk)).use { zos ->
      zos.putNextEntry(ZipEntry("AndroidManifest.xml"))
      zos.write(axmlBytes)
      zos.closeEntry()
      zos.putNextEntry(ZipEntry("classes.dex"))
      zos.write(reassembledDex.readBytes())
      zos.closeEntry()
    }

    val keystoreFile = File(root, "test.p12")
    val keyEntity = ApkSignerEngine.generateKeystore(
      outputFile = keystoreFile,
      alias = "testkey",
      commonName = "REA Test",
      organization = "REA",
      storePassword = "password",
      keyPassword = "password",
    )
    val signedApk = File(root, "signed.apk")
    val verify = ApkSignerEngine.signApk(
      inputApk = unsignedApk,
      outputApk = signedApk,
      keyEntity = keyEntity,
      storePassword = "password",
      keyPassword = "password",
    )
    assertTrue("Signed APK should verify cleanly: ${verify.details}", verify.verified)
  }

  @Test
  fun `all ai providers expose default model in presets`() {
    com.example.data.model.AiProvider.entries.forEach { provider ->
      assertTrue(
        "${provider.name} default model missing from hintModels",
        provider.hintModels.contains(provider.defaultModel),
      )
    }
  }
}
