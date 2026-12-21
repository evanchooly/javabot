package javabot.model

import jakarta.inject.Inject
import java.io.File
import java.io.IOException
import java.io.StringWriter
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import javabot.JavabotConfig
import javabot.dao.AdminDao
import javabot.dao.ApiDao
import javabot.javadoc.JavadocAsmParser
import javabot.model.EventType.DELETE
import javabot.model.EventType.RELOAD
import javabot.model.javadoc.JavadocApi
import org.bson.types.ObjectId
import org.slf4j.LoggerFactory

class ApiEvent : AdminEvent {

    companion object {
        fun add(requestedBy: String, api: JavadocApi): ApiEvent {
            return ApiEvent(requestedBy, api)
        }

        fun drop(requestedBy: String, api: JavadocApi): ApiEvent {
            return ApiEvent(requestedBy, DELETE, api)
        }

        fun drop(requestedBy: String, name: String): ApiEvent {
            return ApiEvent(requestedBy, DELETE, name)
        }

        fun reload(requestedBy: String, api: JavadocApi): ApiEvent {
            return ApiEvent(requestedBy, RELOAD, api)
        }

        fun reload(requestedBy: String, name: String): ApiEvent {
            return ApiEvent(requestedBy, RELOAD, name)
        }

        private val LOG = LoggerFactory.getLogger(ApiEvent::class.java)
    }

    lateinit var name: String

    var api: JavadocApi? = null

    @Inject lateinit var config: JavabotConfig

    @Inject lateinit var asmParser: JavadocAsmParser

    @Inject lateinit var apiDao: ApiDao

    @Inject lateinit var adminDao: AdminDao

    constructor()

    private constructor(requestedBy: String, api: JavadocApi) : super(requestedBy, EventType.ADD) {
        this.requestedBy = requestedBy
        this.api = api
    }

    private constructor(
        requestedBy: String,
        type: EventType,
        api: JavadocApi,
    ) : super(requestedBy, type) {
        this.api = api
    }

    constructor(requestedBy: String, type: EventType, name: String) : super(requestedBy, type) {
        this.name = name
    }

    override fun update() {
        delete()
        add()
    }

    override fun delete() {
        if (api == null) {
            api = apiDao.find(name)
        }
        api?.let {
            val root = File("javadoc").canonicalFile
            val folder = File(root, "${it.name}/${it.version}").canonicalFile
            // an API saved without a name or version would take the docs of others with it
            if (folder.parentFile?.parentFile == root) {
                folder.deleteRecursively()
            }
            apiDao.delete(it)
            it.id = ObjectId()
        }
    }

    private fun findApi() = api ?: apiDao.find(name)

    override fun add() {
        api?.let {
            apiDao.save(it)
            val admin = adminDao.getAdminByEmailAddress(requestedBy)
            if (admin != null) {
                val user = JavabotUser(admin.ircName, admin.emailAddress, admin.hostName)

                asmParser.scan(
                    it,
                    object : StringWriter() {
                        override fun write(line: String) {
                            bot.privateMessageUser(user, line)
                            LOG.debug(line)
                        }
                    },
                )
            }
        }
    }

    override fun reload() {
        val api = findApi()
        if (api != null) {
            delete()
            add()
        }
    }

    override fun toString(): String {
        return "ApiEvent{name='${name}', state=${state}, completed=${completed}, type=${type}}"
    }
}

fun URI.download(): File {
    // the whole path: two groups can have an artifact with the same name and version
    val downloads = File("downloads").canonicalFile
    val file = File(downloads, path).canonicalFile
    require(file.startsWith(downloads)) { "$this would leave the downloads folder" }
    if (!file.exists()) {
        file.parentFile.mkdirs()
        // under another name until it is complete, or a failed download would be used next time
        val partial = File.createTempFile("partial", null, file.parentFile)
        try {
            val connection = toURL().openConnection()
            val size =
                connection.getInputStream().use {
                    Files.copy(it, partial.toPath(), REPLACE_EXISTING)
                }
            // Java does not report a connection that was lost halfway
            if (connection.contentLengthLong !in listOf(-1, size)) {
                throw IOException(
                    "Only got $size of ${connection.contentLengthLong} bytes of $this"
                )
            }
            Files.move(partial.toPath(), file.toPath(), REPLACE_EXISTING)
        } finally {
            partial.delete()
        }
    }
    return file
}
