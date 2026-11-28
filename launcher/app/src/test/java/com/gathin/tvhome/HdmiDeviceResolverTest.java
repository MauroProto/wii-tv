package com.gathin.tvhome;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/** Unit tests for HdmiDeviceResolver device naming, port parsing, and active source selection. */
public class HdmiDeviceResolverTest {

    @Test
    public void parsePortNumberMapsTclAndGenericIds() {
        assertEquals(1, HdmiDeviceResolver.parsePortNumber("com.tcl.tvinput/.TvPassThroughService/HW15"));
        assertEquals(2, HdmiDeviceResolver.parsePortNumber("com.tcl.tvinput/.TvPassThroughService/HW16"));
        assertEquals(3, HdmiDeviceResolver.parsePortNumber("com.tcl.tvinput/.TvPassThroughService/HW17"));
        assertEquals(4, HdmiDeviceResolver.parsePortNumber("com.tcl.tvinput/.TvPassThroughService/HW18"));
        assertEquals(2, HdmiDeviceResolver.parsePortNumber("HDMI_2"));
        assertEquals(3, HdmiDeviceResolver.parsePortNumber("input.hdmi3"));
        assertEquals(1, HdmiDeviceResolver.parsePortNumber(null));
    }

    @Test
    public void formatDeviceNameNormalizesConsolesAndPc() {
        assertEquals("Nintendo Switch", HdmiDeviceResolver.formatDeviceName("NintendoSwitch", "Smart TV Pro"));
        assertEquals("Nintendo Switch", HdmiDeviceResolver.formatDeviceName("HDMI 1 (Nintendo Switch)", "Smart TV Pro"));
        assertEquals("Switch", HdmiDeviceResolver.formatDeviceName("Switch", "Smart TV Pro"));
        assertEquals("PlayStation 5", HdmiDeviceResolver.formatDeviceName("PS5", "Smart TV Pro"));
        assertEquals("PlayStation 5", HdmiDeviceResolver.formatDeviceName("PlayStation 5 - HDMI 2", "Smart TV Pro"));
        assertEquals("PlayStation 4", HdmiDeviceResolver.formatDeviceName("PlayStation4", "Smart TV Pro"));
        assertEquals("Xbox Series X", HdmiDeviceResolver.formatDeviceName("XboxSeriesX", "Smart TV Pro"));
        assertEquals("Apple TV", HdmiDeviceResolver.formatDeviceName("AppleTV", "Smart TV Pro"));
        assertEquals("Fire TV", HdmiDeviceResolver.formatDeviceName("FireStick", "Smart TV Pro"));
        assertEquals("PC", HdmiDeviceResolver.formatDeviceName("NVIDIA GeForce RTX 3090", "Smart TV Pro"));
        assertEquals("PC", HdmiDeviceResolver.formatDeviceName("AMD Radeon RX 7800", "Smart TV Pro"));
        assertEquals("PC", HdmiDeviceResolver.formatDeviceName("Intel(R) UHD Graphics", "Smart TV Pro"));
        assertEquals("PC", HdmiDeviceResolver.formatDeviceName("PC", "Smart TV Pro"));
        assertEquals("NVIDIA Shield", HdmiDeviceResolver.formatDeviceName("SHIELD Android TV", "Smart TV Pro"));
    }

    @Test
    public void formatDeviceNameRejectsGenericAndSinkNames() {
        assertNull(HdmiDeviceResolver.formatDeviceName(null, "Smart TV Pro"));
        assertNull(HdmiDeviceResolver.formatDeviceName("", "Smart TV Pro"));
        assertNull(HdmiDeviceResolver.formatDeviceName("HDMI", "Smart TV Pro"));
        assertNull(HdmiDeviceResolver.formatDeviceName("HDMI 1", "Smart TV Pro"));
        assertNull(HdmiDeviceResolver.formatDeviceName("HDMI_2", "Smart TV Pro"));
        assertNull(HdmiDeviceResolver.formatDeviceName("Input 1", "Smart TV Pro"));
        assertNull(HdmiDeviceResolver.formatDeviceName("Entrada HDMI 1", "Smart TV Pro"));
        assertNull(HdmiDeviceResolver.formatDeviceName("Playback 1", "Smart TV Pro"));
        assertNull(HdmiDeviceResolver.formatDeviceName("MStar Demo", "Smart TV Pro"));
        assertNull(HdmiDeviceResolver.formatDeviceName("Smart TV Pro", "Smart TV Pro"));
        assertNull(HdmiDeviceResolver.formatDeviceName("HW15", "Smart TV Pro"));
    }

