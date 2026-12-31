package javabot.qtest

import io.quarkus.test.junit.QuarkusTest
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.RejectedExecutionException
import javabot.BaseTest
import javabot.Message
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@QuarkusTest
class FloodTest : BaseTest() {
    @Test
    fun busyWorkersStillLogTheMessage() {
        val release = CountDownLatch(1)
        val pool = bot.executors
        try {
            // until every worker is blocked and the queue is full, so nothing can free a slot
            val deadline = System.currentTimeMillis() + 10_000
            while (pool.activeCount < pool.maximumPoolSize || pool.queue.remainingCapacity() > 0) {
                assertTrue(System.currentTimeMillis() < deadline, "could not fill the pool")
                try {
                    pool.execute { release.await() }
                } catch (e: RejectedExecutionException) {
                    Thread.sleep(10)
                }
            }
            val text = "flooded ${System.nanoTime()}"
            var answered = false
            bot.submit(TEST_CHANNEL, TEST_USER, text) {
                answered = true
                Message(TEST_CHANNEL, TEST_USER, text)
            }

            assertFalse(answered)
            val logs = logsDao.findByChannel(TEST_CHANNEL.name, LocalDateTime.now(), true)
            assertTrue(logs.any { it.message == text }, "the message should be logged")
        } finally {
            release.countDown()
        }
    }
}
