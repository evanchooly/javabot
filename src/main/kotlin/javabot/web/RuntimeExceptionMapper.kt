package javabot.web

import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Inject
import jakarta.ws.rs.WebApplicationException
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.core.Response.Status.FORBIDDEN
import jakarta.ws.rs.core.Response.Status.INTERNAL_SERVER_ERROR
import jakarta.ws.rs.core.Response.Status.NOT_FOUND
import jakarta.ws.rs.core.Response.Status.UNAUTHORIZED
import jakarta.ws.rs.ext.ExceptionMapper
import jakarta.ws.rs.ext.Provider
import javabot.web.views.TemplateService
import org.slf4j.LoggerFactory

@Provider
@ApplicationScoped
class RuntimeExceptionMapper @Inject constructor(private val templateService: TemplateService) :
    ExceptionMapper<RuntimeException> {

    companion object {
        private val LOG = LoggerFactory.getLogger(RuntimeExceptionMapper::class.java)
    }

    override fun toResponse(runtime: RuntimeException): Response {
        val response = (runtime as? WebApplicationException)?.response
        val status = response?.status ?: INTERNAL_SERVER_ERROR.statusCode
        // Redirects and login challenges carry headers that the browser needs.
        if (response != null && (status < 400 || status == UNAUTHORIZED.statusCode)) {
            return response
        }
        val view =
            when (status) {
                FORBIDDEN.statusCode -> templateService.createError403View()
                NOT_FOUND.statusCode -> templateService.createError404View()
                else -> {
                    LOG.error(runtime.message, runtime)
                    templateService.createError500View()
                }
            }
        return Response.status(status).type(MediaType.TEXT_HTML).entity(view).build()
    }
}
