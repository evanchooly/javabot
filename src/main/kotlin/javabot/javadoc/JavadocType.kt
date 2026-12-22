package javabot.javadoc

import java.io.File
import java.util.jar.Manifest

enum class JavadocType {
    JAVA6,
    JAVA7,
    JAVA8,
    JAVA11,
    JAVA17;

    companion object {
        fun forVersion(version: String): JavadocType {
            return find(version)
                ?: throw IllegalArgumentException("unknown JDK version for javadoc:  $version")
        }

        /** The style of the links in javadoc from this JDK, such as 1.8.0_292, 11.0.2 or 21. */
        private fun find(jdkVersion: String?): JavadocType? {
            val number = jdkVersion?.removePrefix("1.")?.takeWhile { it.isDigit() }?.toIntOrNull()
            return when (number) {
                null -> null
                in 0..6 -> JAVA6
                7 -> JAVA7
                8,
                9 -> JAVA8
                in 10..16 -> JAVA11
                else -> JAVA17
            }
        }

        fun discover(root: File): JavadocType {
            val manFile = File(root, "META-INF/MANIFEST.MF")
            if (manFile.exists()) {
                val manifest = Manifest()
                manFile.inputStream().use { manifest.read(it) }
                val attributes = manifest.mainAttributes
                val type =
                    find(attributes.getValue("Build-Jdk"))
                        ?: find(attributes.getValue("Build-Jdk-Spec"))
                if (type != null) {
                    return type
                }
            }
            return when {
                File(root, "package-list").exists() -> JAVA8
                File(root, "element-list").exists() -> JAVA11
                else -> throw IllegalArgumentException("unknown JDK version for javadoc for $root")
            }
        }
    }
}
