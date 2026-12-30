package com.eldercare.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 机构距离与参考位置计算（演示机构公开坐标）。
 * 定位权限被拒绝或未上报设备坐标时，统一回退到演示位置并显式标注，不伪造真实定位。
 */
public final class TenantDistanceService {
    public static final double DEMO_LAT = 30.2741;
    public static final double DEMO_LNG = 120.1551;
    public static final String DEMO_LOCATION_LABEL = "演示位置 · 定位权限未授予";
    public static final String DEVICE_LOCATION_LABEL = "设备定位";

    private TenantDistanceService() {}

    public record Location(double lat, double lng, String source, String note) {}

    public static Location resolve(Double lat, Double lng) {
        if (lat != null && lng != null && lat >= -90 && lat <= 90 && lng >= -180 && lng <= 180) {
            return new Location(lat, lng, "DEVICE", DEVICE_LOCATION_LABEL);
        }
        return new Location(DEMO_LAT, DEMO_LNG, "DEMO", DEMO_LOCATION_LABEL);
    }

    /** Haversine 球面距离，单位 km。 */
    public static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        final double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    public static Map<String, Object> locationInfo(Location loc) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("locationSource", loc.source());
        info.put("locationNote", loc.note());
        info.put("referenceLocation", Map.of(
                "lat", loc.lat(),
                "lng", loc.lng(),
                "demo", "DEMO".equals(loc.source()),
                "label", loc.note()));
        return info;
    }

    /** 为机构条目附加公开坐标与至参考位置的距离；无坐标时 distanceKm 为 null。 */
    public static Double attachDistance(Map<String, Object> item, Location loc) {
        Object latObj = item.get("latitude");
        Object lngObj = item.get("longitude");
        if (!(latObj instanceof Number lat) || !(lngObj instanceof Number lng)) {
            item.put("distanceKm", null);
            return null;
        }
        double km = Math.round(distanceKm(loc.lat(), loc.lng(), lat.doubleValue(), lng.doubleValue()) * 10.0) / 10.0;
        item.put("distanceKm", km);
        return km;
    }
}
