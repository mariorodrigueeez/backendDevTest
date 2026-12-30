package com.example.similarproducts.product;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.springframework.stereotype.Service;

@Service
public class SimilarProductsService {

    private final ProductCatalog catalog;

    SimilarProductsService(ProductCatalog catalog) {
        this.catalog = catalog;
    }

    /** Returns the details of the similar products, ordered by similarity. Unavailable products are left out. */
    public List<ProductDetail> findSimilar(String productId) {
        List<String> similarIds = await(catalog.similarIds(productId))
                .orElseThrow(() -> new ProductNotFoundException(productId));

        // Start all the calls in parallel, then wait for the results in order
        List<CompletableFuture<Optional<ProductDetail>>> lookups = similarIds.stream()
                .distinct()
                .map(catalog::detail)
                .toList();

        return lookups.stream()
                .map(SimilarProductsService::await)
                .flatMap(Optional::stream)
                .toList();
    }

    private static <T> T await(CompletableFuture<T> future) {
        try {
            return future.join();
        } catch (CompletionException e) {
            throw e.getCause() instanceof RuntimeException cause ? cause : e;
        }
    }
}
