package javabot.qtest.operations

import com.antwerkz.sofia.Sofia
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date
import javabot.BaseTest
import javabot.dao.ShunDao
import javabot.model.JavabotUser
import javabot.model.Shun
import javabot.operations.IgnoreOperation
import javabot.operations.ShunOperation
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@QuarkusTest
class ShunOperationTest : BaseTest() {
    @Inject private lateinit var operation: ShunOperation
    @Inject private lateinit var ignoreOperation: IgnoreOperation
    @Inject private lateinit var shunDao: ShunDao

    private val victim = JavabotUser("shunVictim", "victim", "user/victim")

    @AfterEach
    fun removeShuns() {
        shunDao.findAll().forEach { shunDao.delete(it) }
    }

    private fun shun(value: String, user: JavabotUser = TEST_USER) =
        operation.handleMessage(message(value, user = user)).single().value

    @Test
    fun shunnedUserIsIgnoredUntilTheShunExpires() {
        val days = 10L
        val until = LocalDateTime.now().plusDays(days).atZone(ZoneId.systemDefault()).toInstant()
        assertEquals(
            Sofia.shunned("shunvictim", Date.from(until)),
            shun("~shun shunvictim ${days * 24 * 60 * 60}"),
        )
        assertEquals(Sofia.alreadyShunned("shunVictim"), shun("~shun shunVictim"))

        bot.processMessage(message("~nosuchfactoid", user = victim))
        assertTrue(messages.messages.isEmpty(), "answered a shunned user: ${messages.messages}")

        val shun: Shun = shunDao.getShun(victim.nick)!!
        shun.expiry = LocalDateTime.now().minusSeconds(1)
        shunDao.save(shun)

        bot.processMessage(message("~nosuchfactoid", user = victim))
        assertFalse(messages.messages.isEmpty())
    }

    @Test
    fun canShunAgainAfterExpiry() {
        shunDao.addShun(victim.nick, LocalDateTime.now().minusSeconds(1))
        assertFalse(shunDao.isShunned(victim.nick))

        shunDao.addShun(victim.nick, LocalDateTime.now().plusMinutes(5))
        assertTrue(shunDao.isShunned(victim.nick))
    }

    @Test
    fun defaultShunLastsFiveMinutes() {
        shun("~shun shunVictim")
        val expiry = shunDao.getShun(victim.nick)!!.expiry!!
        assertTrue(expiry.isAfter(LocalDateTime.now().plusMinutes(4)))
        assertTrue(expiry.isBefore(LocalDateTime.now().plusMinutes(6)))
    }

    @Test
    fun badInputShowsTheUsage() {
        listOf("~shun", "~shun shunVictim abc", "~shun shunVictim 0", "~shun shunVictim -5")
            .forEach { assertEquals(Sofia.shunUsage(), shun(it), it) }
        assertFalse(shunDao.isShunned(victim.nick))
    }

    @Test
    fun onlyAdminsCanSilenceUsers() {
        val notAdmin = Sofia.notAdmin(victim.nick)
        assertEquals(notAdmin, shun("~shun ${TEST_USER.nick}", victim))
        assertFalse(shunDao.isShunned(TEST_USER.nick))

        val ignore = message("~ignore ${TEST_USER.nick}", user = victim)
        assertEquals(notAdmin, ignoreOperation.handleMessage(ignore).single().value)
        bot.processMessage(message("~nosuchfactoid"))
        assertFalse(messages.messages.isEmpty())
    }
}
