package com.example.demo.requests.api;

import java.util.List;

public interface RequestsApi {
    List<RequestSummaryDto> findVisibleRequests();
}
