package com.grapple.esl.product;

import com.grapple.esl.auth.AccessService;
import com.grapple.esl.auth.UserAccount;
import com.grapple.esl.common.PageResult;
import com.grapple.esl.store.Store;
import java.util.List;
import java.io.IOException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products")
public class CatalogueController {
    public record Metadata(long total, List<String> columns) {}

    private final ProductRepository products;
    private final AccessService access;
    private final CsvParser parser;

    public CatalogueController(ProductRepository products, AccessService access, CsvParser parser) {
        this.products = products;
        this.access = access;
        this.parser = parser;
    }

    @PostMapping(value = "/preview", consumes = "multipart/form-data")
    public CsvParser.Preview preview(
            @AuthenticationPrincipal UserAccount user, @RequestParam("file") MultipartFile file)
            throws IOException {
        access.requirePublisher(user);
        return parser.preview(file.getBytes());
    }

    private List<String> stores(UserAccount user, String store) {
        return "all".equals(store)
                ? access.stores(user).stream().map(Store::id).toList()
                : List.of(access.requireStore(user, store).id());
    }

    @GetMapping("/page")
    public PageResult<Product> page(
            @AuthenticationPrincipal UserAccount user,
            @RequestParam(defaultValue = "all") String store,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "false") boolean sortStore,
            @RequestParam(defaultValue = "true") boolean ascending,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return products.pageForStores(
                stores(user, store), search, sort, sortStore, ascending, page, size);
    }

    @GetMapping("/metadata")
    public Metadata metadata(
            @AuthenticationPrincipal UserAccount user,
            @RequestParam(defaultValue = "all") String store) {
        List<String> ids = stores(user, store);
        return new Metadata(products.countForStores(ids), products.columnsForStores(ids));
    }

    @GetMapping("/export")
    public List<Product> export(
            @AuthenticationPrincipal UserAccount user, @RequestParam String store) {
        return products.findForStores(stores(user, store));
    }
}