    @Test
    public void mapVendorIdIdentifiesKnownVendors() {
        assertEquals("Nintendo", HdmiDeviceResolver.mapVendorId(0x0017AB, 4));
        assertEquals("PlayStation", HdmiDeviceResolver.mapVendorId(0x080046, 4));
        assertEquals("Sony", HdmiDeviceResolver.mapVendorId(0x080046, 0));
        assertEquals("Xbox", HdmiDeviceResolver.mapVendorId(0x000D3A, 4));
        assertEquals("Apple TV", HdmiDeviceResolver.mapVendorId(0x000393, 4));
        assertEquals("NVIDIA", HdmiDeviceResolver.mapVendorId(0x00044B, 4));
        assertEquals("Chromecast", HdmiDeviceResolver.mapVendorId(0x001A11, 4));
        assertNull(HdmiDeviceResolver.mapVendorId(0, 4));
        assertNull(HdmiDeviceResolver.mapVendorId(0xFFFFFF, 4));
        assertNull(HdmiDeviceResolver.mapVendorId(0x123456, 4));
    }

    @Test
    public void displayAndBadgeFormattingUsesGenericFallback() {
        assertEquals(HdmiDeviceResolver.GENERIC_HDMI_LABEL, HdmiDeviceResolver.formatDisplayName(null));
        assertEquals(HdmiDeviceResolver.GENERIC_HDMI_LABEL, HdmiDeviceResolver.formatDisplayName(""));
        assertEquals("Nintendo Switch", HdmiDeviceResolver.formatDisplayName("Nintendo Switch"));
        assertEquals("Fuente HDMI conectada \u00B7 HDMI 1", HdmiDeviceResolver.formatBadgeText(null, 1));
        assertEquals("PlayStation 5 \u00B7 HDMI 2", HdmiDeviceResolver.formatBadgeText("PlayStation 5", 2));
    }

    @Test
    public void selectActiveHdmiIdPrioritizesNewlyConnectedAndFallsBackCleanly() {
        String hw15 = "com.tcl.tvinput/.TvPassThroughService/HW15";
        String hw16 = "com.tcl.tvinput/.TvPassThroughService/HW16";

        // Initial connection
        assertEquals(hw15, HdmiDeviceResolver.selectActiveHdmiId(
                Collections.singletonList(hw15), Collections.emptySet(), null, null, null));

        // Second device plugged in while first is active -> new device wins
        Set<String> prev = new HashSet<>(Collections.singletonList(hw15));
        assertEquals(hw16, HdmiDeviceResolver.selectActiveHdmiId(
                Arrays.asList(hw15, hw16), prev, hw15, hw15, null));

        // Both already connected on refresh -> keep current active stable
        Set<String> bothPrev = new HashSet<>(Arrays.asList(hw15, hw16));
        assertEquals(hw16, HdmiDeviceResolver.selectActiveHdmiId(
                Arrays.asList(hw15, hw16), bothPrev, hw16, hw15, null));

        // Active disconnected while other remains -> fall back to remaining
        assertEquals(hw15, HdmiDeviceResolver.selectActiveHdmiId(
                Collections.singletonList(hw15), bothPrev, hw16, hw16, null));

        // All disconnected -> null
        assertNull(HdmiDeviceResolver.selectActiveHdmiId(
                Collections.emptyList(), bothPrev, hw15, hw15, null));
    }
}
