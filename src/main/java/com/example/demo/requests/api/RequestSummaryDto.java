package com.example.demo.requests.api;

import com.example.demo.requests.domain.RequestStatus;

public record RequestSummaryDto(
        Long id,
        String code,
        String optId,
        String measureCode,
        RequestStatus status,
        com.example.demo.requests.domain.RequestStage stage
) {
    public RequestSummaryDto(Long id, String code, String optId, String measureCode, RequestStatus status) {
        this(id,code,optId,measureCode,status,com.example.demo.requests.domain.RequestStage.valueOf(status.name()));
    }
}
