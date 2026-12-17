package javabot.dao

import dev.morphia.Datastore
import dev.morphia.DeleteOptions
import dev.morphia.query.filters.Filters.eq
import dev.morphia.query.filters.Filters.lt
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.time.LocalDateTime
import java.util.Locale
import javabot.model.Shun

@Singleton
class ShunDao @Inject constructor(ds: Datastore) : BaseDao<Shun>(ds, Shun::class.java) {

    fun isShunned(nick: String): Boolean {
        return getShun(nick) != null
    }

    fun getShun(nick: String): Shun? {
        expireShuns()
        return ds.find(Shun::class.java)
            .filter(eq("upperNick", nick.uppercase(Locale.getDefault())))
            .first()
    }

    private fun expireShuns() {
        ds.find(Shun::class.java)
            .filter(lt("expiry", LocalDateTime.now()))
            .delete(DeleteOptions().multi(true))
    }

    fun addShun(nick: String, until: LocalDateTime) {
        var shun = getShun(nick)
        if (shun == null) {
            shun = Shun()
            shun.nick = nick.uppercase(Locale.getDefault())
            shun.upperNick = shun.nick
            shun.expiry = until
            save(shun)
        }
    }
}
