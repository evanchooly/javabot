package javabot.web.resources

import io.dropwizard.views.View
import javabot.Javabot
import javabot.JavabotConfig
import javabot.dao.AdminDao
import javabot.dao.ApiDao
import javabot.dao.ChannelDao
import javabot.dao.ConfigDao
import javabot.model.Admin
import javabot.model.ApiEvent
import javabot.model.Channel
import javabot.model.javadoc.JavadocApi
import javabot.web.JavabotConfiguration
import javabot.web.model.InMemoryUserCache.INSTANCE
import javabot.web.views.ViewFactory
import javax.inject.Inject
import javax.servlet.http.HttpServletRequest
import javax.ws.rs.Consumes
import javax.ws.rs.FormParam
import javax.ws.rs.GET
import javax.ws.rs.POST
import javax.ws.rs.Path
import javax.ws.rs.PathParam
import javax.ws.rs.WebApplicationException
import javax.ws.rs.core.Context
import javax.ws.rs.core.MediaType
import org.bson.types.ObjectId

@Path("/admin")
class AdminResource
@Inject
constructor(
    var viewFactory: ViewFactory,
    var adminDao: AdminDao,
    var apiDao: ApiDao,
    var configDao: ConfigDao,
    var channelDao: ChannelDao,
    var javabot: Javabot,
    var config: JavabotConfig,
) {

    /** The logged in admin. Every method must call this first: nothing else checks the caller. */
    private fun currentAdmin(request: HttpServletRequest): Admin {
        val session =
            request.cookies?.firstOrNull { it.name == JavabotConfiguration.SESSION_TOKEN_NAME }
        val user = INSTANCE.getBySessionToken(session?.value) ?: throw WebApplicationException(401)
        return adminDao.getAdminByEmailAddress(user.email) ?: throw WebApplicationException(403)
    }

    @GET
    fun index(@Context request: HttpServletRequest): View {
        return viewFactory.createAdminIndexView(request, currentAdmin(request), Admin())
    }

    @GET
    @Path("/config")
    fun config(@Context request: HttpServletRequest): View {
        currentAdmin(request)
        return viewFactory.createConfigurationView(request)
    }

    @GET
    @Path("/javadoc")
    fun javadoc(@Context request: HttpServletRequest): View {
        currentAdmin(request)
        return viewFactory.createJavadocAdminView(request)
    }

    @GET
    @Path("/newChannel")
    fun newChannel(@Context request: HttpServletRequest): View {
        currentAdmin(request)
        return viewFactory.createChannelEditView(request, Channel())
    }

    @GET
    @Path("/editChannel/{channel}")
    fun editChannel(
        @Context request: HttpServletRequest,
        @PathParam("channel") channel: String,
    ): View {

        // TODO redirect to / if channel is null
        currentAdmin(request)
        return viewFactory.createChannelEditView(request, channelDao.get(channel)!!)
    }

    @POST
    @Path("/saveChannel")
    fun saveChannel(
        @Context request: HttpServletRequest,
        @FormParam("id") id: String?,
        @FormParam("name") name: String,
        @FormParam("key") key: String,
        @FormParam("logged") logged: Boolean,
    ): View {
        currentAdmin(request)
        val channel =
            if (id == null) Channel(name, key, logged) else Channel(ObjectId(id), name, key, logged)
        channelDao.save(channel)
        return index(request)
    }

    @POST
    @Path("/saveConfig")
    @Consumes(MediaType.APPLICATION_FORM_URLENCODED)
    fun saveConfig(
        @Context request: HttpServletRequest,
        @FormParam("server") server: String,
        @FormParam("url") url: String,
        @FormParam("port") port: Int,
        @FormParam("historyLength") historyLength: Int,
        @FormParam("trigger") trigger: String,
        @FormParam("nick") nick: String,
        @FormParam("password") password: String,
        @FormParam("throttleThreshold") throttleThreshold: Int,
        @FormParam("minimumNickServAge") minimumNickServAge: Int,
    ): View {
        currentAdmin(request)
        val config = configDao.get()
        config.server = server
        config.url = url
        config.port = port
        config.historyLength = historyLength
        config.trigger = trigger
        config.nick = nick
        config.password = password
        config.throttleThreshold = throttleThreshold
        config.minimumNickServAge = minimumNickServAge
        configDao.save(config)
        return viewFactory.createConfigurationView(request)
    }

    @POST
    @Path("/enableOperation/{name}")
    fun enableOperation(
        @Context request: HttpServletRequest,
        @PathParam("name") name: String,
    ): View {
        currentAdmin(request)
        javabot.enableOperation(name)
        return viewFactory.createConfigurationView(request)
    }

    @POST
    @Path("/disableOperation/{name}")
    fun disableOperation(
        @Context request: HttpServletRequest,
        @PathParam("name") name: String,
    ): View {
        currentAdmin(request)
        javabot.disableOperation(name)
        return viewFactory.createConfigurationView(request)
    }

    @GET
    @Path("/edit/{id}")
    fun editAdmin(@Context request: HttpServletRequest, @PathParam("id") id: String): View {
        val current = currentAdmin(request)
        return viewFactory.createAdminIndexView(request, current, adminDao.find(ObjectId(id)))
    }

    @POST
    @Path("/delete/{id}")
    fun deleteAdmin(@Context request: HttpServletRequest, @PathParam("id") id: String): View {
        currentAdmin(request)
        val admin = adminDao.find(ObjectId(id))
        if (admin != null && (!admin.botOwner)) {
            adminDao.delete(admin)
        }
        return index(request)
    }

    @POST
    @Path("/add")
    fun addAdmin(
        @Context request: HttpServletRequest,
        @FormParam("ircName") ircName: String,
        @FormParam("hostName") hostName: String,
        @FormParam("emailAddress") emailAddress: String,
    ): View {
        currentAdmin(request)
        var admin: Admin? = adminDao.getAdminByEmailAddress(emailAddress)
        if (admin == null) {
            admin = Admin(ircName, emailAddress, hostName, true)
        } else {
            admin.ircName = ircName
            admin.hostName = hostName
            admin.emailAddress = emailAddress
        }
        adminDao.save(admin)
        return index(request)
    }

    @POST
    @Path("/addApi")
    fun addApi(
        @Context request: HttpServletRequest,
        @FormParam("name") name: String?,
        @FormParam("groupId") groupId: String?,
        @FormParam("artifactId") artifactId: String?,
        @FormParam("version") version: String?,
    ): View {
        val current = currentAdmin(request)
        version?.let {
            val apiName = name ?: artifactId ?: throw WebApplicationException(400)
            val api = JavadocApi(config, apiName, groupId ?: "", artifactId ?: "", version)
            apiDao.save(api)
            apiDao.save(ApiEvent.add(current.emailAddress, api))
        }

        return javadoc(request)
    }

    @POST
    @Path("/deleteApi/{id}")
    fun deleteApi(@Context request: HttpServletRequest, @PathParam("id") id: String): View {
        currentAdmin(request)
        apiDao.delete(ObjectId(id))
        return javadoc(request)
    }

    @POST
    @Path("/reloadApi/{id}")
    fun reloadApi(@Context request: HttpServletRequest, @PathParam("id") id: String): View {
        val current = currentAdmin(request)
        apiDao.find(ObjectId(id))?.let { apiDao.save(ApiEvent.reload(current.emailAddress, it)) }
        return javadoc(request)
    }
}
