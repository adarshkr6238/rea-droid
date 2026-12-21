package com.example.engine

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.lang.reflect.Modifier
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a lightweight compile-time Android & Java API stub JAR directly from the
 * live ART runtime via reflection so ECJ and D8 can compile Java source code 100% on-device
 * without requiring an external desktop android.jar.
 */
object StubJarBuilder {

  private val CORE_CLASSES = listOf(
    "java.lang.Object",
    "java.lang.String",
    "java.lang.CharSequence",
    "java.lang.Comparable",
    "java.lang.Iterable",
    "java.lang.Runnable",
    "java.lang.Throwable",
    "java.lang.Exception",
    "java.lang.RuntimeException",
    "java.lang.IllegalArgumentException",
    "java.lang.IllegalStateException",
    "java.lang.NullPointerException",
    "java.lang.System",
    "java.lang.Math",
    "java.lang.StringBuilder",
    "java.lang.StringBuffer",
    "java.lang.Boolean",
    "java.lang.Integer",
    "java.lang.Long",
    "java.lang.Float",
    "java.lang.Double",
    "java.lang.Number",
    "java.lang.Class",
    "java.lang.Enum",
    "java.lang.Override",
    "java.lang.Deprecated",
    "java.lang.SuppressWarnings",
    "java.io.Serializable",
    "java.io.PrintStream",
    "java.io.File",
    "java.io.InputStream",
    "java.io.OutputStream",
    "java.util.List",
    "java.util.ArrayList",
    "java.util.Map",
    "java.util.HashMap",
    "java.util.Set",
    "java.util.HashSet",
    "java.util.Collection",
    "java.util.Collections",
    "java.util.Arrays",
    "java.util.Objects",
    "android.os.Bundle",
    "android.os.Handler",
    "android.os.Looper",
    "android.content.Context",
    "android.content.ContextWrapper",
    "android.content.Intent",
    "android.content.SharedPreferences",
    "android.app.Activity",
    "android.app.Application",
    "android.app.Service",
    "android.view.ContextThemeWrapper",
    "android.view.View",
    "android.view.View\$OnClickListener",
    "android.view.ViewGroup",
    "android.view.ViewGroup\$LayoutParams",
    "android.widget.LinearLayout",
    "android.widget.LinearLayout\$LayoutParams",
    "android.widget.FrameLayout",
    "android.widget.TextView",
    "android.widget.Button",
    "android.widget.EditText",
    "android.widget.Toast",
    "android.widget.ScrollView",
    "android.graphics.Color",
    "android.util.Log",
  )

  fun ensureStubJar(targetJar: File): File {
    if (targetJar.exists() && targetJar.length() > 1024L) {
      return targetJar
    }
    targetJar.parentFile?.mkdirs()
    val emitted = LinkedHashSet<String>()
    ZipOutputStream(FileOutputStream(targetJar)).use { zos ->
      for (name in CORE_CLASSES) {
        emitClassHierarchy(name, emitted, zos)
      }
    }
    return targetJar
  }

  private fun emitClassHierarchy(
    className: String,
    emitted: MutableSet<String>,
    zos: ZipOutputStream,
  ) {
    if (!emitted.add(className)) return
    val clazz = try {
      Class.forName(className, false, StubJarBuilder::class.java.classLoader)
    } catch (_: Throwable) {
      return
    }
    clazz.superclass?.let { emitClassHierarchy(it.name, emitted, zos) }
    clazz.interfaces.forEach { emitClassHierarchy(it.name, emitted, zos) }

    val internalName = clazz.name.replace('.', '/')
    val bytes = emitStubClassBytes(clazz)
    zos.putNextEntry(ZipEntry("$internalName.class"))
    zos.write(bytes)
    zos.closeEntry()
  }

