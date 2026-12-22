package javabot.admin

import com.antwerkz.sofia.Sofia
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import java.util.stream.Stream
import javabot.BaseTest
import javabot.Message
import javabot.commands.LockFactoid
import javabot.commands.UnlockFactoid
import javabot.dao.FactoidDao
import javabot.dao.NickServDao
import javabot.operations.AddFactoidOperation
import javabot.operations.ForgetFactoidOperation
import javabot.qtest.dao.LogsDaoTest
import javabot.registerIrcUser
import kotlin.concurrent.thread
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.MethodSource

@QuarkusTest
class LockFactoidTest : BaseTest() {

    @Inject private lateinit var nickServDao: NickServDao
    @Inject private lateinit var factoidDao: FactoidDao
    @Inject private lateinit var forgetFactoid: ForgetFactoidOperation

    @Inject private lateinit var lockFactoid: LockFactoid
    @Inject private lateinit var unlockFactoid: UnlockFactoid
    @Inject private lateinit var addFactoid: AddFactoidOperation

    companion object {
        @JvmStatic
        fun names(): Stream<Arguments> = Stream.of(Arguments.of("lock me"), Arguments.of("lockme"))
    }

    @ParameterizedTest
    @MethodSource("names")
    fun lock(name: String) {
        try {
            factoidDao.delete(TEST_USER.nick, name, LogsDaoTest.CHANNEL_NAME)
            var factoid =
                factoidDao.addFactoid(
                    TEST_USER.nick,
                    name,
                    "i should be locked",
                    LogsDaoTest.CHANNEL_NAME,
                )
            factoid.locked = true
            factoidDao.save(factoid)

            val bob = nickServDao.registerIrcUser("bob", "bob", "localhost")

            val message = Message(TEST_CHANNEL, bob, "forget ${name}")
            var response = forgetFactoid.handleMessage(message)
            assertEquals(Sofia.factoidDeleteLocked(bob.nick), response[0].value)

            factoid.locked = false
            factoidDao.save(factoid)

            response = forgetFactoid.handleMessage(message)
            assertEquals(Sofia.factoidForgotten(name, bob.nick), response[0].value)

            factoid =
                factoidDao.addFactoid(
                    TEST_USER.nick,
                    name,
                    "i should be locked",
                    LogsDaoTest.CHANNEL_NAME,
                )
            factoid.locked = true
            factoidDao.save(factoid)
            response = forgetFactoid.handleMessage(message("~forget ${name}"))
            assertEquals(Sofia.factoidForgotten(name, TEST_USER.nick), response[0].value)
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            factoidDao.delete(TEST_USER.nick, name, LogsDaoTest.CHANNEL_NAME)
        }
    }

    @Test
    fun lockAndEditAtTheSameTime() {
        repeat(30) { round ->
            for (lock in listOf(true, false)) {
                factoidDao.deleteAll()
                factoidDao.addFactoid(TEST_USER.nick, "race", "old", LogsDaoTest.CHANNEL_NAME)
                factoidDao.setLocked(factoidDao.getFactoid("race")!!.id, !lock)
                val command = if (lock) "lockFactoid" else "unlockFactoid"
                val threads =
                    listOf(
                        thread {
                            (if (lock) lockFactoid else unlockFactoid).handleMessage(
                                message("~admin $command race")
                            )
                        },
                        thread { addFactoid.handleMessage(message("~no, race is new")) },
                    )
                threads.forEach { it.join() }

                val factoid = factoidDao.getFactoid("race")!!
                assertEquals(lock, factoid.locked, "$command, round $round")
                assertEquals("new", factoid.value, "$command, round $round")
                assertEquals("NEW", factoid.upperValue)
            }
        }
    }

    @Test
    fun redefineSkipsAFactoidLockedInTheMeantime() {
        factoidDao.deleteAll()
        val id = factoidDao.addFactoid(TEST_USER.nick, "race", "old", "#x").id
        factoidDao.setLocked(id, true)

        assertNull(factoidDao.redefine(id, "new", "bob", false))
        assertEquals("old", factoidDao.getFactoid("race")!!.value)
        assertEquals("old", factoidDao.redefine(id, "new", "bob", true)!!.value)
        assertEquals("bob", factoidDao.getFactoid("race")!!.userName)
    }

    @Test
    fun withoutANameNothingChanges() {
        factoidDao.deleteAll()
        factoidDao.addFactoid(TEST_USER.nick, "first", "value", LogsDaoTest.CHANNEL_NAME)

        lockFactoid.handleMessage(message("~admin lockFactoid first"))
        assertTrue(factoidDao.getFactoid("first")!!.locked)
        factoidDao.setLocked(factoidDao.getFactoid("first")!!.id, false)
        lockFactoid.handleMessage(message("~admin lockFactoid"))
        assertFalse(factoidDao.getFactoid("first")!!.locked)

        unlockFactoid.handleMessage(message("~admin unlockFactoid first"))
        factoidDao.setLocked(factoidDao.getFactoid("first")!!.id, true)
        unlockFactoid.handleMessage(message("~admin unlockFactoid"))
        assertTrue(factoidDao.getFactoid("first")!!.locked)
    }
}
