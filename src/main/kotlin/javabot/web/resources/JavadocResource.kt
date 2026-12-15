package javabot.web.resources

import jakarta.ws.rs.GET
import jakarta.ws.rs.NotFoundException
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.core.Response
import java.io.File
import java.net.URLConnection

/** Serves the Javadoc that the bot unpacked into the `javadoc` folder. */
@Path("/javadoc")
class JavadocResource {
    @GET
    @Path("/{path:.+}")
    fun file(@PathParam("path") path: String): Response {
        val root = File("javadoc").canonicalFile
        val file = File(root, path).canonicalFile
        if (!file.startsWith(root) || !file.isFile) {
            throw NotFoundException()
        }
        val type =
            when (file.extension) {
                "js" -> "text/javascript"
                "css" -> "text/css"
                else -> URLConnection.guessContentTypeFromName(file.name)
            }
        // These pages come from other people's jars. The sandbox keeps their scripts away from the
        // admin pages, which share this site and its login.
        return Response.ok(file, type ?: "application/octet-stream")
            .header("Content-Security-Policy", "sandbox allow-scripts allow-popups allow-forms")
            .header("X-Content-Type-Options", "nosniff")
            .build()
    }
}
