package javabot.qtest.operations

import io.quarkus.test.junit.QuarkusTest
import javabot.BaseTest
import javabot.model.Logs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@QuarkusTest
class ReplyAttributionTest : BaseTest() {
    @Test
    fun repliesAreLoggedAsTheBot() {
        val reply = "a reply in the channel"
        val privateReply = "a private reply"

        bot.processMessage(message("~say $reply"))
        bot.privateMessageUser(TEST_USER, privateReply)

        val nicks = datastore.find(Logs::class.java).toList().associate { it.message to it.nick }
        assertEquals(TEST_USER.nick, nicks["say $reply"])
        assertEquals(TEST_BOT_NICK, nicks[reply])
        assertEquals(TEST_BOT_NICK, nicks[privateReply])
    }
}