  private fun emitStubClassBytes(clazz: Class<*>): ByteArray {
    val cp = ConstantPool()
    val thisClassIdx = cp.addClass(clazz.name.replace('.', '/'))
    val superName = clazz.superclass?.name?.replace('.', '/')
      ?: if (clazz.isInterface) "java/lang/Object" else null
    val superClassIdx = if (superName != null) cp.addClass(superName) else 0
    val interfaceIdxs = clazz.interfaces.map { cp.addClass(it.name.replace('.', '/')) }

    // Fields (public/protected non-synthetic)
    val fields = clazz.declaredFields
      .filter { !it.isSynthetic && (Modifier.isPublic(it.modifiers) || Modifier.isProtected(it.modifiers)) }
      .take(40)
    data class FieldInfo(val flags: Int, val nameIdx: Int, val descIdx: Int)
    val fieldInfos = fields.map { f ->
      FieldInfo(
        flags = f.modifiers and 0x50DF,
        nameIdx = cp.addUtf8(f.name),
        descIdx = cp.addUtf8(typeDescriptor(f.type)),
      )
    }

    // Constructors + Methods
    data class MethodInfo(val flags: Int, val nameIdx: Int, val descIdx: Int, val isAbstract: Boolean)
    val methodInfos = mutableListOf<MethodInfo>()

    if (!clazz.isInterface) {
      clazz.declaredConstructors
        .filter { !it.isSynthetic && (Modifier.isPublic(it.modifiers) || Modifier.isProtected(it.modifiers)) }
        .take(16)
        .forEach { c ->
          val desc = buildString {
            append('(')
            c.parameterTypes.forEach { append(typeDescriptor(it)) }
            append(")V")
          }
          methodInfos += MethodInfo(
            flags = c.modifiers and 0x1FFF,
            nameIdx = cp.addUtf8("<init>"),
            descIdx = cp.addUtf8(desc),
            isAbstract = false,
          )
        }
    }

    val seenMethods = HashSet<String>()
    clazz.declaredMethods
      .filter {
        !it.isSynthetic &&
          !it.isBridge &&
          (Modifier.isPublic(it.modifiers) || Modifier.isProtected(it.modifiers))
      }
      .take(64)
      .forEach { m ->
        val desc = buildString {
          append('(')
          m.parameterTypes.forEach { append(typeDescriptor(it)) }
          append(')')
          append(typeDescriptor(m.returnType))
        }
        val sig = "${m.name}$desc"
        if (seenMethods.add(sig)) {
          val isAbs = Modifier.isAbstract(m.modifiers) || clazz.isInterface
          methodInfos += MethodInfo(
            flags = (m.modifiers and 0x1FFF),
            nameIdx = cp.addUtf8(m.name),
            descIdx = cp.addUtf8(desc),
            isAbstract = isAbs,
          )
        }
      }

    val codeAttrNameIdx = if (methodInfos.any { !it.isAbstract }) cp.addUtf8("Code") else 0

    val out = ByteArrayOutputStream()
    val dos = DataOutputStream(out)
    dos.writeInt(0xCAFEBABE.toInt())
    dos.writeShort(0) // minor
    dos.writeShort(55) // Java 11 bytecode version
    cp.writeTo(dos)

    var classFlags = clazz.modifiers and 0x7631
    if (!clazz.isInterface) classFlags = classFlags or 0x0020 // ACC_SUPER
    dos.writeShort(classFlags)
    dos.writeShort(thisClassIdx)
    dos.writeShort(superClassIdx)
    dos.writeShort(interfaceIdxs.size)
    interfaceIdxs.forEach { dos.writeShort(it) }

    dos.writeShort(fieldInfos.size)
    fieldInfos.forEach { f ->
      dos.writeShort(f.flags)
      dos.writeShort(f.nameIdx)
      dos.writeShort(f.descIdx)
      dos.writeShort(0)
    }

    dos.writeShort(methodInfos.size)
    methodInfos.forEach { m ->
      dos.writeShort(m.flags)
      dos.writeShort(m.nameIdx)
      dos.writeShort(m.descIdx)
      if (m.isAbstract || Modifier.isNative(m.flags)) {
        dos.writeShort(0)
      } else {
        // Minimal valid Code attribute: aconst_null; athrow (works for any return type!)
        dos.writeShort(1)
        dos.writeShort(codeAttrNameIdx)
        val bytecode = byteArrayOf(0x01, 0xBF.toByte()) // aconst_null, athrow
        dos.writeInt(12 + bytecode.size)
        dos.writeShort(1) // max_stack
        dos.writeShort(16) // max_locals
        dos.writeInt(bytecode.size)
        dos.write(bytecode)
        dos.writeShort(0) // exception_table_length
        dos.writeShort(0) // attributes_count
      }
    }
    dos.writeShort(0) // class attributes
    dos.flush()
    return out.toByteArray()
  }

  private fun typeDescriptor(type: Class<*>): String =
    when {
      type == Void.TYPE -> "V"
      type == Boolean::class.javaPrimitiveType -> "Z"
      type == Byte::class.javaPrimitiveType -> "B"
      type == Short::class.javaPrimitiveType -> "S"
      type == Char::class.javaPrimitiveType -> "C"
      type == Int::class.javaPrimitiveType -> "I"
      type == Long::class.javaPrimitiveType -> "J"
      type == Float::class.javaPrimitiveType -> "F"
      type == Double::class.javaPrimitiveType -> "D"
      type.isArray -> type.name.replace('.', '/')
      else -> "L${type.name.replace('.', '/')};"
    }

  private class ConstantPool {
    private val entries = mutableListOf<ByteArray>()
    private val utf8Cache = HashMap<String, Int>()
    private val classCache = HashMap<String, Int>()

    fun addUtf8(value: String): Int {
      utf8Cache[value]?.let { return it }
      val baos = ByteArrayOutputStream()
      val dos = DataOutputStream(baos)
      dos.writeByte(1) // CONSTANT_Utf8
      dos.writeUTF(value)
      entries += baos.toByteArray()
      val idx = entries.size
      utf8Cache[value] = idx
      return idx
    }

    fun addClass(internalName: String): Int {
      classCache[internalName]?.let { return it }
      val nameIdx = addUtf8(internalName)
      val baos = ByteArrayOutputStream()
      val dos = DataOutputStream(baos)
      dos.writeByte(7) // CONSTANT_Class
      dos.writeShort(nameIdx)
      entries += baos.toByteArray()
      val idx = entries.size
      classCache[internalName] = idx
      return idx
    }

    fun writeTo(dos: DataOutputStream) {
      dos.writeShort(entries.size + 1)
      entries.forEach { dos.write(it) }
    }
  }
}
