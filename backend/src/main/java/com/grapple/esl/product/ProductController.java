package com.grapple.esl.product;

import com.grapple.esl.auth.UserAccount;
import java.io.IOException;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/stores/{storeId}/products")
public class ProductController {
    private final ProductService products;

    public ProductController(ProductService products) {
        this.products = products;
    }

    @PostMapping(value = "/import", consumes = "multipart/form-data")
    public ProductService.Submission upload(
            @AuthenticationPrincipal UserAccount user,
            @PathVariable String storeId,
            @RequestParam("file") MultipartFile file)
            throws IOException {
        return products.importFile(
                user, storeId, file.getOriginalFilename(), file.getBytes(), "csv");
    }

    public record ProductRequest(Map<String, String> fields) {}

    @PostMapping
    public ProductService.Submission create(
            @AuthenticationPrincipal UserAccount user,
            @PathVariable String storeId,
            @RequestBody ProductRequest request) {
        return products.publishProduct(user, storeId, null, request.fields());
    }

    @PutMapping("/{itemCode}")
    public ProductService.Submission update(
            @AuthenticationPrincipal UserAccount user,
            @PathVariable String storeId,
            @PathVariable String itemCode,
            @RequestBody ProductRequest request) {
        return products.publishProduct(user, storeId, itemCode, request.fields());
    }
}
