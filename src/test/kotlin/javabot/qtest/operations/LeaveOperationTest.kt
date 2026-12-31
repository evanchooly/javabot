package javabot.qtest.operations

import com.antwerkz.sofia.Sofia
import com.google.common.collect.ImmutableList
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import javabot.BaseTest
import javabot.NoOperationMessage
import javabot.mocks.MockIrcAdapter
import javabot.operations.LeaveOperation
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.pircbotx.hooks.events.ServerResponseEvent

@QuarkusTest
class LeaveOperationTest : BaseTest() {
    @Inject private lateinit var operation: LeaveOperation

    private val irc
        get() = bot.adapter as MockIrcAdapter

    private fun sent() = irc.sent.filter { TEST_CHANNEL.name in it }

    @BeforeEach fun clearSent() = irc.sent.clear()

    @AfterEach
    fun comeBack() {
        bot.leaveForAWhile(TEST_CHANNEL, TEST_USER, 0)
        bot.joinChannels()
    }

    @Test
    fun leavesAndStaysAway() {
        val response = operation.handleMessage(message("~leave"))

        // the goodbye must reach the server before the bot parts
        assertEquals(listOf("message ${TEST_CHANNEL.name}", "part ${TEST_CHANNEL.name}"), sent())
        assertEquals(listOf(Sofia.leaveChannel(TEST_USER.nick)), messages.messages)
        assertTrue(response.single() is NoOperationMessage)

        bot.joinChannels()
        assertEquals(2, sent().size)
    }

    @Test
    fun comesBackLater() {
        bot.leaveForAWhile(TEST_CHANNEL, TEST_USER, 0)
        bot.joinChannels()
        assertEquals("join ${TEST_CHANNEL.name}", sent().last())
    }

    @Test
    fun staysAwayWhenBanned() {
        bot.leaveForAWhile(TEST_CHANNEL, TEST_USER, 0)
        irc.onServerResponse(
            ServerResponseEvent(
                ircBot.get(),
                474,
                ":server 474 ${bot.nick} ${TEST_CHANNEL.name} :Cannot join channel (+b)",
                ImmutableList.of(bot.nick, TEST_CHANNEL.name, "Cannot join channel (+b)"),
            )
        )
        bot.joinChannels()
        assertEquals("part ${TEST_CHANNEL.name}", sent().last())
    }

    @Test
    fun onlyAdminsCanMakeItLeave() {
        val response = operation.handleMessage(message("~leave", user = TARGET_USER))
        assertEquals(listOf(Sofia.notAdmin(TARGET_USER.nick)), response.map { it.value })
        assertEquals(emptyList<String>(), sent())
    }

    @Test
    fun cannotLeaveAPrivateMessage() {
        val response = operation.handleMessage(privateMessage("leave"))
        assertEquals(listOf(Sofia.leavePrivmsg(TEST_USER.nick)), response.map { it.value })
    }
}
