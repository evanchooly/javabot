package javabot.qtest.commands

import com.antwerkz.sofia.Sofia
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import javabot.BaseTest
import javabot.commands.AddAdmin
import javabot.commands.AddChannel
import javabot.mocks.MockIrcAdapter
import javabot.model.JavabotUser
import javabot.operations.ListAdminCommands
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@QuarkusTest
class AdminCommandsTest : BaseTest() {
    @Inject private lateinit var addAdmin: AddAdmin
    @Inject private lateinit var addChannel: AddChannel
    @Inject private lateinit var listAdminCommands: ListAdminCommands

    @AfterEach
    fun cleanUp() {
        adminDao.findAll().filter { it.ircName.startsWith("new") }.forEach { adminDao.delete(it) }
        channelDao.delete("#new1")
        channelDao.delete("#new2")
    }

    private fun addAdmin(args: String) =
        addAdmin.handleMessage(message("~admin addAdmin $args")).map { it.value }

    private fun addChannel(args: String) =
        addChannel.handleMessage(message("~admin addChannel $args")).map { it.value }

    private fun admin(cloak: String) =
        adminDao.getAdmin(JavabotUser("any", "any", "any!any@$cloak"))

    @Test
    fun addsTheNamedAdmins() {
        assertEquals(
            listOf(Sofia.adminAdded("new1")),
            addAdmin("--name=new1 --host=about/java/new1"),
        )
        assertEquals(
            listOf(Sofia.adminAdded("new2")),
            addAdmin("--name=new2 --host=~user@about/java/new2"),
        )
        listOf("new1", "new2").forEach {
            val admin = admin("about/java/$it")!!
            assertEquals(it, admin.ircName)
            assertFalse(admin.botOwner)
        }
        assertEquals(
            listOf(Sofia.adminAlready("new1")),
            addAdmin("--name=new1 --host=about/java/new1"),
        )
    }

    @Test
    fun addAdminNeedsANameAndACloak() {
        val count = adminDao.count()
        addAdmin("--name=new1 --host=about/java/new1")
        listOf("", "new2", "--name=new2", "--host=about/java/new2", "--name=new2 --host=a.example")
            .forEach {
                val reply = addAdmin(it).single()
                assertTrue(reply.endsWith(Sofia.adminAddUsage()), "'$it' got: $reply")
            }
        assertEquals(count + 1, adminDao.count())
    }

    @Test
    fun addChannelForgetsTheOptionsOfTheLastCall() {
        assertTrue(
            addChannel("--name=#new1 --logged=false --password=secret")
                .contains(Sofia.adminJoiningChannel("#new1"))
        )
        val first = channelDao.get("#new1")!!
        assertFalse(first.logged)
        assertEquals("secret", first.key)

        assertTrue(addChannel("--name=#new2").contains(Sofia.adminJoiningLoggedChannel("#new2")))
        val second = channelDao.get("#new2")!!
        assertTrue(second.logged)
        assertNull(second.key)

        addChannel("")
        assertEquals(listOf(Sofia.adminBadChannelName()), addChannel("--name=new"))
    }

    @Test
    fun listsTheAdminCommands() {
        val reply = listAdminCommands.handleMessage(message("~admin listAdminCommands"))
        listOf("addAdmin", "addChannel", "listAdminCommands", "configure").forEach {
            scanForResponse(reply, it)
        }
    }

    @Test
    fun addChannelJoinsBeforeItAnnounces() {
        val irc = bot.adapter as MockIrcAdapter
        irc.sent.clear()
        val replies = addChannel.handleMessage(message("~admin addChannel --name=#new1"))

        assertEquals(listOf("join #new1", "message #new1"), irc.sent.filter { "#new1" in it })
        assertEquals(listOf(Sofia.adminJoinedChannel(TEST_USER.nick)), messages.messages)
        // postMessage() can't send to a channel the server hasn't confirmed yet
        assertEquals(listOf(TEST_CHANNEL.name), replies.map { it.channel?.name })
    }
}
