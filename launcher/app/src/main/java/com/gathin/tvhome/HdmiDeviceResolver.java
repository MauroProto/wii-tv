package com.gathin.tvhome;

import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolves connected HDMI source device names, port numbers, and active source selection.
 * Uses Android TV's TvInputManager (CEC child inputs, HdmiDeviceInfo, custom/system labels, extras),
 * HdmiControlManager (via reflection), AudioManager HDMI input devices, and safe read-only sysfs nodes.
 */
final class HdmiDeviceResolver {

    private static final String TAG = "HdmiDeviceResolver";
    static final String GENERIC_HDMI_LABEL = "Fuente HDMI conectada";

    private static final int TYPE_HDMI_EARC = 29;
    private static final Pattern PORT_PATTERN = Pattern.compile("(?i)HDMI[_-]?(\\d+)");
    private static final Pattern HW_PORT_PATTERN = Pattern.compile("HW(\\d+)");
    private static final Pattern TRAILING_HDMI_PATTERN = Pattern.compile("\\s*[-·|:]\\s*HDMI\\s*\\d*\\s*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LEADING_HDMI_PATTERN = Pattern.compile("^HDMI\\s*\\d*\\s*[-·|:]\\s*", Pattern.CASE_INSENSITIVE);
    private static final Pattern PAREN_HDMI_PATTERN = Pattern.compile("^HDMI\\s*\\d*\\s*\\((.+)\\)$", Pattern.CASE_INSENSITIVE);

    private static final String[] BUNDLE_NAME_KEYS = {
            "display_name", "device_name", "osd_name", "product_name", "spd_product", "spd_vendor", "label"
    };

    private static final String[] SYSFS_DEVICE_PATHS = {
            "/sys/class/hdmi/hdmi/device_name",
            "/sys/devices/virtual/hdmi/hdmi/spd_info"
    };

    private HdmiDeviceResolver() {}

    /** Parses the physical HDMI port number (1..4) from a TvInputInfo ID. */
    static int parsePortNumber(String inputId) {
        if (inputId == null) return 1;
        if (inputId.contains("HW16")) return 2;
        if (inputId.contains("HW17")) return 3;
        if (inputId.contains("HW18")) return 4;
        if (inputId.contains("HW15")) return 1;
        Matcher m = PORT_PATTERN.matcher(inputId);
        if (m.find()) {
            try {
                int p = Integer.parseInt(m.group(1));
                if (p > 0) return p;
            } catch (Throwable ignored) {}
        }
        Matcher hw = HW_PORT_PATTERN.matcher(inputId);
        if (hw.find()) {
            try {
                int hwNum = Integer.parseInt(hw.group(1));
                if (hwNum >= 15 && hwNum <= 18) return hwNum - 14;
            } catch (Throwable ignored) {}
        }
        return 1;
    }

    /**
     * Chooses which connected HDMI input should be active on the launcher tile.
     * Prioritizes newly connected inputs so plugging a device auto-selects it.
     */
    static String selectActiveHdmiId(
            List<String> connectedIds,
            Set<String> previousConnectedIds,
            String currentActiveId,
            String latestInputProp,
            String preferredNewlyConnectedId) {
        if (connectedIds == null || connectedIds.isEmpty()) return null;

        if (preferredNewlyConnectedId != null && connectedIds.contains(preferredNewlyConnectedId)) {
            return preferredNewlyConnectedId;
        }

        for (String id : connectedIds) {
            if (previousConnectedIds == null || !previousConnectedIds.contains(id)) {
                return id;
            }
        }

        if (currentActiveId != null && connectedIds.contains(currentActiveId)) {
            return currentActiveId;
        }

        if (latestInputProp != null && connectedIds.contains(latestInputProp)) {
            return latestInputProp;
        }

        return connectedIds.get(0);
    }

    /** Formats a raw device/label string, rejecting generic port/sink names. */
    static String formatDeviceName(String raw, String tvModel) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty()) return null;

        Matcher paren = PAREN_HDMI_PATTERN.matcher(s);
        if (paren.matches()) {
            s = paren.group(1).trim();
        } else {
            s = TRAILING_HDMI_PATTERN.matcher(s).replaceAll("").trim();
            s = LEADING_HDMI_PATTERN.matcher(s).replaceAll("").trim();
        }
        if (s.isEmpty()) return null;

