package javabot.qtest.javadoc

import java.io.File
import java.nio.file.Path
import javabot.javadoc.JavadocType
import javabot.javadoc.JavadocType.Companion.discover
import javabot.javadoc.JavadocType.Companion.forVersion
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class JavadocTypeTest {
    @TempDir private lateinit var folder: Path

    @ParameterizedTest
    @CsvSource(
        "1.6.0_45, JAVA6",
        "1.7.0_80, JAVA7",
        "1.8.0_292, JAVA8",
        "9.0.4, JAVA8",
        "11.0.2, JAVA11",
        "17.0.1, JAVA17",
        "21, JAVA17",
        "25-ea, JAVA17",
    )
    fun knowsTheVersionThatBuiltTheJar(version: String, type: JavadocType) {
        manifest("Build-Jdk: $version")
        assertEquals(type, discover(folder.toFile()))
        manifest("Build-Jdk-Spec: $version")
        assertEquals(type, discover(folder.toFile()))
        assertEquals(type, forVersion(version))
    }

    @Test
    fun looksAtTheFilesWhenTheManifestDoesNotSay() {
        for (line in listOf("Created-By: Gradle", "Build-Jdk: unknown")) {
            manifest(line)
            val packageList = File(folder.toFile(), "package-list")
            packageList.writeText("")
            assertEquals(JavadocType.JAVA8, discover(folder.toFile()))
            packageList.delete()
            File(folder.toFile(), "element-list").writeText("")
            assertEquals(JavadocType.JAVA11, discover(folder.toFile()))
        }
    }

    @Test
    fun rejectsAVersionWithoutANumber() {
        assertThrows(IllegalArgumentException::class.java) { forVersion("latest") }
    }

    private fun manifest(line: String) {
        val file = File(folder.toFile(), "META-INF/MANIFEST.MF")
        file.parentFile.mkdirs()
        file.writeText("Manifest-Version: 1.0\n$line\n")
    }
}
