package com.example.demo.geography;

import org.springframework.core.io.ClassPathResource;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Local WGS84 boundary and great-circle distance. No geocoding or remote services. */
public final class CampaniaGeography {
    private static final List<List<double[]>> RINGS = loadBoundary();
    private CampaniaGeography() {}

    private static List<List<double[]>> loadBoundary() {
        try (var reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource("static/geo/campania.csv").getInputStream(), StandardCharsets.UTF_8))) {
            var rings = new ArrayList<List<double[]>>();
            List<double[]> ring = new ArrayList<>();
            for (String line; (line = reader.readLine()) != null;) {
                if (line.isBlank()) { if (!ring.isEmpty()) rings.add(ring); ring = new ArrayList<>(); }
                else { var xy = line.split(","); ring.add(new double[]{Double.parseDouble(xy[0]), Double.parseDouble(xy[1])}); }
            }
            if (!ring.isEmpty()) rings.add(ring);
            if (rings.isEmpty()) throw new IOException("Confine Campania vuoto");
            return List.copyOf(rings);
        } catch (IOException | NumberFormatException e) {
            throw new IllegalStateException("Impossibile caricare il confine locale della Campania", e);
        }
    }

    public static boolean contains(Double latitude, Double longitude) {
        if (latitude == null || longitude == null || !Double.isFinite(latitude) || !Double.isFinite(longitude)) return false;
        boolean inside = false;
        for (var ring : RINGS) {
            for (int i = 0, j = ring.size() - 1; i < ring.size(); j = i++) {
                double[] a = ring.get(i), b = ring.get(j);
                // Accept points on the boundary, within floating-point precision.
                double cross = (longitude-a[0])*(b[1]-a[1]) - (latitude-a[1])*(b[0]-a[0]);
                if (Math.abs(cross) < 1e-12 && longitude >= Math.min(a[0], b[0]) && longitude <= Math.max(a[0], b[0])
                        && latitude >= Math.min(a[1], b[1]) && latitude <= Math.max(a[1], b[1])) return true;
                if ((a[1] > latitude) != (b[1] > latitude)
                        && longitude < (b[0]-a[0])*(latitude-a[1])/(b[1]-a[1])+a[0]) inside = !inside;
            }
        }
        return inside;
    }

    public static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double a = Math.pow(Math.sin(Math.toRadians(lat2-lat1)/2), 2)
                + Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))
                * Math.pow(Math.sin(Math.toRadians(lon2-lon1)/2), 2);
        return 6371.0088 * 2 * Math.asin(Math.sqrt(Math.max(0, Math.min(1, a))));
    }
}
