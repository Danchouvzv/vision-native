package com.visionnative.glasses.ai

object CredentialRules {
    fun validSecret(secret: String) = secret.matches(Regex("sk-[A-Za-z0-9_-]{20,500}"))
    fun validPin(pin: String) = pin.matches(Regex("[0-9]{6}"))
    fun permittedPeer(uid: Int) = uid == 0 || uid == 2000
    fun validFrameSize(size: Int) = size in 1..1024
}
