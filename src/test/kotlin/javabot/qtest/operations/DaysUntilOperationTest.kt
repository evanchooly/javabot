package javabot.qtest.operations

import com.antwerkz.sofia.Sofia
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import javabot.BaseTest
import javabot.operations.DaysUntilOperation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@QuarkusTest
class DaysUntilOperationTest : BaseTest() {
    @Inject private lateinit var operation: DaysUntilOperation

    @Test
    fun relativeToToday() {
        val today = LocalDate.now()
        val format = DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.ENGLISH)
        for (days in listOf(-400L, -1L, 0L, 1L, 10L, 400L)) {
            val date = today.plusDays(days)
            assertEquals(reply(days, date), ask(date.format(format)))
        }
    }

    @Test
    fun formats() {
        val christmas = LocalDate.of(2030, 12, 25)
        for (text in
            listOf(
                "2030/12/25",
                "Dec 25, '30",
                "25 Dec 2030",
                "Dec 25, 2030",
                "dec 25, 2030",
                "DEC 25, 2030",
            )) {
            assertEquals(reply(daysTo(christmas), christmas), ask(text), text)
        }
        val may = LocalDate.of(2030, 5, 5)
        assertEquals(reply(daysTo(may), may), ask("May 5, 2030"))
        assertEquals(reply(daysTo(may), may), ask("5 may 2030"))
    }

    @Test
    fun invalidDates() {
        for (text in listOf("whenever", "2030/13/01", "2030/02/30", "Feb 30, 2030", "Dec 25")) {
            assertEquals(Sofia.invalidDateFormat(TEST_USER_NICK), ask(text), text)
        }
    }

    @Test
    fun otherMessages() {
        assertEquals(0, operation.handleMessage(message("~days until")).size)
    }

    private fun ask(date: String) =
        operation.handleMessage(message("~days until $date")).single().value

    private fun daysTo(date: LocalDate) = ChronoUnit.DAYS.between(LocalDate.now(), date)

    private fun reply(days: Long, date: LocalDate) =
        Sofia.daysUntil(
            TEST_USER_NICK,
            days,
            Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant()),
        )
}
