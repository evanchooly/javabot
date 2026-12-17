package javabot.operations.throttle

import dev.morphia.Datastore
import dev.morphia.query.filters.Filters
import jakarta.inject.Inject
import jakarta.inject.Singleton
import javabot.dao.AdminDao
import javabot.dao.BaseDao
import javabot.dao.ConfigDao
import javabot.model.JavabotUser
import javabot.model.ThrottleItem

@Singleton
class Throttler
@Inject
constructor(ds: Datastore, var configDao: ConfigDao, var adminDao: AdminDao) :
    BaseDao<ThrottleItem>(ds, ThrottleItem::class.java) {

    /**
     * Check if a user is currently throttled or not.
     *
     * @return true if the user is currently throttled and ought to be ignored, false otherwise.
     */
    fun isThrottled(user: JavabotUser): Boolean {
        if (!adminDao.isAdmin(user)) {
            ds.save(ThrottleItem(user.nick))
            val query = ds.find(ThrottleItem::class.java).filter(Filters.eq("user", user.nick))
            return query.count() > configDao.get().throttleThreshold
        }
        return false
    }
}
