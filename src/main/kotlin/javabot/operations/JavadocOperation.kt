package javabot.operations

import com.antwerkz.sofia.Sofia
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.util.ArrayList
import java.util.Locale
import javabot.Javabot
import javabot.JavabotConfig
import javabot.Message
import javabot.dao.AdminDao
import javabot.dao.ApiDao
import javabot.dao.JavadocClassDao
import javabot.model.javadoc.JavadocApi
import javabot.model.javadoc.JavadocClass
import javax.annotation.Nullable
import net.thauvin.erik.bitly.Bitly

@Singleton
class JavadocOperation
@Inject
constructor(
    bot: Javabot,
    adminDao: AdminDao,
    var apiDao: ApiDao,
    var dao: JavadocClassDao,
    var config: JavabotConfig,
) : BotOperation(bot, adminDao) {

    companion object {
        private val RESULT_LIMIT = 5
    }

    // DomainProducers.bitly() is always bound, though it may produce a null Bitly.
    @field:[Nullable Inject]
    var bitly: Bitly? = null

    override fun handleMessage(event: Message): List<Message> {
        val responses = arrayListOf<Message>()
        val message = event.value
        if (message.lowercase(Locale.getDefault()).startsWith("javadoc")) {
            var key = message.substring("javadoc".length).trim()
            var api: JavadocApi? = null
            if (key.startsWith("-list") || key.isEmpty()) {
                displayApiList(responses, event)
            } else {
                if (key.startsWith("-")) {
                    if (key.contains(" ")) {
                        api = apiDao.find(key.substring(1, key.indexOf(" ")))
                        key = key.substring(key.indexOf(" ") + 1).trim()
                    } else {
                        displayApiList(responses, event)
                    }
                }

                buildResponse(responses, event, api, key)
            }
        }
        return responses
    }

    private fun buildResponse(
        responses: MutableList<Message>,
        event: Message,
        api: JavadocApi?,
        key: String,
    ) {
        val urls = handle(api, key)
        if (!urls.isEmpty()) {

            val nick = event.user.nick
            val urlMessage = StringBuilder("$nick: ")
            val entries = buildResponse(event, urls, urlMessage)
            if (urls.size > RESULT_LIMIT) {
                responses.add(Message(event, Sofia.tooManyResults(nick)))
                responses.addAll(entries.map { Message(it.user, it.value) })
            } else {
                responses.addAll(entries)
            }
        } else {
            responses.add(Message(event, Sofia.noDocumentation(key)))
        }
    }

    private fun buildResponse(
        event: Message,
        urls: List<String>,
        urlMessage: StringBuilder,
    ): MutableList<Message> {
        val responses = arrayListOf<Message>()
        var message = urlMessage
        for (index in urls.indices) {
            if ((message.toString() + urls[index]).length > 400) {
                responses.add(Message(event, message.toString()))
                message = StringBuilder()
            }
            message.append(if (index == 0) "" else "; ").append(urls[index])
        }
        responses.add(Message(event, message.toString()))

        return responses
    }

    fun handle(api: JavadocApi?, key: String): List<String> {
        val urls = ArrayList<String>()
        val openIndex = key.indexOf('(')
        if (openIndex == -1) {
            parseFieldOrClassRequest(urls, api, key)
        } else {
            parseMethodRequest(urls, api, key, openIndex)
        }
        return urls
    }

    private fun parseFieldOrClassRequest(urls: MutableList<String>, api: JavadocApi?, key: String) {
        val finalIndex = key.lastIndexOf('.')
        if (finalIndex == -1) {
            findClasses(api, urls, key)
        } else {
            val className = key.substring(0, finalIndex)
            val fieldName = key.substring(finalIndex + 1)
            if (
                Character.isUpperCase(fieldName[0]) &&
                    fieldName.uppercase(Locale.getDefault()) != fieldName
            ) {
                findClasses(api, urls, key)
            } else {
                urls +=
                    dao.getField(api, className, fieldName).map {
                        it.getDisplayUrl(it.toString(), apiDao, bitly)
                    }
            }
        }
    }

    private fun findClasses(api: JavadocApi?, urls: MutableList<String>, key: String) {
        urls.addAll(dao.getClass(api, key).map { it.getDisplayUrl(it.toString(), apiDao, bitly) })
    }

    private fun parseMethodRequest(
        urls: MutableList<String>,
        api: JavadocApi?,
        key: String,
        openIndex: Int,
    ) {
        val closeIndex = key.indexOf(')')
        if (closeIndex != -1) {
            val finalIndex = key.lastIndexOf('.', openIndex)
            val methodName: String
            val className =
                if (finalIndex == -1) {
                    methodName = key.substring(0, openIndex)
                    methodName
                } else {
                    methodName = key.substring(finalIndex + 1, openIndex)
                    key.substring(0, finalIndex)
                }
            val signatureTypes = key.substring(openIndex + 1, closeIndex)
            urls.addAll(
                findMethods(api, className, methodName, signatureTypes).ifEmpty {
                    findMethods(api, methodName, methodName, signatureTypes)
                }
            )
        }
    }

    private fun findMethods(
        api: JavadocApi?,
        className: String,
        methodName: String,
        signatureTypes: String,
    ): List<String> =
        dao.getClass(api, className)
            .flatMap { found ->
                withParents(found)
                    .flatMap { dao.getMethods(it, methodName, signatureTypes) }
                    // only the nearest one of a method that was overridden
                    // shortcut: two overloads that both take a "T" count as one, store the erased
                    // types if someone misses the second link
                    .distinctBy { it.longSignatureTypes }
            }
            .map { it.getDisplayUrl(it.toString(), apiDao, bitly) }
            .distinct()

    /**
     * The class and everything it extends or implements. Each one comes before its own parents, and
     * superclasses come before interfaces, so the first match is the one that is inherited.
     */
    private fun withParents(javadocClass: JavadocClass): List<JavadocClass> {
        val seen = mutableSetOf<String>()
        val parentsFirst = mutableListOf<JavadocClass>()
        fun visit(type: JavadocClass) {
            if (seen.add(type.fqcn)) {
                // the superclass is the first parent
                for (name in type.parentTypes.asReversed()) {
                    dao.getClass(name = name).find { it.fqcn == name }?.let { visit(it) }
                }
                parentsFirst += type
            }
        }
        visit(javadocClass)
        return parentsFirst.asReversed()
    }

    private fun displayApiList(responses: MutableList<Message>, event: Message) {
        val builder = StringBuilder()
        for (api in apiDao.findAll()) {
            if (builder.isNotEmpty()) {
                builder.append("; ")
            }
            builder.append(api.name)
        }
        responses.add(Message(event, Sofia.javadocApiList(event.user.nick, builder)))
    }
}
