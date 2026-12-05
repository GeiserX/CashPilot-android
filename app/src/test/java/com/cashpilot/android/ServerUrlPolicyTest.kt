package com.cashpilot.android

import com.cashpilot.android.util.ServerUrlPolicy
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

/** The same HTTPS rule applies on every network. */
class ServerUrlPolicyTest {

    @ParameterizedTest(name = "allowed: {0}")
    @ValueSource(
        strings = [
            "https://cashpilot.example.com",
            "https://8.8.8.8:8443/",
            "HTTPS://localhost:8080",
            "https://192.168.1.10:8443/",
            "https://[fd12:3456::1]",
            "https://cashpilot.local",
            "https://cashpilot.example-tailnet.ts.net",
        ],
    )
    fun `sends the key`(url: String) {
        assertTrue(ServerUrlPolicy.allowsToken(url))
    }

    @ParameterizedTest(name = "refused: {0}")
    @ValueSource(
        strings = [
            "http://cashpilot.example.com",
            "http://8.8.8.8",
            "HTTP://localhost",
            "http://127.0.0.1:8080",
            "http://[::1]",
            "http://192.168.1.10",
            "http://10.1.2.3",
            "http://172.16.0.1",
            "http://169.254.10.20",
            "http://100.64.0.1",
            "http://[fd12:3456::1]",
            "http://[fe80::1]",
            "http://cashpilot.local",
            "http://cashpilot.lan",
            "http://cashpilot.home.arpa",
            "http://cashpilot.internal",
            "http://cashpilot.example-tailnet.ts.net",
            "http://cashpilot:8080",
            "ftp://192.168.1.10",
            "cashpilot.example.com",
            "",
        ],
    )
    fun `refuses the key`(url: String) {
        assertFalse(ServerUrlPolicy.allowsToken(url))
    }
}
