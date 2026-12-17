package javabot.mocks

import javabot.BaseTest.Companion.TEST_USER
import org.pircbotx.PircBotX
import org.pircbotx.User

class MockIrcUser(bot: PircBotX, userNick: String) :
    User(MockUserHostmask(bot, userNick, userNick, TEST_USER.hostmask)) {}
