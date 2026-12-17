package javabot.dao

import com.mongodb.client.model.ReturnDocument.AFTER
import com.mongodb.client.result.DeleteResult
import dev.morphia.Datastore
import dev.morphia.DeleteOptions
import dev.morphia.ModifyOptions
import dev.morphia.query.FindOptions
import dev.morphia.query.filters.Filters.eq
import dev.morphia.query.updates.UpdateOperators.inc
import dev.morphia.query.updates.UpdateOperators.set
import dev.morphia.query.updates.UpdateOperators.setOnInsert
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.time.LocalDateTime
import java.util.Locale
import javabot.dao.util.QueryParam
import javabot.model.Karma

@Singleton
class KarmaDao
@Inject
constructor(ds: Datastore, var changeDao: ChangeDao, var channelDao: ChannelDao) :
    BaseDao<Karma>(ds, Karma::class.java) {

    fun list(qp: QueryParam): List<Karma> {
        val options = FindOptions().skip(qp.first).limit(qp.count)
        if (qp.hasSort()) {
            options.sort(qp.toSort())
        }
        return ds.find(Karma::class.java, options).toList()
    }

    fun save(karma: Karma) {
        karma.updated = LocalDateTime.now()
        super.save(karma)
    }

    // shortcut: the lock prevents duplicate first votes only within one bot process; if several
    // share a database, merge existing duplicates and add a unique index on upperName
    @Synchronized
    fun vote(name: String, increment: Int, voter: String): Karma =
        // the upsert fills in upperName from the filter
        ds.find(Karma::class.java)
            .filter(eq("upperName", name.uppercase(Locale.getDefault())))
            .modify(
                ModifyOptions().upsert(true).returnDocument(AFTER),
                inc("value", increment),
                set("userName", voter),
                set("updated", LocalDateTime.now()),
                setOnInsert(mapOf("name" to name)),
            )!!

    fun find(name: String): Karma? =
        ds.find(Karma::class.java)
            .filter(eq("upperName", name.uppercase(Locale.getDefault())))
            .first()

    fun count(): Long {
        return ds.find(Karma::class.java).count()
    }

    fun deleteAll(): DeleteResult {
        return ds.find(Karma::class.java).delete(DeleteOptions().multi(true))
    }
}
