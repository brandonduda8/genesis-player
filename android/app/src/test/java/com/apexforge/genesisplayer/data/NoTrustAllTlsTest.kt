package com.apexforge.genesisplayer.data

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Regression guard: app code must use the platform default TLS trust store.
 * A custom X509TrustManager / HostnameVerifier / SSLContext in main sources is
 * how the old "accept any certificate" holes in ApolloNet and TasteSync got in.
 * If a server needs a non-public cert, pin it via network_security_config.xml
 * instead (see README "Apollo server TLS").
 */
class NoTrustAllTlsTest {

    private fun mainSources(): List<File> {
        // Gradle runs unit tests with the module dir (android/app) as cwd.
        val roots = listOf(File("src/main/java"), File("app/src/main/java"), File("android/app/src/main/java"))
        val root = roots.firstOrNull { it.isDirectory }
            ?: error("main sources not found from ${File(".").absolutePath}")
        return root.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "java") }.toList()
    }

    @Test
    fun mainSourcesFound() {
        assertTrue("expected Kotlin sources under src/main/java", mainSources().isNotEmpty())
    }

    @Test
    fun noCustomTrustManagersOrHostnameVerifiers() {
        val banned = listOf(
            "X509TrustManager",
            "checkServerTrusted",
            "HostnameVerifier",
            "hostnameVerifier",
            "setDefaultHostnameVerifier",
            "sslSocketFactory",
            "setDefaultSSLSocketFactory",
            "SSLContext.getInstance"
        )
        val hits = mainSources().flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line ->
                banned.firstOrNull { line.contains(it) }?.let { "${f.path}:${i + 1}: $it" }
            }
        }
        assertTrue("Custom TLS trust/hostname handling found (use platform default):\n" +
            hits.joinToString("\n"), hits.isEmpty())
    }

    @Test
    fun apolloEndpointsAreHttpsOnTsNet() {
        for (u in listOf(ApolloNet.CHAT_URL, ApolloNet.DROPS_URL, ApolloNet.DECIDE_URL,
                         ApolloNet.HISTORY_URL, RatingsStore.TASTE_URL)) {
            assertTrue("$u must be https", u.startsWith("https://"))
            assertTrue("$u must use the *.ts.net MagicDNS name (cert is issued for it)",
                java.net.URI(u).host.endsWith(".ts.net"))
        }
    }
}
