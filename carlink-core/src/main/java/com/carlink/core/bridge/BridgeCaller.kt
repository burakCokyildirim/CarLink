package com.carlink.core.bridge

import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

/**
 * Who may use the launcher bridge: only [PACKAGE], signed with [CERTIFICATE_SHA256]. Asked on every call;
 * nothing is cached, so a replaced launcher is judged anew.
 */
internal class BridgeCaller(
    private val packagesOf: (uid: Int) -> List<String>,
    /** SHA-256 of each certificate the package is signed with now, upper-case hex without separators. */
    private val signersOf: (packageName: String) -> Set<String>,
) {
    constructor(packages: PackageManager) : this(
        { uid -> packages.getPackagesForUid(uid)?.toList().orEmpty() },
        { name -> signers(packages, name) },
    )

    /** @throws SecurityException when [uid] is not the launcher. */
    fun check(uid: Int) {
        val allowed = runCatching { PACKAGE in packagesOf(uid) && signersOf(PACKAGE) == setOf(CERTIFICATE_SHA256) }.getOrDefault(false)
        if (!allowed) throw SecurityException("the CarLink bridge is not open to uid $uid")
    }

    companion object {
        const val PACKAGE = "com.ambient.launcher"
        const val CERTIFICATE_SHA256 = "C8A2E9BCCF597C2FB6DC66BEE293FC13F2FC47EC77BC6B2B0D52C11F51192AB8"

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02X".format(it.toInt() and 0xff) }

        @Suppress("DEPRECATION", "PackageManagerGetSignatures") // Every signer must match, so an added one is refused.
        private fun signers(packages: PackageManager, name: String): Set<String> {
            val signatures = if (Build.VERSION.SDK_INT >= 28) {
                packages.getPackageInfo(name, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
            } else packages.getPackageInfo(name, PackageManager.GET_SIGNATURES).signatures
            return signatures.orEmpty().map { sha256(it.toByteArray()) }.toSet()
        }
    }
}
