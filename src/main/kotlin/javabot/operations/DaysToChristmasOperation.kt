package javabot.operations

import com.antwerkz.sofia.Sofia
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale
import javabot.Javabot
import javabot.Message
import javabot.dao.AdminDao

@Singleton
class DaysToChristmasOperation @Inject constructor(bot: Javabot, adminDao: AdminDao) :
    BotOperation(bot, adminDao) {
    override fun handleMessage(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        if ("countdown to christmas" == event.value.lowercase(Locale.getDefault())) {
            val today = LocalDate.now()
            val christmas = nextChristmas(today)
            val midnight = Date.from(christmas.atStartOfDay(ZoneId.systemDefault()).toInstant())
            responses.add(
                Message(
                    event,
                    Sofia.daysUntil(
                        event.user.nick,
                        ChronoUnit.DAYS.between(today, christmas),
                        midnight,
                    ),
                )
            )
        }
        return responses
    }
}

internal fun nextChristmas(today: LocalDate): LocalDate {
    val christmas = LocalDate.of(today.year, 12, 25)
    return if (christmas < today) christmas.plusYears(1) else christmas
}
