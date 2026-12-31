package javabot.qtest.dao

import com.google.common.collect.ImmutableMap.of
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import java.time.LocalDateTime
import java.time.Month
import java.util.Arrays.asList
import javabot.IrcAdapter
import javabot.dao.BaseServiceTest
import javabot.dao.NickServDao
import javabot.mocks.MockIrcUser
import javabot.mocks.MockUserHostmask
import javabot.model.JavabotUser
import javabot.model.NickServInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.pircbotx.hooks.events.NoticeEvent

@QuarkusTest
class NickServDaoTest : BaseServiceTest() {
    @Inject private lateinit var nickServDao: NickServDao
    @Inject private lateinit var ircAdapter: IrcAdapter

    // the find() of the injected one makes up an answer
    private val realDao by lazy { NickServDao(datastore) }

    @Test
    fun parseNickServResponse() {
        nickServDao.clear()
        val list =
            asList(
                "Information on cheeser (account cheeser):",
                "Registered : Feb 20 21:31:56 2002 (12 years, 10 weeks, 2 days, 04:48:12 ago)",
                "Last seen  : now",
                "Flags      : HideMail, Private",
                "cheeser has enabled nick protection",
                "*** End of Info ***",
            )
        realDao.process(list)

        val info = realDao.find("cheeser")!!
        assertEquals(LocalDateTime.of(2002, Month.FEBRUARY, 20, 21, 31, 56), info.registered)
        assertEquals(mapOf("Flags" to "HideMail, Private"), info.extraneous)
    }

    @Test
    fun parseOtherDates() {
        nickServDao.clear()
        realDao.process(
            listOf(
                "Information on Bob (account bob):",
                "Registered : May 20 08:24:57 2021 +0000 (4y 30w 2d ago)",
                "User reg.  : May 21 08:24:57 2021 +0000 (4y 30w 1d ago)",
                "Last seen  : (about 2 weeks ago)",
                "Last addr  : ~bob@2001:db8::1",
            )
        )

        val info = realDao.find("bob")!!
        assertEquals(LocalDateTime.of(2021, Month.MAY, 20, 8, 24, 57), info.registered)
        assertEquals(LocalDateTime.of(2021, Month.MAY, 21, 8, 24, 57), info.userRegistered)
        assertEquals("~bob@2001:db8::1", info.lastAddress)
    }

    @Test
    fun privMsg() {
        nickServDao.clear()
        for (i in 0..4) {
            send(
                getNickServInfo(
                    "account" + i,
                    "nick" + i,
                    LocalDateTime.of(2014, Month.MARCH, 1, 16, 30),
                    LocalDateTime.of(2014, Month.MARCH, 1, 16, 30),
                    LocalDateTime.now(),
                )
            )
        }
        for (i in 0..4) {
            assertNotNull(nickServDao.find("account" + i), "Should find account" + i)
        }
    }

    @Test
    fun mixedCaseNicks() {
        nickServDao.clear()
        realDao.process(listOf("Information on Cheeser (account chez):", "Last seen  : now"))

        realDao.updateNick("Cheeser", "NewNick")
        assertEquals("newnick", realDao.find("chez")!!.nick)

        realDao.unregister(JavabotUser("NewNick"))
        assertNull(realDao.find("chez"))
    }

    @Test
    fun badReplyDoesNotBlockTheNext() {
        nickServDao.clear()
        assertThrows(Exception::class.java) {
            notice("Information on broken:")
            notice("*** End of Info ***")
        }
        send(
            getNickServInfo(
                "account9",
                "nick9",
                LocalDateTime.of(2014, Month.MARCH, 1, 16, 30),
                LocalDateTime.of(2014, Month.MARCH, 1, 16, 30),
                LocalDateTime.now(),
            )
        )
        assertNotNull(realDao.find("account9"))
    }

    private fun send(info: NickServInfo) {
        info.toNickServFormat().forEach { notice(it) }
    }

    private fun notice(text: String) {
        val user = JavabotUser("nickserv")
        ircAdapter.onNotice(
            NoticeEvent(
                ircBot.get(),
                MockUserHostmask(ircBot.get(), user.nick),
                MockIrcUser(ircBot.get(), user.nick),
                null,
                "",
                text,
                of(),
            )
        )
    }

    private fun getNickServInfo(
        account: String,
        nick: String,
        registered: LocalDateTime,
        userRegistered: LocalDateTime,
        lastSeen: LocalDateTime,
    ): NickServInfo {
        val info = NickServInfo()
        info.account = account
        info.nick = nick
        info.registered = registered
        info.userRegistered = userRegistered
        info.lastSeen = lastSeen
        info.lastAddress = "last address 1"

        return info
    }
}
