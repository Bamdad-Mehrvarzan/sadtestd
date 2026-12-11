package com.example.demo.chat;

import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.core.io.ClassPathResource;
import java.net.http.HttpClient;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class GroqChatService {
    private final String key, model, instructions;
    private final RestClient client;
    public GroqChatService(@Value("${picus.chat.api-key:}") String key,
                           @Value("${picus.chat.model:llama-3.3-70b-versatile}") String model) throws java.io.IOException {
        this.key=key.trim(); this.model=model;
        instructions=new ClassPathResource("chat/picus-info.txt").getContentAsString(StandardCharsets.UTF_8);
        var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        factory.setReadTimeout(Duration.ofSeconds(25));
        client=RestClient.builder().requestFactory(factory).baseUrl("https://api.groq.com/openai/v1").build();
    }
    public boolean configured() { return !key.isBlank(); }
    public String answer(List<Map<String,String>> history, String question) {
        var messages=new ArrayList<Map<String,String>>();
        messages.add(Map.of("role","system","content",instructions));
        messages.addAll(history); messages.add(Map.of("role","user","content",question));
        var result=client.post().uri("/chat/completions").header("Authorization","Bearer "+key)
            .body(Map.of("model",model,"temperature",0.2,"max_tokens",450,"messages",messages))
            .retrieve().body(Map.class);
        if(result==null || !(result.get("choices") instanceof List<?> choices) || choices.isEmpty()
            || !(choices.getFirst() instanceof Map<?,?> choice) || !(choice.get("message") instanceof Map<?,?> message)
            || !(message.get("content") instanceof String content) || content.isBlank()) throw new IllegalStateException("Empty answer");
        return content.length()>5000 ? content.substring(0,5000) : content;
    }
}
