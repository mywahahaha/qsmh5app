package com.qishimeng.game.auth

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test

class GameboxLoginSessionTest {
    private val authorization get() = GameboxAuthorization.parse(JsonParser.parseString(GameboxLoginServiceTest.validResponse).asJsonObject)!!

    @Test fun confirmationPersistsResponseTokenOnceBeforeOpeningGame() {
        val store = InMemoryAccountTokenStore("old")
        val events = mutableListOf<String>()
        val session = GameboxLoginSession(store, { events += "game:${store.token}" }, { events += "fallback" })
        session.offer(authorization)
        assertEquals("old", store.token)
        assertTrue(session.isActive)
        session.confirm()
        session.confirm()
        session.fallback()
        assertEquals("business-token", store.token)
        assertEquals(listOf("game:business-token"), events)
        assertFalse(session.isActive)
    }

    @Test fun cancelAndStaleCallbacksNeverSaveTokensAndFallBackOnlyOnce() {
        val store = InMemoryAccountTokenStore(null)
        var fallbacks = 0
        val session = GameboxLoginSession(store, { error("不能登录") }, { fallbacks++ })
        session.offer(authorization)
        session.fallback()
        session.confirm()
        session.fallback()
        session.offer(authorization)
        session.confirm()
        assertEquals(1, fallbacks)
        assertNull(store.token)

        val destroyed = GameboxLoginSession(store, { error("不能登录") }, { error("销毁不能再开页面") })
        destroyed.close()
        destroyed.offer(authorization)
        destroyed.confirm()
        destroyed.fallback()
        assertNull(store.token)
    }

    @Test fun persistenceFailureFallsBackWithoutOpeningGame() {
        val store = object : AccountTokenStore {
            override var token: String?
                get() = null
                set(value) { throw IllegalStateException("无法保存") }
        }
        var fallbacks = 0
        val session = GameboxLoginSession(store, { error("不能登录") }, { fallbacks++ })
        session.offer(authorization)
        session.confirm()
        session.confirm()
        assertEquals(1, fallbacks)
    }

    @Test fun doesNotTreatInMemoryTokenAsSuccessfulDiskPersistence() {
        val store = object : AccountTokenStore {
            override var token: String? = "old"
            override fun saveToken(token: String) { throw java.io.IOException("磁盘写入失败") }
        }
        val events = mutableListOf<String>()
        val session = GameboxLoginSession(store, { events += "game" }, { events += "fallback" })
        session.offer(authorization)
        session.confirm()
        assertEquals(listOf("fallback"), events)
        assertEquals("old", store.token)
    }
}
