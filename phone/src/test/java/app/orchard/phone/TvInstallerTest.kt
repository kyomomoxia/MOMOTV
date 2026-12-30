package app.orchard.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TvInstallerTest {
    @Test fun saysWhyAnInstallFailed() {
        assertEquals(R.string.e_other_signer, TvInstaller.reason("Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: Package x signatures do not match]"))
        assertEquals(R.string.e_newer, TvInstaller.reason("Failure [INSTALL_FAILED_VERSION_DOWNGRADE]"))
        assertEquals(R.string.e_room, TvInstaller.reason("Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE]"))
        assertEquals(R.string.e_unfit, TvInstaller.reason("Failure [INSTALL_FAILED_OLDER_SDK]"))
        assertEquals(R.string.e_not_apk, TvInstaller.reason("Failure [INSTALL_PARSE_FAILED_NOT_APK]"))
        // Anything a firmware makes up: MOMOTV then tries its other build.
        assertEquals(R.string.e_refused, TvInstaller.reason("Failure [INSTALL_FAILED_USER_RESTRICTED]"))
        assertEquals(R.string.e_refused, TvInstaller.reason(""))
    }

    @Test fun readsThePageAddress() {
        assertEquals("http://192.168.1.9:8790/k7m2pq4x/", TvInstaller.pageIn("ACTIVITY ...\n  MOMOTV_PHONE=http://10.0.0.2:8790/k7m2pq4x\n", "192.168.1.9"))
        assertNull(TvInstaller.pageIn("No activities match", "192.168.1.9"))
    }

    @Test fun readsAddresses() {
        assertEquals("192.168.1.20", Tvs.address(" 192.168.1.20 "))
        assertEquals("192.168.1.20", Tvs.address("192。168。1。020"))
        for (bad in listOf("", "192.168.1", "192.168.1.256", "tv.local", "1.2.3.4.5", "192.168.1.")) assertNull(bad, Tvs.address(bad))
    }

    @Test fun readsATvsName() {
        assertEquals("http://192.168.1.9:49152/d.xml", Tvs.locationOf("HTTP/1.1 200 OK\r\nLocation: http://192.168.1.9:49152/d.xml\r\n\r\n"))
        assertNull(Tvs.locationOf("HTTP/1.1 200 OK\r\n\r\n"))
        assertEquals("客厅 & 电视", Tvs.nameOf("<device><friendlyName>客厅 &amp; 电视</friendlyName></device>"))
        assertNull(Tvs.nameOf("<device/>"))
    }
}
