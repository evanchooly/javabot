package javabot.dao

import dev.morphia.Datastore
import dev.morphia.DeleteOptions
import dev.morphia.UpdateOptions
import dev.morphia.query.filters.Filters.eq
import dev.morphia.query.filters.Filters.or
import dev.morphia.query.updates.UpdateOperators.set
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javabot.model.JavabotUser
import javabot.model.NickServInfo

@Singleton
open class NickServDao @Inject constructor(ds: Datastore) :
    BaseDao<NickServInfo>(ds, NickServInfo::class.java) {
    companion object {
        private val DATE = Regex("""[A-Z][a-z]{2} \d{2} \d{2}:\d{2}:\d{2} \d{4}""")
        private val DATE_FORMAT =
            DateTimeFormatter.ofPattern(NickServInfo.NSERV_DATE_FORMAT, Locale.ENGLISH)
    }

    fun clear() = getQuery().delete(DeleteOptions().multi(true))

    fun process(list: List<String>) {
        val info = NickServInfo()
        val split = list[0].split(" ")
        info.nick = split[2].lowercase(Locale.getDefault())
        info.account = split[4].substring(0, split[4].indexOf(')')).lowercase(Locale.getDefault())
        list
            .subList(1, list.size)
            .filter { line -> line.contains(":") }
            .forEach { line ->
                val (key, value) = line.split(':', limit = 2).map { it.trim() }
                when (key.uppercase(Locale.getDefault())) {
                    "REGISTERED" -> info.registered = extractDate(value)
                    "USER REG." -> info.userRegistered = extractDate(value)
                    "LAST SEEN" -> info.lastSeen = extractDate(value)
                    "LAST ADDR" -> info.lastAddress = value
                    else -> info.extra(key.replace(".", ""), value)
                }
            }
        var nickServInfo: NickServInfo? = find(info.account)

        if (nickServInfo == null) {
            nickServInfo = find(info.nick)
        }

        if (nickServInfo != null) {
            nickServInfo.nick = info.nick
            nickServInfo.lastSeen = info.lastSeen
            nickServInfo.lastAddress = info.lastAddress
            save(nickServInfo)
        } else {
            save(info)
        }
    }

    // "now" and unknown forms such as "(about 2 weeks ago)" count as now
    private fun extractDate(line: String): LocalDateTime =
        DATE.find(line)?.let { LocalDateTime.parse(it.value, DATE_FORMAT) } ?: LocalDateTime.now()

    open fun find(name: String): NickServInfo? {
        return ds.find(NickServInfo::class.java)
            .filter(
                or(
                    eq("nick", name.lowercase(Locale.getDefault())),
                    eq("account", name.lowercase(Locale.getDefault())),
                )
            )
            .first()
    }

    // process() saves nicks in lowercase
    fun updateNick(oldNick: String, newNick: String): NickServInfo? {
        val nick = newNick.lowercase(Locale.getDefault())
        ds.find(NickServInfo::class.java)
            .filter(eq("nick", oldNick.lowercase(Locale.getDefault())))
            .update(UpdateOptions().multi(false), set("nick", nick))

        return ds.find(NickServInfo::class.java).filter(eq("nick", nick)).first()
    }

    fun unregister(user: JavabotUser) {
        ds.find(NickServInfo::class.java)
            .filter(eq("nick", user.nick.lowercase(Locale.getDefault())))
            .delete()
    }
}
