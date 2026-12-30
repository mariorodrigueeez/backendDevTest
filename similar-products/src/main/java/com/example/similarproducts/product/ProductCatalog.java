package com.example.similarproducts.product;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import com.github.benmanes.caffeine.cache.AsyncLoadingCache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.stereotype.Component;

/**
 * In-memory cache for the product APIs.
 * Simultaneous requests for the same id share one HTTP call.
 */
@Component
class ProductCatalog {

    private final AsyncLoadingCache<String, Optional<List<String>>> similarIds;
    private final AsyncLoadingCache<String, Optional<ProductDetail>> details;

    ProductCatalog(ProductApiClient client, ProductApiProperties properties) {
        this.similarIds = buildCache(client::findSimilarIds, properties.cache());
        this.details = buildCache(client::findDetail, properties.cache());
    }

    CompletableFuture<Optional<List<String>>> similarIds(String productId) {
        return similarIds.get(productId);
    }

    CompletableFuture<Optional<ProductDetail>> detail(String productId) {
        return details.get(productId);
    }

    private static <T> AsyncLoadingCache<String, T> buildCache(
            Function<String, T> loader, ProductApiProperties.Cache settings) {
        return Caffeine.newBuilder()
                .executor(Thread::startVirtualThread)
                .maximumSize(settings.maxSize())
                // Reloads in the background: the caller gets the cached value without waiting
                .refreshAfterWrite(settings.refreshAfter())
                .expireAfterWrite(settings.expireAfter())
                .buildAsync(loader::apply);
    }
}
