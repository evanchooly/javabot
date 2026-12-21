package javabot.qtest.operations

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import java.time.LocalDate
import javabot.BaseTest
import javabot.operations.DaysToChristmasOperation
import javabot.operations.DaysUntilOperation
import javabot.operations.nextChristmas
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@QuarkusTest
class DaysToChristmasOperationTest : BaseTest() {
    @Inject private lateinit var operation: DaysToChristmasOperation
    @Inject private lateinit var daysUntil: DaysUntilOperation

    @Test
    fun agreesWithDaysUntil() {
        val christmas = nextChristmas(LocalDate.now())
        assertEquals(
            daysUntil.handleMessage(message("~days until ${christmas.year}/12/25"))[0].value,
            operation.handleMessage(message("~countdown to christmas"))[0].value,
        )
    }

    @Test
    fun movesToNextYearAfterChristmas() {
        val christmas = LocalDate.of(2026, 12, 25)
        assertEquals(christmas, nextChristmas(LocalDate.of(2026, 1, 1)))
        assertEquals(christmas, nextChristmas(christmas))
        assertEquals(LocalDate.of(2027, 12, 25), nextChristmas(LocalDate.of(2026, 12, 26)))
    }
}
