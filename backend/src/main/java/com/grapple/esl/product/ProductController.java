package com.grapple.esl.product;

import com.grapple.esl.auth.AccessService;
import java.io.IOException;
import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/stores/{storeId}/products")
public class ProductController {
    private final ProductService products;
    private final AccessService access;
    public ProductController(ProductService products,AccessService access) { this.products=products;this.access=access; }
    @PostMapping(value="/import",consumes="multipart/form-data")
    public ProductService.Submission upload(@AuthenticationPrincipal Jwt jwt,@PathVariable String storeId,
        @RequestParam("file") MultipartFile file,@RequestParam(defaultValue="accepted") String outcome) throws IOException {
        return products.importFile(access.user(jwt),storeId,file.getOriginalFilename(),file.getBytes(),"csv",outcome);
    }
    public record ProductRequest(Map<String,String> fields,String outcome) {}
    @PostMapping public ProductService.Submission create(@AuthenticationPrincipal Jwt jwt,@PathVariable String storeId,@RequestBody ProductRequest request) {
        return products.publishProduct(access.user(jwt),storeId,null,request.fields(),request.outcome());
    }
    @PutMapping("/{itemCode}") public ProductService.Submission update(@AuthenticationPrincipal Jwt jwt,@PathVariable String storeId,@PathVariable String itemCode,@RequestBody ProductRequest request) {
        return products.publishProduct(access.user(jwt),storeId,itemCode,request.fields(),request.outcome());
    }
}
