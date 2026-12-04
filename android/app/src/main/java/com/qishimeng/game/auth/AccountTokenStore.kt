package com.qishimeng.game.auth

import android.content.Context
import com.qishimeng.game.privacy.EncryptedStringPreferences

interface AccountTokenStore {
    var token: String?

    /** 确认登录使用此入口；持久化实现须在成功写入后才返回。 */
    fun saveToken(token: String) { this.token = token }
}

class EncryptedAccountTokenStore(context: Context) : AccountTokenStore {
    private val storage = EncryptedStringPreferences(context, "account_token", "qishimeng_account_token")

    override var token: String?
        get() = storage.value
        set(value) {
            storage.value = value
        }

    override fun saveToken(token: String) = storage.save(token)
}
