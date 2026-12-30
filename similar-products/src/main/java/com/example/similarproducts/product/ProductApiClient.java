package com.example.similarproducts.product;

import java.net.http.HttpClient;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** HTTP client for the existing product APIs. */
@Component
class ProductApiClient {

    private static final Logger log = LoggerFactory.getLogger(ProductApiClient.class);
    private static final ParameterizedTypeReference<List<String>> ID_LIST = new ParameterizedTypeReference<>() {
    };

    private final RestClient restClient;

    ProductApiClient(ProductApiProperties properties) {
        var httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.connectTimeout())
                .build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(properties.readTimeout());
        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl().toString())
                .requestFactory(requestFactory)
                .build();
    }

    /** Returns empty on a 404. Other errors are thrown, because without the ids we cannot respond. */
    Optional<List<String>> findSimilarIds(String productId) {
        try {
            return Optional.ofNullable(restClient.get()
                    .uri("/product/{id}/similarids", productId)
                    .retrieve()
                    .body(ID_LIST));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            log.warn("Similar ids of product {} unavailable: {}", productId, e.getMessage());
            throw e;
        }
    }

    /** Returns empty on any error or timeout, so one failing product does not break the whole response. */
    Optional<ProductDetail> findDetail(String productId) {
        try {
            return Optional.ofNullable(restClient.get()
                    .uri("/product/{id}", productId)
                    .retrieve()
                    .body(ProductDetail.class));
        } catch (RestClientException e) {
            log.warn("Product {} left out: {}", productId, e.getMessage());
            return Optional.empty();
        }
    }
}
