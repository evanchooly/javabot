package javabot.web

import io.quarkus.oidc.IdToken
import io.quarkus.security.identity.SecurityIdentity
import jakarta.enterprise.context.RequestScoped
import jakarta.inject.Inject
import java.util.UUID
import javabot.web.model.InMemoryUserCache.INSTANCE
import javabot.web.model.User
import org.eclipse.microprofile.jwt.Claims
import org.eclipse.microprofile.jwt.JsonWebToken

/** Who sent this request, according to the login session that Quarkus OIDC keeps. */
@RequestScoped
class CurrentUser @Inject constructor(private val identity: SecurityIdentity) {
    @Inject @field:IdToken lateinit var idToken: JsonWebToken

    /**
     * Null when nobody is logged in, or when the provider did not say that the email is verified:
     * some providers let people type in any address. The claim can be a Boolean, a JsonValue or a
     * string, so compare it as text.
     */
    val email: String? by lazy {
        if (
            identity.isAnonymous ||
                idToken.getClaim<Any?>(Claims.email_verified.name)?.toString() != "true"
        ) {
            null
        } else {
            idToken.getClaim<String?>(Claims.email.name)
        }
    }

    /**
     * Key for the lookups in TemplateService. It is random and never leaves the server, so nobody
     * can guess it.
     */
    val sessionToken: String? by lazy {
        email?.let {
            val user = User(UUID.randomUUID(), it, it)
            INSTANCE.put(user)
            user.sessionToken.toString()
        }
    }
}
