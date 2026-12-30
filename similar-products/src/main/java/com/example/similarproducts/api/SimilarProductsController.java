package com.example.similarproducts.api;

import java.util.List;

import com.example.similarproducts.product.ProductDetail;
import com.example.similarproducts.product.SimilarProductsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SimilarProductsController {

    private final SimilarProductsService service;

    SimilarProductsController(SimilarProductsService service) {
        this.service = service;
    }

    @GetMapping("/product/{productId}/similar")
    List<ProductDetail> similarProducts(@PathVariable String productId) {
        return service.findSimilar(productId);
    }
}
