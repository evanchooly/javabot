package javabot.qtest.dao

import io.quarkus.test.junit.QuarkusTest
import javabot.BaseTest
import javabot.model.Admin
import javabot.model.JavabotUser
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@QuarkusTest
class AdminDaoTest : BaseTest() {
    private val created = mutableListOf<Admin>()

    private fun admin(hostName: String) {
        val admin = Admin("boss", "boss${created.size}@example.com", hostName, false)
        adminDao.save(admin)
        created += admin
    }

    private fun isAdmin(nick: String, login: String, host: String) =
        adminDao.isAdmin(JavabotUser(nick, login, "$nick!$login@$host"))

    @AfterEach
    fun removeAdmins() {
        created.forEach { adminDao.delete(it) }
        created.clear()
    }

    @Test
    fun cloakIdentifiesTheAdmin() {
        admin("about/java/boss")
        assertTrue(isAdmin("boss", "~boss", "about/java/boss"))
        assertTrue(isAdmin("boss_", "~other", "about/java/boss"))
    }

    @Test
    fun savedHostCanBeAFullHostmask() {
        admin("boss!~boss@about/java/boss")
        assertTrue(isAdmin("boss", "~boss", "about/java/boss"))
    }

    @Test
    fun nickAndLoginAreNotEnough() {
        admin("about/java/boss")
        assertFalse(isAdmin("boss", "boss0@example.com", "evil.example.org"))
        assertFalse(isAdmin("boss", "~boss", "about/java/other"))
        assertFalse(isAdmin("about/java/boss", "about/java/boss", "evil.example.org"))
    }

    @Test
    fun adminWithoutACloakNeverMatches() {
        admin("")
        admin("home.example.org")
        assertFalse(isAdmin("boss", "~boss", "home.example.org"))
        assertFalse(adminDao.isAdmin(JavabotUser("boss")))
    }

    @Test
    fun newAdminIsOnlyAnOwnerWhenThereIsNone() {
        created += adminDao.create("second", "second@example.com", "about/java/second")
        assertFalse(created.last().botOwner)

        val owners = adminDao.findAll().filter { it.botOwner }
        try {
            owners.forEach { adminDao.save(it.apply { botOwner = false }) }
            created += adminDao.create("third", "third@example.com", "about/java/third")
            assertTrue(created.last().botOwner)
        } finally {
            owners.forEach { adminDao.save(it.apply { botOwner = true }) }
        }
    }
}
