package com.ridefinder.common;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.Point;
import org.locationtech.jts.geom.PrecisionModel;

import java.util.ArrayList;
import java.util.List;

/** Geometry helpers. All geometries use WGS84 (SRID 4326) with x = longitude, y = latitude. */
public final class GeoUtils {
    public static final int SRID = 4326;
    public static final GeometryFactory FACTORY = new GeometryFactory(new PrecisionModel(), SRID);
    private static final double EARTH_RADIUS_M = 6_371_008.8;

    private GeoUtils() {}

    public static Point point(LatLng p) {
        return FACTORY.createPoint(new Coordinate(p.lng(), p.lat()));
    }

    public static LatLng latLng(Point p) {
        return new LatLng(p.getY(), p.getX());
    }

    public static LineString lineString(List<LatLng> points) {
        Coordinate[] coords = points.stream().map(p -> new Coordinate(p.lng(), p.lat())).toArray(Coordinate[]::new);
        return FACTORY.createLineString(coords);
    }

    public static List<LatLng> toLatLngs(LineString line) {
        List<LatLng> out = new ArrayList<>(line.getNumPoints());
        for (Coordinate c : line.getCoordinates()) out.add(new LatLng(c.y, c.x));
        return out;
    }

    /** Great-circle distance in metres. Used only for pre-filtering and fallbacks, never as the final match decision. */
    public static double haversineM(LatLng a, LatLng b) {
        double dLat = Math.toRadians(b.lat() - a.lat());
        double dLng = Math.toRadians(b.lng() - a.lng());
        double h = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(a.lat())) * Math.cos(Math.toRadians(b.lat())) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    /** Length of a polyline in metres. */
    public static double lengthM(List<LatLng> pts) {
        double d = 0;
        for (int i = 1; i < pts.size(); i++) d += haversineM(pts.get(i - 1), pts.get(i));
        return d;
    }

    /** Reduces a polyline to at most {@code max} points by even sampling, always keeping both ends. */
    public static List<LatLng> downsample(List<LatLng> pts, int max) {
        if (pts.size() <= max) return pts;
        List<LatLng> out = new ArrayList<>(max);
        double step = (pts.size() - 1) / (double) (max - 1);
        for (int i = 0; i < max - 1; i++) out.add(pts.get((int) Math.round(i * step)));
        out.add(pts.get(pts.size() - 1));
        return out;
    }
}
