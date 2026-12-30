package com.example.similarproducts.product;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("product-api")
public record ProductApiProperties(URI baseUrl, Duration connectTimeout, Duration readTimeout, Cache cache) {

    public record Cache(Duration refreshAfter, Duration expireAfter, long maxSize) {
    }
}
