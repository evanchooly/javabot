package javabot.dao

import dev.morphia.Datastore
import dev.morphia.query.FindOptions
import dev.morphia.query.Sort
import dev.morphia.query.filters.Filters.eq
import io.quarkus.arc.Unremovable
import jakarta.inject.Inject
import jakarta.inject.Singleton
import javabot.model.Admin
import javabot.model.JavabotUser

// @Unremovable: see EventInjector for why this bean must survive Arc's unused-bean removal.
@Unremovable
@Singleton
class AdminDao @Inject constructor(ds: Datastore, var configDao: ConfigDao) :
    BaseDao<Admin>(ds, Admin::class.java) {
    override fun findAll(): List<Admin> {
        return ds.find(Admin::class.java, FindOptions().sort(Sort.ascending("ircName"))).toList()
    }

    fun isAdmin(user: JavabotUser): Boolean = findAll().isEmpty() || getAdmin(user) != null

    fun getAdmin(ircName: String, hostName: String) =
        ds.find(Admin::class.java).filter(eq("ircName", ircName), eq("hostName", hostName)).first()

    /**
     * Matches on the cloak alone (`about/java/cheeser`): the IRC network ties it to one account,
     * while users choose their own nick and login.
     */
    fun getAdmin(user: JavabotUser): Admin? {
        val cloak = cloak(user.hostmask) ?: return null
        return findAll().firstOrNull { cloak(it.hostName).equals(cloak, true) }
    }

    /** Accepts a bare cloak or a full `nick!login@cloak`. Only a cloak can contain a slash. */
    private fun cloak(host: String) = host.substringAfterLast("@").trim().takeIf { "/" in it }

    fun getAdminByEmailAddress(email: String) =
        ds.find(Admin::class.java).filter(eq("emailAddress", email)).first()

    fun create(ircName: String, userName: String, hostName: String): Admin {
        val admin = Admin(ircName, userName, hostName, findAll().none { it.botOwner })

        save(admin)

        return admin
    }

    fun count(): Long {
        return getQuery().count()
    }
}
