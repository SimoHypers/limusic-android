package com.simohypers.limusic.viewModel

import com.simohypers.limusic.domain.data.entities.GoogleAccountEntity
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.repository.AccountRepository
import com.simohypers.limusic.domain.repository.CommonRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.lang.reflect.Proxy
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** What a refused playlist edit is told about the sign-in, with a made-up web view and no network. */
class SessionRenewalTest {
    private val stale = "SAPISID=a; __Secure-3PAPISID=a; __Secure-3PSIDTS=old"
    private val fresh = "SAPISID=a; __Secure-3PAPISID=a; __Secure-3PSIDTS=new"

    /** Answers the calls [answer] knows; any other one fails the test. */
    private inline fun <reified T> fake(crossinline answer: (name: String, args: Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            answer(method.name, args ?: emptyArray())
        } as T

    /** The app around [YouTubeAccounts]: signed in with [stale], its web view answering with [webView]. */
    private inner class App(
        scope: CoroutineScope,
        webView: suspend App.() -> String?,
    ) {
        val stored = MutableStateFlow(stale)
        val pageId = MutableStateFlow("")
        val rejected = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val pagesLoaded = AtomicInteger()
        var row = GoogleAccountEntity(email = "@someone", cache = stale, isUsed = true)

        /** The cookie requests carry, a moment behind the stored one as in the app. */
        @Volatile var sending: String? = stale
        lateinit var renew: suspend (String) -> Boolean

        private val carrying =
            scope.launch {
                stored.collect {
                    delay(100)
                    sending = it
                }
            }

        val accounts =
            YouTubeAccounts(
                dataStoreManager =
                    fake<DataStoreManager> { name, args ->
                        when (name) {
                            "getCookie" -> stored
                            "getPageId" -> pageId
                            "getAuthUser" -> flowOf(0)
                            "setCookie" -> {
                                stored.value = args[0] as String
                                Unit
                            }
                            else -> error(name)
                        }
                    },
                accountRepository =
                    fake<AccountRepository> { name, args ->
                        when (name) {
                            "getAuthRejected" -> rejected
                            "getGoogleAccounts" -> flowOf(listOf(row))
                            "insertGoogleAccount" -> flowOf(1L).also { row = args[0] as GoogleAccountEntity }
                            "getYouTubeCookie" -> sending
                            "renewSessionWith" -> {
                                @Suppress("UNCHECKED_CAST")
                                renew = args[0] as suspend (String) -> Boolean
                                Unit
                            }
                            else -> error(name)
                        }
                    },
                commonRepository = fake<CommonRepository> { name, _ -> error(name) },
                freshJar = {
                    pagesLoaded.incrementAndGet()
                    webView()
                },
            )

        fun close() = carrying.cancel()
    }

    private fun app(
        webView: suspend App.() -> String?,
        test: suspend App.() -> Unit,
    ) = runBlocking {
        val app = App(this, webView)
        try {
            withTimeout(20.seconds) {
                app.accounts.saved.first { it.isNotEmpty() }
                app.test()
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun theEditIsSentAgainOnlyOnceRequestsCarryTheNewCookie() =
        app({ fresh }) {
            assertTrue(renew(stale))
            assertEquals(fresh, sending)
            assertEquals(fresh, row.cache)
        }

    @Test
    fun aSecondRefusalWithinFiveMinutesRenewsNothing() =
        app({ fresh }) {
            assertTrue(renew(stale))
            assertFalse(renew(fresh))
            assertEquals(1, pagesLoaded.get())
        }

    @Test
    fun anEditJoinsTheRenewalItsOwnRefusalStarted() =
        app({
            delay(300)
            fresh
        }) {
            rejected.subscriptionCount.first { it > 0 }
            rejected.emit(Unit)
            while (pagesLoaded.get() == 0) delay(10)
            assertTrue(renew(stale))
            assertEquals(1, pagesLoaded.get())
        }

    @Test
    fun aWebViewWithNothingNewerIsNoRenewal() =
        app({ null }) {
            assertFalse(renew(stale))
            assertEquals(stale, stored.value)
        }

    @Test
    fun aClearedJarIsNeverSaved() =
        app({ "__Secure-3PAPISID=a; __Secure-3PSIDTS=new" }) {
            assertFalse(renew(stale))
            assertEquals(stale, stored.value)
            assertEquals(stale, row.cache)
        }

    @Test
    fun anotherAccountSigningInMeanwhileDoesNotGetTheEdit() =
        app({
            stored.value = "SAPISID=b; __Secure-3PAPISID=b"
            fresh
        }) {
            assertFalse(renew(stale))
            assertEquals("SAPISID=b; __Secure-3PAPISID=b", stored.value)
        }

    @Test
    fun anotherChannelPickedMeanwhileDoesNotGetTheEdit() =
        app({
            pageId.value = "123"
            fresh
        }) {
            assertFalse(renew(stale))
            assertEquals(fresh, stored.value)
        }

    @Test
    fun leavingTheScreenDoesNotStopTheRenewal() =
        app({
            delay(300)
            fresh
        }) {
            coroutineScope {
                val edit = launch { renew(stale) }
                while (pagesLoaded.get() == 0) delay(10)
                edit.cancel()
            }
            assertEquals(fresh, stored.first { it != stale })
        }
}
