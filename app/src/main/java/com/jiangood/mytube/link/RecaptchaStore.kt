package com.jiangood.mytube.link

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object RecaptchaStore {
    private val _challenge = MutableStateFlow<String?>(null)
    val challenge: StateFlow<String?> = _challenge

    @Volatile
    var cookie: String? = null
        private set

    fun requireChallenge(url: String) {
        _challenge.value = url
    }

    fun clearChallenge() {
        _challenge.value = null
    }

    fun setCookie(value: String?) {
        cookie = value
    }
}
