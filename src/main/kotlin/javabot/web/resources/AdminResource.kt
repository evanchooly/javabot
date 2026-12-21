package javabot.web.resources

import io.quarkus.qute.TemplateInstance
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.Consumes
import jakarta.ws.rs.FormParam
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.WebApplicationException
import jakarta.ws.rs.core.MediaType
import javabot.Javabot
import javabot.JavabotConfig
import javabot.dao.AdminDao
import javabot.dao.ApiDao
import javabot.dao.ChannelDao
import javabot.dao.ConfigDao
import javabot.dao.FactoidDao
import javabot.model.Admin
import javabot.model.ApiEvent
import javabot.model.Channel
import javabot.model.javadoc.JavadocApi
import javabot.web.CurrentUser
import javabot.web.views.TemplateService
import org.bson.types.ObjectId

@Path("/admin")
@ApplicationScoped
class AdminResource
@Inject
constructor(
    var templateService: TemplateService,
    private val adminDao: AdminDao,
    private val apiDao: ApiDao,
    private val configDao: ConfigDao,
    private val channelDao: ChannelDao,
    private val factoidDao: FactoidDao,
    private val javabot: Javabot,
    private val config: JavabotConfig,
    private val currentUser: CurrentUser,
) {

    /**
     * The admin behind this request. Every method must call this first: the settings in
     * application.properties only check that somebody is logged in, not that they are an admin.
     */
    private fun currentAdmin(): Admin =
        currentUser.email?.let { adminDao.getAdminByEmailAddress(it) }
            ?: throw WebApplicationException(403)

    @GET
    fun index(): TemplateInstance {
        return templateService.createAdminIndexView(
            currentUser.sessionToken,
            currentAdmin(),
            Admin(),
        )
    }

    @GET
    @Path("/config")
    fun config(): TemplateInstance {
        currentAdmin()
        return templateService.createConfigurationView(currentUser.sessionToken)
    }

    @GET
    @Path("/javadoc")
    fun javadoc(): TemplateInstance {
        currentAdmin()
        return templateService.createJavadocAdminView(currentUser.sessionToken)
    }

    @GET
    @Path("/newChannel")
    fun newChannel(): TemplateInstance {
        currentAdmin()
        return templateService.createChannelEditView(currentUser.sessionToken, Channel())
    }

    @GET
    @Path("/editChannel/{channel}")
    fun editChannel(@PathParam("channel") channel: String): TemplateInstance {
        currentAdmin()

        val channelOpt = channelDao.get(channel)
        if (channelOpt == null) {
            return templateService.createIndexView(currentUser.sessionToken)
        }
        return templateService.createChannelEditView(currentUser.sessionToken, channelOpt)
    }

    @POST
    @Path("/saveChannel")
    fun saveChannel(
        @FormParam("id") id: String?,
        @FormParam("name") name: String,
        @FormParam("key") key: String,
        @FormParam("logged") logged: Boolean,
    ): TemplateInstance {
        currentAdmin()
        val channel =
            if (id == null) Channel(name, key, logged) else Channel(ObjectId(id), name, key, logged)
        channelDao.save(channel)
        return index()
    }

    @POST
    @Path("/saveConfig")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    fun saveConfig(
        @FormParam("server") server: String,
        @FormParam("url") url: String,
        @FormParam("port") port: Int,
        @FormParam("historyLength") historyLength: Int,
        @FormParam("trigger") trigger: String,
        @FormParam("nick") nick: String,
        @FormParam("password") password: String,
        @FormParam("throttleThreshold") throttleThreshold: Int,
    ): TemplateInstance {
        currentAdmin()
        val config = configDao.get()
        config.server = server
        config.url = url
        config.port = port
        config.historyLength = historyLength
        config.trigger = trigger
        config.nick = nick
        config.password = password
        config.throttleThreshold = throttleThreshold
        configDao.save(config)
        return templateService.createConfigurationView(currentUser.sessionToken)
    }

    @POST
    @Path("/enableOperation/{name}")
    fun enableOperation(@PathParam("name") name: String): TemplateInstance {
        currentAdmin()
        javabot.enableOperation(name)
        return templateService.createConfigurationView(currentUser.sessionToken)
    }

    @POST
    @Path("/disableOperation/{name}")
    fun disableOperation(@PathParam("name") name: String): TemplateInstance {
        currentAdmin()
        javabot.disableOperation(name)
        return templateService.createConfigurationView(currentUser.sessionToken)
    }

    @GET
    @Path("/edit/{id}")
    fun editAdmin(@PathParam("id") id: String): TemplateInstance {
        val current = currentAdmin()

        return templateService.createAdminIndexView(
            currentUser.sessionToken,
            current,
            adminDao.find(ObjectId(id)),
        )
    }

    @POST
    @Path("/delete/{id}")
    fun deleteAdmin(@PathParam("id") id: String): TemplateInstance {
        currentAdmin()
        val admin = adminDao.find(ObjectId(id))
        if (admin != null && (!admin.botOwner)) {
            adminDao.delete(admin)
        }
        return index()
    }

    @POST
    @Path("/add")
    fun addAdmin(
        @FormParam("id") id: String?,
        @FormParam("ircName") ircName: String,
        @FormParam("hostName") hostName: String,
        @FormParam("emailAddress") emailAddress: String,
    ): TemplateInstance {
        val current = currentAdmin()
        val sameEmail = adminDao.getAdminByEmailAddress(emailAddress)
        val admin =
            if (id.isNullOrEmpty()) {
                sameEmail
            } else {
                adminDao.find(ObjectId(id)) ?: throw WebApplicationException(404)
            }
        // whoever can change an owner's email can log in as that owner
        if (admin?.botOwner == true && !current.botOwner) throw WebApplicationException(403)
        // a typo in your own email would lock you out
        if (admin?.id == current.id && emailAddress != current.emailAddress) {
            throw WebApplicationException(400)
        }
        // the email decides who is logged in, and the unique index may not exist
        if (sameEmail != null && sameEmail.id != admin?.id) throw WebApplicationException(409)
        if (admin == null) {
            adminDao.create(ircName, emailAddress, hostName)
        } else {
            admin.ircName = ircName
            admin.hostName = hostName
            admin.emailAddress = emailAddress
            adminDao.save(admin)
        }
        return index()
    }

    /** Answers with the new state, which javabot.js shows in the icon. */
    @POST
    @Path("/toggleLock/{id}")
    @Produces(MediaType.TEXT_PLAIN)
    fun toggleLock(@PathParam("id") id: String): String {
        currentAdmin()
        val factoid =
            (if (ObjectId.isValid(id)) factoidDao.find(ObjectId(id)) else null)
                ?: throw WebApplicationException(404)
        val locked = !factoid.locked
        factoidDao.setLocked(factoid.id, locked)
        return locked.toString()
    }

    @POST
    @Path("/addApi")
    fun addApi(
        @FormParam("name") name: String?,
        @FormParam("groupId") groupId: String?,
        @FormParam("artifactId") artifactId: String?,
        @FormParam("version") version: String?,
    ): TemplateInstance {
        val current = currentAdmin()
        // a browser sends "" for a field that was left empty
        val apiName = name?.trim().orEmpty().ifEmpty { artifactId?.trim().orEmpty() }
        val apiVersion = version?.trim().orEmpty()
        // both become folder names
        if (listOf(apiName, apiVersion).any { it in listOf("", ".", "..") || "/" in it }) {
            throw WebApplicationException(400)
        }
        val api =
            JavadocApi(
                config,
                apiName,
                groupId?.trim().orEmpty(),
                artifactId?.trim().orEmpty(),
                apiVersion,
            )
        apiDao.save(api)
        javabot.submitEvent(ApiEvent.add(current.emailAddress, api))

        return javadoc()
    }

    @POST
    @Path("/deleteApi/{id}")
    fun deleteApi(@PathParam("id") id: String): TemplateInstance {
        currentAdmin()
        apiDao.delete(ObjectId(id))
        return javadoc()
    }

    @POST
    @Path("/reloadApi/{id}")
    fun reloadApi(@PathParam("id") id: String): TemplateInstance {
        val current = currentAdmin()
        apiDao.find(ObjectId(id))?.let {
            javabot.submitEvent(ApiEvent.reload(current.emailAddress, it))
        }
        return javadoc()
    }
}
