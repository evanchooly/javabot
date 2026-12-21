package javabot.service

import jakarta.inject.Singleton
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import okhttp3.OkHttpClient
import okhttp3.Request

// People can post links to files of any size. YouTube's <title> starts about 830 KB into the page.
internal const val MAX_RESPONSE_BYTES = 1024 * 1024L

class HttpServiceException(message: String = "No message") : IOException(message)

@Singleton
open class HttpService {
    private val client =
        OkHttpClient()
            .newBuilder()
            .callTimeout(15, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .connectTimeout(5, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request()
                val requestWithUserAgent =
                    request
                        .newBuilder()
                        .removeHeader("User-Agent")
                        .addHeader(
                            "User-Agent",
                            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/77.0.3865.90 Safari/537.36",
                        )
                        .build()
                chain.proceed(requestWithUserAgent)
            }
            .socketFactory(PublicSocketFactory())
            // a proxy would look up the address itself, where it can't be checked
            .proxy(Proxy.NO_PROXY)
            .build()

    /** People post links in a channel, and the bot must not open pages of its own network. */
    internal open fun mayFetch(address: InetAddress): Boolean = address.isPublic()

    open fun get(url: String): String =
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw HttpServiceException("${response.code} ${response.message}")
            }
            response.peekBody(MAX_RESPONSE_BYTES).string()
        }

    /** Checks each address right before connecting, which includes redirects and DNS answers. */
    private inner class PublicSocketFactory : SocketFactory() {
        override fun createSocket(): Socket =
            object : Socket() {
                override fun connect(endpoint: SocketAddress, timeout: Int) {
                    if (!mayFetch((endpoint as InetSocketAddress).address)) {
                        throw IOException("$endpoint is not a public address")
                    }
                    super.connect(endpoint, timeout)
                }
            }

        // OkHttp only uses the one above
        override fun createSocket(host: String, port: Int) = throw UnsupportedOperationException()

        override fun createSocket(host: String, port: Int, local: InetAddress, localPort: Int) =
            throw UnsupportedOperationException()

        override fun createSocket(host: InetAddress, port: Int) =
            throw UnsupportedOperationException()

        override fun createSocket(
            host: InetAddress,
            port: Int,
            local: InetAddress,
            localPort: Int,
        ) = throw UnsupportedOperationException()
    }
}

internal fun InetAddress.isPublic(): Boolean {
    val first = address[0].toInt() and 0xff
    val second = address[1].toInt() and 0xff
    return !(isLoopbackAddress ||
        isAnyLocalAddress ||
        isLinkLocalAddress ||
        isSiteLocalAddress ||
        isMulticastAddress ||
        // the private ranges that InetAddress does not know: 0.0.0.0/8, 100.64.0.0/10, fc00::/7
        (this is Inet4Address && (first == 0 || first == 100 && second in 64..127)) ||
        (this is Inet6Address && first and 0xfe == 0xfc))
}
