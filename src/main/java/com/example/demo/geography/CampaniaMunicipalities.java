package com.example.demo.geography;

import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;
import java.text.Normalizer;
import java.util.*;

/** Municipal centres from the same local dataset used by the map. */
public final class CampaniaMunicipalities {
    public record Municipality(String name, String province, double latitude, double longitude) {}
    private static final List<Municipality> TOWNS = load();
    private CampaniaMunicipalities() {}

    private static List<Municipality> load() {
        try (var input = new ClassPathResource("static/geo/campania-comuni.json").getInputStream()) {
            var towns = new ArrayList<Municipality>();
            for (var town : JsonMapper.builder().build().readTree(input)) {
                towns.add(new Municipality(town.get("n").asText(), town.get("p").asText(),
                        town.get("lat").asDouble(), town.get("lon").asDouble()));
            }
            return List.copyOf(towns);
        } catch (Exception e) {
            throw new IllegalStateException("Impossibile caricare i comuni della Campania", e);
        }
    }

    private static String normalize(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ITALIAN).replace('’', '\'').replace('‘', '\'')
                .replaceAll("\\s+", " ").strip();
    }

    public static Optional<Municipality> resolve(String value) {
        if (value == null || value.isBlank()) return Optional.empty();
        String query = normalize(value);
        return TOWNS.stream().filter(town -> normalize(town.name()).equals(query)
                || normalize(town.name() + " (" + town.province() + ")").equals(query)).findFirst();
    }
}
