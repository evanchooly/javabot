package javabot.service

import jakarta.inject.Singleton
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

// People can post links to files of any size. YouTube's <title> starts about 830 KB into the page.
internal const val MAX_RESPONSE_BYTES = 1024 * 1024L

class HttpServiceException(message: String = "No message") : Exception(message)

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
            .build()

    open fun get(url: String): String =
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw HttpServiceException("${response.code} ${response.message}")
            }
            response.peekBody(MAX_RESPONSE_BYTES).string()
        }
}
