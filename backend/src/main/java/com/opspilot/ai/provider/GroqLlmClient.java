package com.opspilot.ai.provider;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.opspilot.ai.LlmClient;
import com.opspilot.ai.config.AiProperties;
import com.opspilot.ai.dto.AccountAiAnalysis;
import com.opspilot.ai.exception.AiConfigurationException;
import com.opspilot.ai.exception.AiProviderResponseException;
import com.opspilot.ai.exception.AiProviderUnavailableException;
import com.opspilot.ai.model.AccountAnalysisContext;
import com.opspilot.ai.prompt.AccountAnalysisPromptBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;

@Component
public class GroqLlmClient implements LlmClient {

    private final RestClient restClient;
    private final AiProperties properties;
    private final AccountAnalysisPromptBuilder promptBuilder;
    private final ObjectMapper objectMapper;

    public GroqLlmClient(
            @Qualifier("aiRestClient") RestClient restClient,
            AiProperties properties,
            AccountAnalysisPromptBuilder promptBuilder,
            ObjectMapper objectMapper
    ) {
        this.restClient = restClient;
        this.properties = properties;
        this.promptBuilder = promptBuilder;
        this.objectMapper = objectMapper;
    }

    @Override
    public AccountAiAnalysis analyze(AccountAnalysisContext context) {
        if (!properties.isConfigured()) {
            throw new AiConfigurationException();
        }

        ChatCompletionRequest request = new ChatCompletionRequest(
                properties.model(),
                properties.maxTokens(),
                List.of(new ChatMessage("user", promptBuilder.build(context))),
                new ResponseFormat("json_object"),
                false
        );

        try {
            String responseBody = restClient.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                    .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                    .body(request)
                    .retrieve()
                    .body(String.class);

            return parseResponse(responseBody);
        } catch (ResourceAccessException exception) {
            throw new AiProviderUnavailableException();
        } catch (RestClientResponseException exception) {
            if (exception.getStatusCode().is5xxServerError()
                    || exception.getStatusCode().value() == 429) {
                throw new AiProviderUnavailableException();
            }
            throw new AiProviderResponseException();
        } catch (RestClientException exception) {
            throw new AiProviderUnavailableException();
        }
    }

    private AccountAiAnalysis parseResponse(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            throw new AiProviderResponseException();
        }

        try {
            JsonNode response = objectMapper.readTree(responseBody);
            JsonNode content = response.path("choices").path(0).path("message").path("content");
            if (!content.isTextual() || content.asText().isBlank()) {
                throw new AiProviderResponseException();
            }

            return objectMapper.readerFor(AccountAiAnalysis.class)
                    .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(content.asText());
        } catch (JsonProcessingException | IllegalArgumentException exception) {
            throw new AiProviderResponseException();
        }
    }

    private record ChatCompletionRequest(
            String model,
            @JsonProperty("max_completion_tokens") int maxCompletionTokens,
            List<ChatMessage> messages,
            @JsonProperty("response_format") ResponseFormat responseFormat,
            @JsonProperty("include_reasoning") boolean includeReasoning
    ) {
    }

    private record ChatMessage(String role, String content) {
    }

    private record ResponseFormat(String type) {
    }
}
