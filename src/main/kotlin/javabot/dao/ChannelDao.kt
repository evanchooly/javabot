package javabot.dao

import dev.morphia.Datastore
import dev.morphia.query.FindOptions
import dev.morphia.query.Sort
import dev.morphia.query.filters.Filters.eq
import io.quarkus.arc.Unremovable
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.time.LocalDateTime
import java.util.Locale
import javabot.dao.util.QueryParam
import javabot.model.Channel
import org.apache.commons.lang3.StringUtils

// @Unremovable: see EventInjector for why this bean must survive Arc's unused-bean removal.
@Unremovable
@SuppressWarnings("ConstantNamingConvention")
@Singleton
class ChannelDao @Inject constructor(ds: Datastore) : BaseDao<Channel>(ds, Channel::class.java) {

    fun delete(name: String) {
        ds.find(Channel::class.java).filter(eq("name", name)).delete()
    }

    fun getChannels(): List<Channel> {
        return getChannels(false)
    }

    fun getChannels(showAll: Boolean): List<Channel> {
        val query = ds.find(Channel::class.java, FindOptions().sort(Sort.ascending("name")))
        if (!showAll) {
            query.filter(eq("logged", true))
        }
        return query.iterator().toList()
    }

    fun find(qp: QueryParam): List<Channel> {
        return getQuery(FindOptions().sort(qp.toSort())).iterator().toList()
    }

    fun isLogged(channel: String): Boolean {
        val chan = get(channel)
        return chan?.logged ?: java.lang.Boolean.FALSE
    }

    fun get(name: String): Channel? {
        return ds.find(Channel::class.java)
            .filter(eq("upperName", name.uppercase(Locale.getDefault())))
            .first()
    }

    fun create(name: String, logged: Boolean?, key: String?): Channel {
        val channel = Channel()
        channel.name = name
        channel.logged = logged ?: java.lang.Boolean.TRUE
        channel.key = if (!StringUtils.isEmpty(key)) key else null
        save(channel)
        return channel
    }

    fun save(channel: Channel) {
        channel.updated = LocalDateTime.now()
        super.save(channel)
    }

    fun location(channel: Channel?): String {
        val location: String
        if (channel != null) {
            location = if (isLogged(channel.name)) channel.name else "private channel"
        } else {
            location = channel?.name ?: "private message"
        }
        return location
    }
}
