package javabot.web.views

import com.antwerkz.sofia.Sofia
import io.quarkus.qute.Engine
import io.quarkus.qute.HtmlEscaper
import io.quarkus.qute.ReflectionValueResolver
import io.quarkus.qute.Template
import io.quarkus.qute.TemplateInstance
import io.quarkus.qute.TemplateLocator
import io.quarkus.qute.ValueResolver
import io.quarkus.qute.ValueResolvers
import io.quarkus.qute.Variant
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import java.io.InputStreamReader
import java.io.Reader
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Optional
import javabot.Javabot
import javabot.dao.AdminDao
import javabot.dao.ApiDao
import javabot.dao.ChangeDao
import javabot.dao.ChannelDao
import javabot.dao.ConfigDao
import javabot.dao.FactoidDao
import javabot.dao.KarmaDao
import javabot.dao.LogsDao
import javabot.dao.util.CleanHtmlConverter
import javabot.dao.util.QueryParam
import javabot.model.Admin
import javabot.model.Channel
import javabot.model.Factoid
import javabot.web.model.InMemoryUserCache.INSTANCE
import javabot.web.resources.BotResource

/**
 * Renders the site's Qute templates.
 *
 * This owns a standalone [Engine] rather than relying on CDI's `@Location`-injected [Template]
 * beans, building templates once at construction time rather than per-request.
 *
 * Pages nest as `main.html` -> `paged.html` -> `<child>.html`: [mainTemplate] always renders the
 * site chrome and dynamically includes whatever template is named by the "contentTemplate" data key
 * (see `templates/main.html`); paged views additionally set "pagedView" to name the innermost
 * content template that `templates/paged.html` includes.
 */
