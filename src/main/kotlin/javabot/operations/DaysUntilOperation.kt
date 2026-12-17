package javabot.operations

import com.antwerkz.sofia.Sofia
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao

@Singleton
class DaysUntilOperation @Inject constructor(bot: Javabot, adminDao: AdminDao) :
    BotOperation(bot, adminDao) {
    companion object {
        private const val PREFIX = "days until "

        // STRICT so that dates like Feb 30 are rejected instead of moved to the end of the month
        private val formats =
            listOf("uuuu/MM/dd", "MMM d, ''uu", "d MMM uuuu", "MMM d, uuuu").map {
                DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern(it)
                    .toFormatter(Locale.ENGLISH)
                    .withResolverStyle(ResolverStyle.STRICT)
            }
    }

    override fun handleMessage(event: Message): List<Message> {
        if (!event.value.startsWith(PREFIX, ignoreCase = true)) {
            return emptyList()
        }
        val nick = event.user.nick
        val date =
            parse(event.value.substring(PREFIX.length))
                ?: return listOf(Message(event, Sofia.invalidDateFormat(nick)))
        val days = ChronoUnit.DAYS.between(LocalDate.now(), date)
        val midnight = Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant())
        return listOf(Message(event, Sofia.daysUntil(nick, days, midnight)))
    }

    private fun parse(text: String): LocalDate? =
        formats.firstNotNullOfOrNull {
            try {
                LocalDate.parse(text, it)
            } catch (e: DateTimeParseException) {
                null
            }
        }
}
