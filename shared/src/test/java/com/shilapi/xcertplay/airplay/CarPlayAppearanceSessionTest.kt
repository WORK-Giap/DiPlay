package com.shilapi.xcertplay.airplay

import java.net.Socket
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class CarPlayAppearanceSessionTest {
    @After fun tearDown() {
        CarPlayAppearance.night = false
    }

    /** One controller keeps its config over several connections, so /info must read the mode when asked. */
    @Test fun infoDeclaresTheModeOfTheMomentTheIphoneAsks() {
        val session = AirPlaySession(
            socket = Socket(),
            config = AirPlayConfig("test", "02:00:00:00:00:02", "02:00:00:00:00:01", "366.0",
                main = AirPlayDisplayConfig(1280, 720)),
            identity = AirPlayIdentity.generate(), pairings = PairingStore(), mfi = null,
            listener = object : AirPlaySessionListener {},
            media = object : AirPlayMediaHandler {},
        )
        try {
            CarPlayAppearance.night = true
            assertEquals(1L, declaredMode(session))
            CarPlayAppearance.night = false
            assertEquals(0L, declaredMode(session))
        } finally { session.close() }
    }

    private fun declaredMode(session: AirPlaySession): Long {
        val response = AirPlaySession::class.java.getDeclaredMethod("handle", RtspMessage.Request::class.java)
            .apply { isAccessible = true }.invoke(session,
                RtspMessage.Request("GET", "/info", "RTSP/1.0", emptyMap(), ByteArray(0))) as RtspMessage.Response
        val info = BplistCodec.decode(response.body) as Map<*, *>
        val display = (info["displays"] as List<*>).single() as Map<*, *>
        return (display["uiAppearanceMode"] as Number).toLong()
    }
}