@ApplicationScoped
class TemplateService
@Inject
constructor(
    private val adminDao: AdminDao,
    private val channelDao: ChannelDao,
    private val factoidDao: FactoidDao,
    private val apiDao: ApiDao,
    private val karmaDao: KarmaDao,
    private val logsDao: LogsDao,
    private val changeDao: ChangeDao,
    private val configDao: ConfigDao,
    private val javabot: Javabot,
) {

    private val engine: Engine = buildEngine()

    private val mainTemplate: Template = engine.getTemplate("main.html")
    private val error403Template: Template = engine.getTemplate("error/403.html")
    private val error404Template: Template = engine.getTemplate("error/404.html")
    private val error500Template: Template = engine.getTemplate("error/500.html")

    // Index view
    fun createIndexView(sessionToken: String?): TemplateInstance {
        return mainTemplate.data(shellData(sessionToken))
    }

    // Factoids view
    fun createFactoidsView(sessionToken: String?, page: Int, filter: Factoid): TemplateInstance {
        val pageData = PageData(page, factoidDao.countFiltered(filter), ITEMS_PER_PAGE)
        val factoids =
            factoidDao.getFactoidsFiltered(
                QueryParam(pageData.index, ITEMS_PER_PAGE, "Name", true),
                filter,
            )

        val data = shellData(sessionToken)
        data["contentTemplate"] = "paged.html"
        data["pagedView"] = "factoids.html"
        data.putAll(pagedData(pageData, factoids))
        val query =
            listOf("name" to filter.name, "value" to filter.value, "userName" to filter.userName)
                .joinToString("") { (key, value) -> "&$key=${encode(value)}" }
        data["nextPage"] = pageData.nextPage?.plus(query)
        data["previousPage"] = pageData.previousPage?.plus(query)
        data["filter"] = filter
        return mainTemplate.data(data)
    }

    // Karma view
    fun createKarmaView(sessionToken: String?, page: Int): TemplateInstance {
        val pageData = PageData(page, karmaDao.count(), ITEMS_PER_PAGE)
        val karmaList = karmaDao.list(QueryParam(pageData.index, ITEMS_PER_PAGE, "value", false))

        val data = shellData(sessionToken)
        data["contentTemplate"] = "paged.html"
        data["pagedView"] = "karma.html"
        data.putAll(pagedData(pageData, karmaList))
        return mainTemplate.data(data)
    }

    // Changes view
    fun createChangesView(
        sessionToken: String?,
        page: Int,
        message: String?,
        date: LocalDateTime?,
    ): TemplateInstance {
        val pageData = PageData(page, changeDao.count(message, date), ITEMS_PER_PAGE)
        val changes =
            changeDao.getChanges(
                QueryParam(pageData.index, ITEMS_PER_PAGE, "updated"),
                message,
                date,
            )

        val data = shellData(sessionToken)
        data["contentTemplate"] = "paged.html"
        data["pagedView"] = "changes.html"
        data.putAll(pagedData(pageData, changes))
        val query = message?.let { "&message=${encode(it)}" } ?: ""
        data["nextPage"] = pageData.nextPage?.plus(query)
        data["previousPage"] = pageData.previousPage?.plus(query)
        data["message"] = message
        return mainTemplate.data(data)
    }

    // Logs view
    fun createLogsView(
        sessionToken: String?,
        channel: String,
        date: LocalDateTime,
    ): TemplateInstance {
        val logs = logsDao.findByChannel(channel, date, isAdmin(sessionToken))
        // Filter the log content
        for (log in logs) {
            log.message =
                CleanHtmlConverter.convert(log.message) { s -> Sofia.logsAnchorFormat(s, s) }
        }

        val today = BotResource.FORMAT.format(date)
        val yesterday = BotResource.FORMAT.format(date.minusDays(1))
        val tomorrow = BotResource.FORMAT.format(date.plusDays(1))

        val data = shellData(sessionToken)
        data["contentTemplate"] = "logs.html"
        data["logs"] = logs
        data["channel"] = channel
        data["today"] = today
        data["yesterday"] = yesterday
        data["tomorrow"] = tomorrow
        return mainTemplate.data(data)
    }

    // Admin index view
    fun createAdminIndexView(
        sessionToken: String?,
        current: Admin,
        editing: Admin?,
    ): TemplateInstance {
        val data = shellData(sessionToken)
        data["contentTemplate"] = "admin/index.html"
        data["current"] = current
        data["editing"] = editing
        data["admins"] = adminDao.findAll()
        return mainTemplate.data(data)
    }

    // Configuration view
    fun createConfigurationView(sessionToken: String?): TemplateInstance {
        val config = configDao.get()
        val operations = javabot.getAllOperations().values.sortedBy { it.getName() }
        val currentOps = config.operations.toSet()

        val data = shellData(sessionToken)
        data["contentTemplate"] = "admin/configuration.html"
        data["configuration"] = config
        data["operations"] = operations
        data["currentOps"] = currentOps
        return mainTemplate.data(data)
    }

    // Channel edit view
    fun createChannelEditView(sessionToken: String?, channel: Channel): TemplateInstance {
        val data = shellData(sessionToken)
        data["contentTemplate"] = "admin/editChannel.html"
        data["channel"] = channel
        return mainTemplate.data(data)
    }

    // Javadoc admin view
    fun createJavadocAdminView(sessionToken: String?): TemplateInstance {
        val data = shellData(sessionToken)
        data["contentTemplate"] = "admin/javadoc.html"
        return mainTemplate.data(data)
    }

    // Error views
    fun createError403View(): TemplateInstance {
        return error403Template.data("image", getRandomImage(IMAGE_403))
    }

    fun createError404View(): TemplateInstance {
        return error404Template.data("image", getRandomImage(IMAGE_404))
    }

    fun createError500View(): TemplateInstance {
        return error500Template.data("image", getRandomImage(IMAGE_500))
    }

    // Data shared by every page that renders through main.html
    private fun shellData(sessionToken: String?): MutableMap<String, Any?> {
        return mutableMapOf(
            "factoidCount" to factoidDao.count(),
            "loggedIn" to isLoggedIn(sessionToken),
            "isAdmin" to isAdmin(sessionToken),
            "channels" to channelDao.getChannels(isAdmin(sessionToken)),
            "currentChannel" to "",
            "apis" to apiDao.findAll(),
            "sofia" to Sofia,
            "errors" to emptyList<String>(),
            "hasErrors" to false,
            "contentTemplate" to null,
        )
    }

    // Data shared by every page rendered through paged.html
    private fun pagedData(pageData: PageData, pageItems: List<*>): Map<String, Any?> {
        return mapOf(
            "page" to pageData.page,
            "itemCount" to pageData.itemCount,
            "pageCount" to pageData.pageCount,
            "startRange" to pageData.startRange,
            "endRange" to pageData.endRange,
            "nextPage" to pageData.nextPage,
            "previousPage" to pageData.previousPage,
            "pageItems" to pageItems,
        )
    }

    private fun isLoggedIn(sessionToken: String?): Boolean {
        return INSTANCE.getBySessionToken(sessionToken) != null
    }

    private fun isAdmin(sessionToken: String?): Boolean {
        val user = INSTANCE.getBySessionToken(sessionToken)
        return user != null && adminDao.getAdminByEmailAddress(user.email) != null
    }

    private fun getRandomImage(images: Array<String>): String {
        return images.random()
    }

    // Builds a standalone Qute engine that loads templates from src/main/resources/templates
    // on the classpath and knows how to format the domain dates/strings the templates use.
    private fun buildEngine(): Engine {
        return Engine.builder()
            .addDefaults()
            .addValueResolver(dateResolver("format", DATE_TIME_FORMATTER))
            .addValueResolver(dateResolver("logFormat", LOG_FORMAT))
            .addValueResolver(
                ValueResolver.builder()
                    .applyToBaseClass(String::class.java)
                    .applyToName("urlEncode")
                    .applyToNoParameters()
                    .resolveSync { ctx -> encode(ctx.base as String) }
                    .build()
            )
            .addValueResolver(
                ValueResolver.builder()
                    .applyToBaseClass(Enum::class.java)
                    .applyToName("toLowerCase")
                    .applyToNoParameters()
                    .resolveSync { ctx -> (ctx.base as Enum<*>).name.lowercase() }
                    .build()
            )
            // addDefaults() only wires up map/collection/logic resolvers; plain bean property
            // access (channel.name, factoid.value, admin.ircName, ...) needs this explicitly.
            .addValueResolver(ReflectionValueResolver())
            // A hand-built engine does not escape by default, and this text comes from IRC users.
            .addResultMapper(HtmlEscaper(listOf(Variant.TEXT_HTML)))
            .addValueResolver(ValueResolvers.rawResolver())
            .addLocator(::locate)
            .build()
    }

    private fun encode(value: String?): String =
        URLEncoder.encode(value ?: "", StandardCharsets.UTF_8)

    private fun dateResolver(name: String, formatter: DateTimeFormatter): ValueResolver {
        return ValueResolver.builder()
            .applyToBaseClass(LocalDateTime::class.java)
            .applyToName(name)
            .applyToNoParameters()
            .resolveSync { ctx -> formatter.format(ctx.base as LocalDateTime) }
            .build()
    }

    private fun locate(id: String): Optional<TemplateLocator.TemplateLocation> {
        val resource = javaClass.classLoader.getResource("templates/$id") ?: return Optional.empty()
        return Optional.of(
            object : TemplateLocator.TemplateLocation {
                override fun read(): Reader =
                    InputStreamReader(resource.openStream(), StandardCharsets.UTF_8)

                override fun getVariant(): Optional<Variant> =
                    Optional.of(Variant.forContentType(Variant.TEXT_HTML))
            }
        )
    }

    // Helper data class for paged views
    data class PageData(val requestedPage: Int, val itemCount: Long, val itemsPerPage: Int) {
        val pageCount: Int =
            (itemCount.toDouble() / itemsPerPage).let { kotlin.math.ceil(it).toInt() }

        val page: Int =
            when {
                requestedPage < 1 -> 1
                requestedPage > pageCount -> pageCount
                else -> requestedPage
            }

        val index: Int =
            when {
                itemCount == 0L -> -1
                (page - 1) * itemsPerPage > itemCount -> (pageCount - 1) * itemsPerPage
                else -> (page - 1) * itemsPerPage
            }

        val startRange: Long = index + 1L

        val endRange: Long = minOf(itemCount, startRange + itemsPerPage - 1)

        val nextPage: String? = if (page + 1 <= pageCount) "?page=${page + 1}" else null

        val previousPage: String? = if (page > 1) "?page=${page - 1}" else null
    }

    companion object {
        val DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm")
        val LOG_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        const val ITEMS_PER_PAGE = 50
        private val IMAGE_403 = arrayOf("403_1.gif", "403_2.gif", "403_3.gif")
        private val IMAGE_404 = arrayOf("404_1.gif", "404_2.gif", "404_3.gif", "404_4.gif")
        private val IMAGE_500 = arrayOf("500.gif")
    }
}
