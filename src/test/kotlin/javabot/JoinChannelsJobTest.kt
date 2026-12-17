package javabot

import com.jayway.awaitility.Awaitility
import io.quarkus.test.junit.QuarkusTest
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicInteger
import org.junit.jupiter.api.Test

@QuarkusTest
class JoinChannelsJobTest : BaseTest() {
    @Test
    fun oneFailureDoesNotStopTheJob() {
        val runs = AtomicInteger()
        val failsOnce =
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
                    check(runs.incrementAndGet() > 1) { "first run fails" }
                }
            }

        failsOnce.setUpThreads()

        Awaitility.await().atMost(15, SECONDS).until<Boolean> { runs.get() > 1 }
    }
}
