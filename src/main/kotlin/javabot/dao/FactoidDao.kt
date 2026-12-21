package javabot.dao

import com.antwerkz.sofia.Sofia
import com.mongodb.client.model.ReturnDocument.AFTER
import com.mongodb.client.model.ReturnDocument.BEFORE
import com.mongodb.client.result.DeleteResult
import dev.morphia.Datastore
import dev.morphia.DeleteOptions
import dev.morphia.ModifyOptions
import dev.morphia.UpdateOptions
import dev.morphia.query.FindOptions
import dev.morphia.query.Query
import dev.morphia.query.filters.Filter
import dev.morphia.query.filters.Filters.eq
import dev.morphia.query.filters.Filters.ne
import dev.morphia.query.filters.Filters.or
import dev.morphia.query.updates.UpdateOperators.inc
import dev.morphia.query.updates.UpdateOperators.set
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.time.LocalDateTime
import java.util.Locale
import java.util.regex.PatternSyntaxException
import javabot.dao.util.QueryParam
import javabot.model.Factoid
import javabot.model.Persistent
import org.bson.types.ObjectId

@Singleton
class FactoidDao
@Inject
constructor(ds: Datastore, var changeDao: ChangeDao, var configDao: ConfigDao) :
    BaseDao<Factoid>(ds, Factoid::class.java) {

    override fun save(entity: Persistent) {
        val factoid = entity as Factoid
        if (factoid.name == "") {
            throw IllegalArgumentException(Sofia.factoidCantBeBlank("name"))
        }
        if (factoid.value == "") {
            throw IllegalArgumentException(Sofia.factoidCantBeBlank("value"))
        }
        if (factoid.userName == "") {
            throw IllegalArgumentException(Sofia.factoidCantBeBlank("user name"))
        }
        super.save(entity)
    }

    fun hasFactoid(key: String) =
        ds.find(Factoid::class.java)
            .filter(eq("upperName", key.uppercase(Locale.getDefault())))
            .first() != null

    fun addFactoid(sender: String, key: String, value: String, location: String): Factoid {
        return addFactoid(sender, key, value, location, LocalDateTime.now())
    }

    fun addFactoid(
        sender: String,
        key: String,
        value: String,
        location: String,
        updated: LocalDateTime,
    ): Factoid {
        val factoid = Factoid(key, value, sender)
        factoid.updated = updated
        factoid.lastUsed = LocalDateTime.now()
        save(factoid)
        changeDao.logFactoidAdded(sender, key, value, location)
        return factoid
    }

    fun delete(sender: String, key: String, location: String) {
        val factoid = getFactoid(key)
        if (factoid != null) {
            delete(factoid.id)
            changeDao.logFactoidRemoved(sender, key, factoid.value, location)
        }
    }

    fun getFactoid(name: String): Factoid? =
        markUsed(eq("upperName", name.uppercase(Locale.getDefault())))

    fun getParameterizedFactoid(name: String): Factoid? =
        markUsed(
            or(
                eq("upperName", name.uppercase(Locale.getDefault()) + " \$1"),
                eq("upperName", name.uppercase(Locale.getDefault()) + " \$^"),
                eq("upperName", name.uppercase(Locale.getDefault()) + " \$+"),
            )
        )

    // updates only lastUsed: saving the whole factoid would undo a concurrent lock or edit
    private fun markUsed(filter: Filter): Factoid? =
        ds.find(Factoid::class.java)
            .filter(filter)
            .modify(ModifyOptions().returnDocument(AFTER), set("lastUsed", LocalDateTime.now()))

    fun incrementUsage(factoid: Factoid) {
        ds.find(Factoid::class.java)
            .filter(eq("_id", factoid.id))
            .update(UpdateOptions(), inc("usage"))
    }

    /**
     * Updates only the fields that change: saving the whole factoid would undo a concurrent lock.
     *
     * @return the factoid as it was before, or null if it is gone or locked
     */
    fun redefine(id: ObjectId?, value: String, userName: String, evenIfLocked: Boolean): Factoid? {
        require(value != "") { Sofia.factoidCantBeBlank("value") }
        val query = ds.find(Factoid::class.java).filter(eq("_id", id))
        if (!evenIfLocked) {
            query.filter(ne("locked", true))
        }
        return query.modify(
            ModifyOptions().returnDocument(BEFORE),
            set("value", value),
            set("upperValue", value.uppercase(Locale.getDefault())),
            set("userName", userName),
            set("upperUserName", userName.uppercase(Locale.getDefault())),
            set("updated", LocalDateTime.now()),
        )
    }

    fun setLocked(id: ObjectId?, locked: Boolean) {
        ds.find(Factoid::class.java)
            .filter(eq("_id", id))
            .update(UpdateOptions(), set("locked", locked))
    }

    fun count(): Long {
        return ds.find(Factoid::class.java).count()
    }

    fun countFiltered(filter: Factoid): Long {
        return buildFindQuery(filter).count()
    }

    fun getFactoidsFiltered(qp: QueryParam, filter: Factoid): List<Factoid> {
        val options = FindOptions().skip(qp.first).limit(qp.count)
        if (qp.hasSort()) {
            options.sort(qp.toSort("upper"))
        }
        val query = buildFindQuery(filter, options)
        return query.iterator().toList()
    }

    private fun buildFindQuery(
        filter: Factoid,
        options: FindOptions = FindOptions(),
    ): Query<Factoid> {
        val query = ds.find(Factoid::class.java, options)
        if (filter.name != "") {
            try {
                query.filter(eq("upperName", filter.name.uppercase(Locale.getDefault())))
            } catch (_: PatternSyntaxException) {
                Sofia.logFactoidInvalidSearchValue(filter.name)
            }
        }

        if (filter.userName != "") {
            try {
                query.filter(eq("upperUserName", filter.userName.uppercase(Locale.getDefault())))
            } catch (e: PatternSyntaxException) {
                Sofia.logFactoidInvalidSearchValue(filter.userName)
            }
        }

        if (filter.value != "") {
            try {
                query.filter(eq("upperValue", filter.value.uppercase(Locale.getDefault())))
            } catch (e: PatternSyntaxException) {
                Sofia.logFactoidInvalidSearchValue(filter.value)
            }
        }

        return query
    }

    fun deleteAll(): DeleteResult {
        return ds.find(Factoid::class.java).delete(DeleteOptions().multi(true))
    }
}
