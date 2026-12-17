package javabot

import com.jayway.awaitility.Awaitility
import io.quarkus.test.junit.QuarkusTest
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicInteger
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@QuarkusTest
class JoinChannelsJobTest : BaseTest() {
    @Test
    fun onlyAnInterruptStopsTheJob() {
        val runs = AtomicInteger()
        val failingBot =
            object :
                Javabot(
                    bot.eventInjector,
                    bot.configDao,
                    bot.channelDao,
                    bot.logsDao,
                    bot.shunDao,
                    bot.throttler,
                    bot.adapter,
                    bot.adminDao,
                    bot.javabotConfig,
                ) {
                override fun joinChannels() {
                    if (runs.incrementAndGet() == 1) error("first run fails")
                    throw InterruptedException()
                }
            }

        failingBot.setUpThreads()

        Awaitility.await().atMost(15, SECONDS).until<Boolean> { runs.get() == 2 }
        Thread.sleep(6000) // longer than the 5 seconds between runs
        assertEquals(2, runs.get())
    }
}
