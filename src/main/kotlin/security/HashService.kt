package com.todoapp.security

import at.favre.lib.crypto.bcrypt.BCrypt
import java.security.SecureRandom

class HashService {
    private val bcryptCost = 12

    fun hashPassword(password: String): String {
        return BCrypt.with(SecureRandom()).hashToString(bcryptCost, password.toCharArray())
    }

    fun verifyPassword(password: String, hash: String): Boolean {
        return BCrypt.verifyer().verify(password.toCharArray(), hash).verified
    }
}