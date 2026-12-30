package com.example.similarproducts;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.client.RestTestClient;

/** Starts the whole application and tests it against simulated product APIs. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "product-api.read-timeout=1s",
        "product-api.cache.refresh-after=1s"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD) // new context per test, so the cache starts empty
class SimilarProductsIntegrationTest {

    private static final ProductApiStub productApi = new ProductApiStub();

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void productApiUrl(DynamicPropertyRegistry registry) {
        registry.add("product-api.base-url", productApi::url);
    }

    @BeforeEach
    void resetProductApi() {
        productApi.reset();
    }

    @AfterAll
    static void stopProductApi() {
        productApi.stop();
    }

    @Test
    void returnsDetailsOrderedBySimilarity() {
        productApi.similarIds("1", "[3,2]");
        productApi.product("2");
        productApi.slowProduct("3", 200); // responds last, but must be returned first

        getSimilar("1").expectStatus().isOk().expectBody().json("""
                [{"id":"3","name":"Product 3","price":9.99,"availability":true},
                 {"id":"2","name":"Product 2","price":9.99,"availability":true}]
                """, JsonCompareMode.STRICT);
    }

    @Test
    void returnsEmptyListWhenThereAreNoSimilarProducts() {
        productApi.similarIds("1", "[]");

        getSimilar("1").expectStatus().isOk().expectBody().json("[]", JsonCompareMode.STRICT);
    }

    @Test
    void leavesOutMissingFailingAndSlowProducts() {
        productApi.similarIds("1", "[2,3,4,5]");
        productApi.productFailure("2", 404);
        productApi.productFailure("3", 500);
        productApi.slowProduct("4", 3000);
        productApi.product("5");

        getSimilar("1").expectStatus().isOk().expectBody()
                .jsonPath("$.length()").isEqualTo(1)
                .jsonPath("$[0].id").isEqualTo("5");
    }

    @Test
    void returnsNotFoundWhenTheProductDoesNotExist() {
        getSimilar("unknown").expectStatus().isNotFound();
    }

    @Test
    void returnsBadGatewayWhenSimilarIdsFail() {
        productApi.similarIdsFailure("1");

        getSimilar("1").expectStatus().isEqualTo(502);
    }

    @Test
    void requestsDetailsInParallel() {
        productApi.similarIds("1", "[2,3,4,5]");
        for (String id : new String[] {"2", "3", "4", "5"}) {
            productApi.slowProduct(id, 500);
        }

        Instant start = Instant.now();
        getSimilar("1").expectStatus().isOk().expectBody().jsonPath("$.length()").isEqualTo(4);

        assertThat(elapsedSince(start)).isLessThan(Duration.ofMillis(1500));
    }

    @Test
    void reusesRecentResultsIncludingFailures() {
        productApi.similarIds("1", "[2,3]");
        productApi.product("2");
        productApi.productFailure("3", 500);

        getSimilar("1").expectStatus().isOk();
        getSimilar("1").expectStatus().isOk();

        assertThat(productApi.calls("/product/1/similarids")).isEqualTo(1);
        assertThat(productApi.calls("/product/2")).isEqualTo(1);
        assertThat(productApi.calls("/product/3")).isEqualTo(1);
    }

    @Test
    void refreshesInTheBackgroundWithoutDelayingRequests() throws InterruptedException {
        productApi.similarIds("1", "[2]");
        productApi.product("2");
        getSimilar("1").expectStatus().isOk();
        productApi.slowProduct("2", 800);
        Thread.sleep(1100); // wait longer than refresh-after

        Instant start = Instant.now();
        getSimilar("1").expectStatus().isOk().expectBody().jsonPath("$[0].id").isEqualTo("2");

        assertThat(elapsedSince(start)).isLessThan(Duration.ofMillis(500));
        Thread.sleep(200);
        assertThat(productApi.calls("/product/2")).isEqualTo(2);
    }

    private RestTestClient.ResponseSpec getSimilar(String productId) {
        return RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build()
                .get().uri("/product/{id}/similar", productId).exchange();
    }

    private static Duration elapsedSince(Instant start) {
        return Duration.between(start, Instant.now());
    }
}
