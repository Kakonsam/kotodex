package com.catdex.app

import java.security.MessageDigest

/**
 * Настройки по умолчанию.
 * Чтобы общая галерея работала у всех сразу после установки,
 * впишите сюда адрес и ключ Supabase (см. SERVER.md) и пересоберите APK.
 * Их также можно указать в приложении: Настройки → Администрирование.
 */
object Config {
    const val SUPABASE_URL = "https://nseomuwtwhgfirnhyajo.supabase.co"
    const val SUPABASE_KEY = "sb_publishable_a82hLK0RqSGri2bPwdvtIg_ptYRgJBA"

    // В коде хранится не пароль, а его хэш: SHA-256 с солью, 10 000 повторов.
    private const val ADMIN_SALT = "mtkz-7f3a91c2"
    private const val ADMIN_HASH = "9a7eec269fc7873b72da4431a5aaa5e19116a05ce8df8cbda9b1598b9f2a6d5d"

    fun checkAdminPassword(input: String): Boolean = hash(input) == ADMIN_HASH

    private fun hash(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        var h = hex(md.digest((ADMIN_SALT + input).toByteArray(Charsets.UTF_8)))
        repeat(9999) { h = hex(md.digest(h.toByteArray(Charsets.UTF_8))) }
        return h
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}
