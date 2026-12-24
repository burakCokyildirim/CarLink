package com.carlink.core.bridge

import org.junit.Assert.assertThrows
import org.junit.Test

class BridgeCallerTest {
    private val right = BridgeCaller.CERTIFICATE_SHA256
    private fun check(packages: List<String>, signers: Set<String>) = BridgeCaller({ packages }, { signers }).check(10_123)
    private fun refused(packages: List<String>, signers: Set<String>) {
        assertThrows(SecurityException::class.java) { check(packages, signers) }
    }

    @Test fun theLauncherWithItsCertificateMayCall() = check(listOf(BridgeCaller.PACKAGE), setOf(right))

    @Test fun anotherPackageWithTheSameCertificateIsRefused() = refused(listOf("com.example.other"), setOf(right))

    @Test fun theRightPackageWithAnotherCertificateIsRefused() = refused(listOf(BridgeCaller.PACKAGE), setOf("00".repeat(32)))

    @Test fun aSecondSignerIsRefused() = refused(listOf(BridgeCaller.PACKAGE), setOf(right, "00".repeat(32)))

    @Test fun anUnsignedOrUnknownCallerIsRefused() {
        refused(listOf(BridgeCaller.PACKAGE), emptySet())
        refused(emptyList(), setOf(right))
    }

    @Test fun aPackageThatCannotBeReadIsRefused() {
        assertThrows(SecurityException::class.java) {
            BridgeCaller({ listOf(BridgeCaller.PACKAGE) }, { error("not installed") }).check(10_123)
        }
    }
}
