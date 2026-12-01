package com.qishimeng.game.auth

/** 所有入口由主线程调用；终态同时清除待授权数据，防止旧回调覆盖新账号。 */
class GameboxLoginSession(
    private val tokenStore: AccountTokenStore,
    private val onLoggedIn: () -> Unit,
    private val onFallback: () -> Unit
) {
    var isActive: Boolean = true
        private set
    private var authorization: GameboxAuthorization? = null
    private var verificationStarted = false

    fun beginVerification(): Boolean {
        if (!isActive || verificationStarted) return false
        verificationStarted = true
        return true
    }

    fun offer(value: GameboxAuthorization) {
        if (isActive) authorization = value
    }

    fun confirm() {
        if (!isActive) return
        val pending = authorization ?: return
        close()
        val saved = runCatching {
            tokenStore.saveToken(pending.token)
            check(tokenStore.token == pending.token)
        }.isSuccess
        if (saved) onLoggedIn() else onFallback()
    }

    fun fallback() {
        if (!isActive) return
        close()
        onFallback()
    }

    fun close() {
        isActive = false
        authorization = null
    }
}
