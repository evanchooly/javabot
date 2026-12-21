package javabot.dao

import com.enigmastation.kgpt.model.BaseGPTResponse
import com.enigmastation.kgpt.model.GPTMessage
import javabot.JavabotConfig
import org.aeonbits.owner.ConfigFactory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ChatGPTDaoTest {
    @Test
    fun cachedAnswersDoNotUseUpTheLimit() {
        val config =
            ConfigFactory.create(JavabotConfig::class.java, mapOf("javabot.chatgpt.limit" to "1"))
        val dao =
            object : ChatGPTDao(config) {
                override fun getGPTResponse(prompts: List<GPTMessage>) =
                    object : BaseGPTResponse() {
                        override fun first() = "answer"
                    }
            }

        repeat(3) { assertEquals("answer", dao.sendPromptToChatGPT("question", emptyList())) }
        assertNull(dao.sendPromptToChatGPT("another question", emptyList()))
    }
}
