package com.example.demo.providers.api;

import java.util.List;

public record ProviderDto(String id, String name, String optId, List<String> supportedMeasures) {
}
