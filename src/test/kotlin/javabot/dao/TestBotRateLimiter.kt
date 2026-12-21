package javabot.dao

import javabot.operations.throttle.BotRateLimiter
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TestBotRateLimiter {
    @Test
    fun allowsCallsAgainAfterTheWindow() {
        val limiter = BotRateLimiter(1, 2000)
        assertTrue(limiter.tryAcquire())
        assertFalse(limiter.tryAcquire())
        Thread.sleep(2100)
        assertTrue(limiter.tryAcquire())
    }
}
