package javabot.dao

import dev.morphia.Datastore
import dev.morphia.UpdateOptions
import dev.morphia.query.filters.Filters.eq
import dev.morphia.query.filters.Filters.gt
import dev.morphia.query.updates.UpdateOperators.set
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

    // expired shuns stay, one per nick: lookups skip them and addShun replaces them
    fun getShun(nick: String): Shun? =
        ds.find(Shun::class.java)
            .filter(
                eq("upperNick", nick.uppercase(Locale.getDefault())),
                gt("expiry", LocalDateTime.now()),
            )
            .first()

    fun addShun(nick: String, until: LocalDateTime) {
        if (getShun(nick) == null) {
            val upper = nick.uppercase(Locale.getDefault())
            // an upsert: an expired shun may still hold this nick, which is a unique index
            ds.find(Shun::class.java)
                .filter(eq("upperNick", upper))
                .update(UpdateOptions().upsert(true), set("nick", upper), set("expiry", until))
        }
    }
}
