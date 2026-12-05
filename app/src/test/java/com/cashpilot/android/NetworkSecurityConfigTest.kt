package com.cashpilot.android

import android.content.Context
import android.content.pm.ApplicationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Check the shipped manifest and evaluate its config with Android's parser. */
// Same SDK as IconGoldenTest: Robolectric 4.17 cannot run this module's targetSdk.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NetworkSecurityConfigTest {

    private fun appConfig(): Any {
        val context: Context = RuntimeEnvironment.getApplication()
        val source = Class.forName("android.security.net.config.XmlConfigSource")
            .getConstructor(Context::class.java, Int::class.javaPrimitiveType, ApplicationInfo::class.java)
            .newInstance(context, R.xml.network_security_config, context.applicationInfo)
        val configSourceType = Class.forName("android.security.net.config.ConfigSource")
        return Class.forName("android.security.net.config.ApplicationConfig")
            .getConstructor(configSourceType)
            .newInstance(source)
    }

    @Test
    fun `the app manifest opts out of cleartext traffic`() {
        val info = RuntimeEnvironment.getApplication().applicationInfo
        assertEquals(0, info.flags and ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC)
        assertEquals(R.xml.network_security_config, info.javaClass.getField("networkSecurityConfigRes").getInt(info))
    }

    @Test
    fun `the platform config blocks cleartext for public and local hosts`() {
        val config = appConfig()
        val permitsCleartext = config.javaClass.getMethod("isCleartextTrafficPermitted", String::class.java)
        listOf(
            "cashpilot.example.com", "192.168.1.10", "10.0.0.1", "100.64.0.1",
            "fd12:3456::1", "cashpilot.local", "localhost", "127.0.0.1", "127.0.0.2", "::1",
        ).forEach {
            assertEquals("cleartext to $it", false, permitsCleartext.invoke(config, it))
        }
    }

    @Test
    fun `localhost has an explicit rule so Android 17 does not create an exception`() {
        val config = appConfig()
        val forHost = config.javaClass.getMethod("getConfigForHostname", String::class.java)
        assertNotSame(forHost.invoke(config, "cashpilot.example.com"), forHost.invoke(config, "localhost"))
    }
}
