package javabot

import com.antwerkz.sofia.Sofia
import io.quarkus.test.junit.QuarkusTest
import javabot.model.Channel
import javabot.model.JavabotUser
import javabot.model.Logs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@QuarkusTest
class MessageTest : BaseTest() {
    companion object {
        val channel = Channel("#test")
        val user = JavabotUser("somejoe")
    }

    @Test
    fun triggerCharacter() {
        check("~", "~ping", "ping")
        check("~", "~flibbity++", "flibbity++")
        check("~", "flibbity++", "flibbity++", false)
    }

    @Test
    fun botName() {
        check("javabot", "javabot: ping", "ping")
        check("javabot", "javabot: flibbity++", "flibbity++")
        check("javabot", "flibbity++", "flibbity++", false)
    }

    @Test
    fun untriggeredTellIsChat() {
        for (text in
            listOf(
                "tell me",
                "tell me why",
                "tell bob about",
                "tell bob about java",
                "tell $TEST_BOT_NICK about java",
            )) {
            check("~", text, text, false)
            assertFalse(message(text).tell, text)
        }
    }

    @Test
    fun tell() {
        for (text in
            listOf(
                "~tell bob about java",
                "~ tell bob about java",
                "~tell  bob  about java",
                "~tell bob all about java",
                "$TEST_BOT_NICK: tell bob about java",
                "~~bob java",
                "~~ bob java",
            )) {
            checkTell(message(text), "bob", "java")
        }
        // a private message without a prefix is extracted with an empty start string
        checkTell(message("tell bob about java", ""), "bob", "java")
        checkTell(message("~tell roundabout about java"), "roundabout", "java")
    }

    @Test
    fun incompleteTell() {
        for (text in
            listOf(
                "tell",
                "tell me",
                "tell me why",
                "tell bob about",
                "tell about java",
                "~",
                "~bob",
            )) {
            check("~", "~$text", text)
            assertFalse(message("~$text").tell, text)
        }
        check("", "tell me why", "tell me why")
    }

    @Test
    fun tellIsLoggedAsTyped() {
        bot.processMessage(message("tell me why"))
        assertEquals(1, logged("tell me why"))
        assertEquals(emptyList<String>(), messages.messages)

        bot.processMessage(message("~tell me why"))
        assertEquals(listOf(Sofia.factoidTellSyntax(TEST_USER.nick)), messages.messages)
        assertEquals(2, logged("tell me why"))

        messages.clear()
        bot.processMessage(message("~tell bob about tell jokes"))
        assertEquals(listOf(Sofia.unhandledMessage(TEST_USER.nick)), messages.messages)
    }

    private fun logged(text: String) =
        logsDao.getQuery(Logs::class.java).toList().count { it.message == text }

    private fun checkTell(message: Message, nick: String, subject: String) {
        assertEquals(nick, message.target?.nick)
        assertEquals(subject, message.value)
        assertTrue(message.triggered)
    }

    private fun check(start: String, test: String, expected: String, triggered: Boolean = true) {
        val message =
            Message.extractContentFromMessage(
                bot,
                channel,
                user,
                start,
                BaseTest.TEST_BOT_NICK,
                test,
            )
        assertEquals(expected, message.value)
        assertEquals(triggered, message.triggered)
    }
}
