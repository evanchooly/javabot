package javabot.qtest.operations

import com.antwerkz.sofia.Sofia
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import javabot.BaseTest
import javabot.dao.JavadocClassDao
import javabot.operations.JavadocOperation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@QuarkusTest
class JavadocOperationTest : BaseTest() {
    companion object {
        val STRING_URL = "java.base/java/lang/String.html#"
    }

    @Inject private lateinit var operation: JavadocOperation
    @Inject private lateinit var javadocClassDao: JavadocClassDao

    @BeforeEach
    fun jdk() {
        loadApi("JDK", version = "11")
    }

    @Test
    fun constructors() {
        scanForResponse(
            operation.handleMessage(message("~javadoc String(char[])")),
            "$STRING_URL<init>(char[])",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc java.lang.String(char[])")),
            "$STRING_URL<init>(char[])",
        )
    }

    @Test
    fun methods() {
        scanForResponse(
            operation.handleMessage(message("~javadoc String.split(String)")),
            "${STRING_URL}split(java.lang.String)",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc -jdk String.split(String)")),
            "${STRING_URL}split(java.lang.String)",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc String.split(java.lang.String)")),
            "${STRING_URL}split(java.lang.String)",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc String.join(*)")),
            "${STRING_URL}join(",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc String.split(*)")),
            "${STRING_URL}split(java.lang.String)",
        )
    }

    @Test
    fun nestedClasses() {
        scanForResponse(
            operation.handleMessage(message("~javadoc Map.Entry")),
            "java/util/Map.Entry.html",
        )
    }

    @Test
    fun format() {
        scanForResponse(
            operation.handleMessage(message("~javadoc String.format(*)")),
            "java/lang/String.html#format(java.util.Locale,java.lang.String,java.lang.Object...)",
        )
    }

    @Test
    fun doFinal() {
        scanForResponse(
            operation.handleMessage(message("~javadoc String.valueOf(*)")),
            Sofia.tooManyResults(TEST_USER.nick),
        )
    }

    @Test
    fun fields() {
        scanForResponse(
            operation.handleMessage(message("~javadoc System.in")),
            "java/lang/System.html#in",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc Integer.MAX_VALUE")),
            "java/lang/Integer.html#MAX_VALUE",
        )
        scanForResponse(
            operation.handleMessage(message("~javadoc -jdk System.in")),
            "java/lang/System.html#in",
        )
    }

    @Test
    fun inherited() {
        scanForResponse(
            operation.handleMessage(message("~javadoc ArrayList.listIterator(*)")),
            "java/util/ArrayList.html#listIterator(int)",
        )
    }

    @Test
    fun methodsOfInterfacesAndSuperclasses() {
        fun pages(key: String) =
            operation.handle(null, key).map { it.substringAfter("/java/util/") }

        assertEquals(listOf("Collection.html#stream()"), pages("List.stream()"))
        for (list in listOf("ArrayList", "LinkedList")) {
            assertEquals(listOf("AbstractCollection.html#toString()"), pages("$list.toString()"))
        }
        // Collection has one too, but List is nearer
        assertEquals(listOf("List.html#spliterator()"), pages("AbstractList.spliterator()"))
        // Map has one too, but SortedMap overrides it
        assertEquals(
            listOf("SortedMap.html#values()"),
            pages("java.util.concurrent.ConcurrentNavigableMap.values()"),
        )
        // nested interfaces have a $ in the class file
        assertEquals(
            listOf("Map.Entry.html#comparingByKey()"),
            pages("AbstractMap.SimpleEntry.comparingByKey()"),
        )
    }

    @Test
    fun onlyTheNearestOfOverriddenMethods() {
        assertEquals(
            listOf("ArrayList.html#size()"),
            operation.handle(null, "ArrayList.size()").map { it.substringAfterLast("/") },
        )
        assertEquals(
            listOf("ArrayList.html#listIterator()", "ArrayList.html#listIterator(int)"),
            operation
                .handle(null, "ArrayList.listIterator(*)")
                .map { it.substringAfterLast("/") }
                .sorted(),
        )
    }

    @Test
    fun packagePrivate() {
        scanForResponse(
            operation.handleMessage(message("~javadoc ASCII)")),
            "I have no documentation for ASCII",
        )
    }
}
