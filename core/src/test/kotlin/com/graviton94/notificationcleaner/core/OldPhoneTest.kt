package com.graviton94.notificationcleaner.core

import java.io.DataInputStream
import java.io.File
import java.math.BigInteger
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The app runs from Android 8, while this module compiles against a much newer Java: what an old phone lacks only fails there. */
class OldPhoneTest {
    @Test fun rootMatchesTheLibrary() {
        val random = Random(7)
        for (n in 0L..5_000L) assertEquals(BigInteger.valueOf(n).sqrt(), floorSqrt(BigInteger.valueOf(n)))
        repeat(4_000) {
            val n = BigInteger(1 + random.nextInt(400), random); val square = n * n
            assertEquals(n.sqrt(), floorSqrt(n))
            assertEquals(n, floorSqrt(square))
            if (n.signum() > 0) assertEquals(n - BigInteger.ONE, floorSqrt(square - BigInteger.ONE))
        }
    }

    @Test fun nothingNewerThanTheOldestPhone() {
        val root = File(Engine::class.java.protectionDomain.codeSource.location.toURI())
        val classes = root.walk().filter { it.extension == "class" }.toList()
        assertTrue(classes.size > 100, "found ${classes.size} classes in $root")
        val found = classes.filter { file -> DESKTOP.none { file.name.startsWith(it) } }
            .flatMap { file -> calls(file).filter { it in LATE }.map { "${file.name}: $it" } }
        assertEquals(emptyList(), found)
    }

    /** Every class.member a class file names, from its constant pool. */
    private fun calls(file: File): Set<String> = DataInputStream(file.inputStream().buffered()).use { input ->
        input.skipBytes(8)
        val size = input.readUnsignedShort()
        val text = arrayOfNulls<String>(size); val link = IntArray(size); val members = mutableListOf<Pair<Int, Int>>()
        var i = 1
        while (i < size) {
            when (val tag = input.readUnsignedByte()) {
                1 -> text[i] = input.readUTF()
                3, 4, 17, 18 -> input.skipBytes(4)
                5, 6 -> { input.skipBytes(8); i++ }
                7, 8, 16, 19, 20 -> link[i] = input.readUnsignedShort()
                9, 10, 11 -> members += input.readUnsignedShort() to input.readUnsignedShort()
                12 -> { link[i] = input.readUnsignedShort(); input.skipBytes(2) }
                15 -> input.skipBytes(3)
                else -> error("constant $tag in ${file.name}")
            }
            i++
        }
        members.mapTo(mutableSetOf()) { (owner, name) -> "${text[link[owner]]}.${text[link[name]]}" }
    }

    private companion object {
        /** The dev server and the ranking verifier run on a computer. */
        val DESKTOP = listOf("DevServer", "DevFriends", "RankReplay")
        val LATE = buildSet {
            fun late(owner: String, vararg names: String) = names.forEach { add("$owner.$it") }
            late("java/math/BigInteger", "TWO", "sqrt", "sqrtAndRemainder", "parallelMultiply")
            late("java/math/BigDecimal", "TWO", "sqrt")
            late("java/lang/String", "isBlank", "strip", "stripLeading", "stripTrailing", "repeat", "lines", "formatted", "indent", "transform", "chars")
            late("java/lang/Math", "clamp", "ceilDiv", "ceilMod", "fma", "unsignedMultiplyHigh", "absExact")
            for (list in listOf("List", "ArrayList", "Deque", "LinkedHashSet", "LinkedHashMap", "SequencedCollection")) late("java/util/$list",
                "of", "copyOf", "getFirst", "getLast", "removeFirst", "removeLast", "addFirst", "addLast", "reversed", "firstEntry", "lastEntry")
            late("java/util/Set", "of", "copyOf"); late("java/util/Map", "of", "ofEntries", "entry", "copyOf")
            late("java/util/Optional", "isEmpty", "or", "stream", "ifPresentOrElse"); late("java/util/stream/Stream", "toList", "takeWhile", "dropWhile")
            late("java/io/InputStream", "readAllBytes", "readNBytes", "transferTo")
            late("java/nio/file/Files", "readString", "writeString", "mismatch"); late("java/nio/file/Path", "of")
        }
    }
}
