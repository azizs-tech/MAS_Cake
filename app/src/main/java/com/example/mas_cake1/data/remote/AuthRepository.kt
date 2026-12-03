package com.example.mas_cake1.data.remote

import com.example.mas_cake1.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AuthRepository(private val api: AuthApi, private val sessions: SessionStore) {
    val session = sessions.session

    suspend fun register(name: String, phone: String, email: String, password: String) {
        accept(api.register(RegisterRequest(name.trim(), email.trim(), password, phone.trim())))
    }

    suspend fun login(email: String, password: String) {
        accept(api.login(LoginRequest(email.trim(), password)))
    }

    suspend fun profile(): SessionUser {
        val expected = requireNotNull(session.value)
        return acceptProfile(api.profile(), expected)
    }

    suspend fun updateProfile(name: String, phone: String, email: String): SessionUser {
        val expected = requireNotNull(session.value)
        val phoneField = phone.trim().takeUnless { it.isEmpty() && expected.user.phone.isEmpty() }
        return acceptProfile(api.updateProfile(ProfileRequest(name.trim(), phoneField, email.trim())), expected)
    }

    private suspend fun acceptProfile(dto: UserDto, expected: Session): SessionUser = withContext(Dispatchers.IO) {
        val user = dto.toUser()
        // A delayed response must never resurrect a logged-out or replaced session.
        sessions.updateUserIfToken(expected.accessToken, user)
        user
    }

    private suspend fun accept(response: AuthResponse) = withContext(Dispatchers.IO) {
        require(response.accessToken.isNotBlank())
        sessions.save(Session(response.accessToken, response.user.toUser(), BuildConfig.BASE_URL))
    }

    suspend fun logout() = withContext(Dispatchers.IO) { sessions.clearIfToken(null) }
}

private fun UserDto.toUser(): SessionUser {
    require(id.isNotBlank() && email.isNotBlank() && role in setOf("CUSTOMER", "SELLER", "ADMIN"))
    return SessionUser(id, name, email, phone.orEmpty(), role)
}
