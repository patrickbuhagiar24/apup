package com.patrickbuhagiar24.apup;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DeviceGateTest {

    private static final String[] ABIS = {"armeabi-v7a", "armeabi"};

    @Test
    public void supportedWhenModelDeviceAndBoardAreP291() {
        DeviceGate.Result result = DeviceGate.check("p291", "p291", "p291", ABIS);

        assertTrue(result.isSupported());
        assertEquals(DeviceGate.Reason.SUPPORTED, result.getReason());
    }

    @Test
    public void supportedIsCaseInsensitive() {
        DeviceGate.Result result = DeviceGate.check("P291", "P291", "P291", ABIS);

        assertTrue(result.isSupported());
    }

    @Test
    public void supportedWhenOnlyOneFieldMatches() {
        assertTrue(DeviceGate.check("other", "p291", "other", ABIS).isSupported());
        assertTrue(DeviceGate.check("other", "other", "p291", ABIS).isSupported());
        assertTrue(DeviceGate.check("p291", "other", "other", ABIS).isSupported());
    }

    @Test
    public void wrongDeviceIsRejected() {
        DeviceGate.Result result = DeviceGate.check("x96", "x96max", "s905", ABIS);

        assertFalse(result.isSupported());
        assertEquals(DeviceGate.Reason.WRONG_DEVICE, result.getReason());
    }

    @Test
    public void nullFieldsAreRejected() {
        DeviceGate.Result result = DeviceGate.check(null, null, null, ABIS);

        assertFalse(result.isSupported());
        assertEquals(DeviceGate.Reason.WRONG_DEVICE, result.getReason());
    }

    @Test
    public void p291WithoutArmeabiV7aIsRejected() {
        DeviceGate.Result result = DeviceGate.check("p291", "p291", "p291", new String[]{"arm64-v8a"});

        assertFalse(result.isSupported());
        assertEquals(DeviceGate.Reason.WRONG_ABI, result.getReason());
    }

    @Test
    public void p291WithEmptyAbiListIsRejected() {
        DeviceGate.Result result = DeviceGate.check("p291", "p291", "p291", new String[0]);

        assertFalse(result.isSupported());
        assertEquals(DeviceGate.Reason.WRONG_ABI, result.getReason());
    }
}