        if (isGenericOrSinkName(s, tvModel)) {
            return null;
        }

        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.equals("nintendoswitch") || lower.equals("nintendo switch")) {
            return "Nintendo Switch";
        }
        if (lower.equals("playstation5") || lower.equals("playstation 5") || lower.equals("ps5")) {
            return "PlayStation 5";
        }
        if (lower.equals("playstation4") || lower.equals("playstation 4") || lower.equals("ps4")) {
            return "PlayStation 4";
        }
        if (lower.equals("playstation3") || lower.equals("playstation 3") || lower.equals("ps3")) {
            return "PlayStation 3";
        }
        if (lower.equals("xboxseriesx") || lower.equals("xbox series x")) {
            return "Xbox Series X";
        }
        if (lower.equals("xboxseriess") || lower.equals("xbox series s")) {
            return "Xbox Series S";
        }
        if (lower.equals("xboxone") || lower.equals("xbox one")) {
            return "Xbox One";
        }
        if (lower.equals("appletv") || lower.equals("apple tv")) {
            return "Apple TV";
        }
        if (lower.equals("firetv") || lower.equals("firestick") || lower.equals("fire tv stick") || lower.equals("fire tv")) {
            return "Fire TV";
        }
        if (lower.equals("chromecast")) {
            return "Chromecast";
        }
        if (lower.contains("shield")) {
            return "NVIDIA Shield";
        }
        if (lower.equals("pc")
                || lower.contains("nvidia")
                || lower.contains("geforce")
                || lower.contains("amd radeon")
                || lower.contains("radeon")
                || lower.contains("intel(r)")
                || lower.contains("windows")
                || lower.contains("linux")
                || lower.contains("desktop")) {
            return "PC";
        }

        if (s.matches("[A-Z][a-z]+[A-Z][a-z]+.*")) {
            s = s.replaceAll("(?<=[a-z])(?=[A-Z])", " ");
        }
        return s;
    }

    private static boolean isGenericOrSinkName(String s, String tvModel) {
        if (tvModel != null && !tvModel.trim().isEmpty() && s.equalsIgnoreCase(tvModel.trim())) {
            return true;
        }
        String lower = s.toLowerCase(Locale.ROOT);
        if (lower.equals("unknown") || lower.equals("none") || lower.equals("null") || lower.equals("tv")) {
            return true;
        }
        if (lower.equals("audio system") || lower.equals("mstar demo")) {
            return true;
        }
        if (s.matches("(?i)HDMI([_\\-\\s]*\\d+)?")) return true;
        if (s.matches("(?i)Input\\s*\\d*")) return true;
        if (s.matches("(?i)Entrada(\\s+HDMI)?(\\s*\\d+)?")) return true;
        if (s.matches("(?i)Source\\s*\\d*")) return true;
        if (s.matches("(?i)HW\\d+")) return true;
        if (s.matches("(?i)(Playback|Player|Recorder|Tuner)\\s*\\d*")) return true;
        return false;
    }

    /** Maps known HDMI-CEC IEEE OUI vendor IDs to a human-readable device/brand name. */
    static String mapVendorId(int vendorId, int deviceType) {
        if (vendorId <= 0 || vendorId == 0xFFFFFF) return null;
        switch (vendorId) {
            case 0x0009BF:
            case 0x0017AB:
            case 0x001F32:
            case 0x0024F3:
            case 0x98B6E9:
                return "Nintendo";
            case 0x080046:
            case 0x0013A9:
            case 0x000039:
            case 0x001D0D:
                return (deviceType == 4) ? "PlayStation" : "Sony";
            case 0x000D3A:
            case 0x0050F2:
            case 0x001DD8:
                return (deviceType == 4) ? "Xbox" : "Microsoft";
            case 0x000393:
            case 0x0005CD:
            case 0x0010FA:
                return "Apple TV";
            case 0x00044B:
                return "NVIDIA";
            case 0x001A11:
            case 0xF4F5E8:
                return "Chromecast";
            default:
                return null;
        }
    }

    static String formatDisplayName(String resolvedName) {
        return (resolvedName != null && !resolvedName.isEmpty()) ? resolvedName : GENERIC_HDMI_LABEL;
    }

    static String formatBadgeText(String resolvedName, int portNumber) {
        return formatDisplayName(resolvedName) + " \u00B7 HDMI " + portNumber;
    }

    /**
     * Resolves the real device name for the active HDMI input using all available Android TV APIs.
     * Returns null if no real identification is available (never guesses or uses stale caches).
     */
    static String resolveConnectedDeviceName(
            Context context,
            TvInputManager tim,
            String activeHdmiId,
            int portNumber,
            List<TvInputInfo> allInputs) {
        if (context == null || activeHdmiId == null) return null;
        String tvModel = Build.MODEL;

        List<TvInputInfo> inputs = allInputs;
        if (inputs == null && tim != null) {
            try {
                inputs = tim.getTvInputList();
            } catch (Throwable ignored) {}
        }

        // Layer 1: Child CEC TvInputInfo attached to this HDMI port
        if (inputs != null) {
            for (TvInputInfo child : inputs) {
                if (child == null || !activeHdmiId.equals(child.getParentId())) continue;
                String name = extractFromTvInputInfo(context, child, tvModel, true);
                if (name != null) {
                    Log.i(TAG, "Resolved port " + portNumber + " from CEC child TvInputInfo: " + name);
                    return name;
                }
            }
        }

        // Layer 2: Parent TvInputInfo itself (custom label, HdmiDeviceInfo, system label, extras)
        if (tim != null) {
            try {
                TvInputInfo parent = tim.getTvInputInfo(activeHdmiId);
                if (parent != null) {
                    String name = extractFromTvInputInfo(context, parent, tvModel, false);
                    if (name != null) {
                        Log.i(TAG, "Resolved port " + portNumber + " from parent TvInputInfo: " + name);
                        return name;
                    }
                }
            } catch (Throwable ignored) {}
        }

        // Layer 3: HdmiControlManager reflection (connected devices / TvClient device list)
        String cecName = resolveFromHdmiControlManager(context, portNumber, tvModel);
        if (cecName != null) {
            Log.i(TAG, "Resolved port " + portNumber + " from HdmiControlManager: " + cecName);
            return cecName;
        }

        // Layer 4: AudioManager HDMI input devices (when an audio device exposes product name)
        String audioName = resolveFromAudioManager(context, tvModel);
        if (audioName != null) {
            Log.i(TAG, "Resolved port " + portNumber + " from AudioManager: " + audioName);
            return audioName;
        }

        // Layer 5: Best-effort read-only sysfs nodes
        String sysfsName = resolveFromSysfs(tvModel);
        if (sysfsName != null) {
            Log.i(TAG, "Resolved port " + portNumber + " from sysfs: " + sysfsName);
            return sysfsName;
        }

        Log.i(TAG, "No verifiable HDMI device name for port " + portNumber + "; using generic label");
        return null;
    }

    private static String extractFromTvInputInfo(Context context, TvInputInfo info, String tvModel, boolean customFirst) {
        if (info == null) return null;
        if (customFirst) {
            String custom = safeCharSeq(info.loadCustomLabel(context));
            String fmt = formatDeviceName(custom, tvModel);
            if (fmt != null) return fmt;

            String cec = extractFromHdmiDeviceInfo(info, tvModel);
            if (cec != null) return cec;
        } else {
            String cec = extractFromHdmiDeviceInfo(info, tvModel);
            if (cec != null) return cec;

            String custom = safeCharSeq(info.loadCustomLabel(context));
            String fmt = formatDeviceName(custom, tvModel);
            if (fmt != null) return fmt;
        }

        String sysLabel = safeCharSeq(info.loadLabel(context));
        String fmtLabel = formatDeviceName(sysLabel, tvModel);
        if (fmtLabel != null) return fmtLabel;

        return extractFromBundle(info.getExtras(), tvModel);
    }

    private static String safeCharSeq(CharSequence cs) {
        return cs == null ? null : cs.toString();
    }

    private static String extractFromHdmiDeviceInfo(TvInputInfo info, String tvModel) {
        try {
            Method m = info.getClass().getMethod("getHdmiDeviceInfo");
            Object dev = m.invoke(info);
            return extractFromCecDeviceObject(dev, tvModel);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String extractFromBundle(Bundle extras, String tvModel) {
        if (extras == null || extras.isEmpty()) return null;
        for (String key : BUNDLE_NAME_KEYS) {
            try {
                Object val = extras.get(key);
                if (val instanceof CharSequence) {
                    String fmt = formatDeviceName(val.toString(), tvModel);
                    if (fmt != null) return fmt;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static String resolveFromHdmiControlManager(Context context, int targetPort, String tvModel) {
        try {
            Object hdmi = context.getSystemService("hdmi_control");
            if (hdmi == null) return null;

            // API 31+ HdmiControlManager.getConnectedDevices()
            try {
                Method mConn = hdmi.getClass().getMethod("getConnectedDevices");
                Object res = mConn.invoke(hdmi);
                if (res instanceof List<?>) {
                    String found = findMatchingCecDevice((List<?>) res, targetPort, tvModel);
                    if (found != null) return found;
                }
            } catch (Throwable ignored) {}

            // HdmiTvClient.getDeviceList()
            Object client = null;
            try {
                Method getTvClient = hdmi.getClass().getMethod("getTvClient");
                client = getTvClient.invoke(hdmi);
            } catch (Throwable t) {
                try {
                    Method getClient = hdmi.getClass().getMethod("getClient", int.class);
                    client = getClient.invoke(hdmi, 0);
                } catch (Throwable ignored) {}
            }
            if (client != null) {
                Method mList = client.getClass().getMethod("getDeviceList");
                Object res = mList.invoke(client);
                if (res instanceof List<?>) {
                    return findMatchingCecDevice((List<?>) res, targetPort, tvModel);
                }
            }
        } catch (Throwable t) {
            Log.d(TAG, "HdmiControlManager query unavailable: " + t.getClass().getSimpleName());
        }
        return null;
    }

    private static String findMatchingCecDevice(List<?> list, int targetPort, String tvModel) {
        if (list == null) return null;
        for (Object dev : list) {
            if (dev == null) continue;
            if (!matchesPort(dev, targetPort)) continue;
            String name = extractFromCecDeviceObject(dev, tvModel);
            if (name != null) return name;
        }
        return null;
    }

    private static boolean matchesPort(Object dev, int targetPort) {
        if (targetPort <= 0) return true;
        try {
            Method mPort = dev.getClass().getMethod("getPortId");
            Object val = mPort.invoke(dev);
            if (val instanceof Integer && (Integer) val == targetPort) return true;
        } catch (Throwable ignored) {}
        try {
            Method mPhys = dev.getClass().getMethod("getPhysicalAddress");
            Object val = mPhys.invoke(dev);
            if (val instanceof Integer) {
                int phys = (Integer) val;
                int rootPort = (phys >> 12) & 0xF;
                if (rootPort == targetPort) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isCecOrMhlDevice(Object dev) {
        boolean hasTypeMethod = false;
        try {
            Method mCec = dev.getClass().getMethod("isCecDevice");
            hasTypeMethod = true;
            Object res = mCec.invoke(dev);
            if (Boolean.TRUE.equals(res)) return true;
        } catch (Throwable ignored) {}
        try {
            Method mMhl = dev.getClass().getMethod("isMhlDevice");
            hasTypeMethod = true;
            Object res = mMhl.invoke(dev);
            if (Boolean.TRUE.equals(res)) return true;
        } catch (Throwable ignored) {}
        return !hasTypeMethod;
    }

    private static String extractFromCecDeviceObject(Object dev, String tvModel) {
        if (dev == null || !isCecOrMhlDevice(dev)) return null;
        try {
            Method mName = dev.getClass().getMethod("getDisplayName");
            Object val = mName.invoke(dev);
            if (val instanceof String) {
                String fmt = formatDeviceName((String) val, tvModel);
                if (fmt != null) return fmt;
            }
        } catch (Throwable ignored) {}

        int vendorId = -1;
        int deviceType = -1;
        try {
            Method mVendor = dev.getClass().getMethod("getVendorId");
            Object v = mVendor.invoke(dev);
            if (v instanceof Integer) vendorId = (Integer) v;
        } catch (Throwable ignored) {}
        try {
            Method mType = dev.getClass().getMethod("getDeviceType");
            Object t = mType.invoke(dev);
            if (t instanceof Integer) deviceType = (Integer) t;
        } catch (Throwable ignored) {}

        return mapVendorId(vendorId, deviceType);
    }

    private static String resolveFromAudioManager(Context context, String tvModel) {
        try {
            AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return null;
            AudioDeviceInfo[] devices = am.getDevices(AudioManager.GET_DEVICES_INPUTS);
            if (devices == null) return null;
            for (AudioDeviceInfo dev : devices) {
                if (dev == null) continue;
                int type = dev.getType();
                if (type == AudioDeviceInfo.TYPE_HDMI
                        || type == AudioDeviceInfo.TYPE_HDMI_ARC
                        || type == TYPE_HDMI_EARC) {
                    CharSequence pn = dev.getProductName();
                    if (pn != null) {
                        String fmt = formatDeviceName(pn.toString(), tvModel);
                        if (fmt != null) return fmt;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static String resolveFromSysfs(String tvModel) {
        for (String path : SYSFS_DEVICE_PATHS) {
            File f = new File(path);
            if (!f.isFile() || !f.canRead()) continue;
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
                String line = br.readLine();
                if (line != null) {
                    String fmt = formatDeviceName(line, tvModel);
                    if (fmt != null) return fmt;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }
}
