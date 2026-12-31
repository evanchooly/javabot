package javabot.qtest.operations

import dev.morphia.DeleteOptions
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import javabot.BaseTest
import javabot.dao.ConfigDao
import javabot.model.ThrottleItem
import javabot.operations.throttle.Throttler
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@QuarkusTest
class ThrottlerTest : BaseTest() {
    @Inject private lateinit var throttler: Throttler
    @Inject private lateinit var configDao: ConfigDao

    // TARGET_USER is shared with other tests, which must not find it throttled
    @BeforeEach
    @AfterEach
    fun clear() {
        datastore.find(ThrottleItem::class.java).delete(DeleteOptions().multi(true))
    }

    @Test
    fun throttlesPastTheThreshold() {
        val threshold = configDao.get().throttleThreshold
        val results = (0..threshold).map { throttler.isThrottled(TARGET_USER) }
        assertEquals(List(threshold) { false } + true, results)
    }

    @Test
    fun neverThrottlesAdmins() {
        val threshold = configDao.get().throttleThreshold
        val results = (0..threshold).map { throttler.isThrottled(TEST_USER) }
        assertEquals(List(threshold + 1) { false }, results)
    }
}
