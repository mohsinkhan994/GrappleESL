import { useLanguage } from "@/shared/i18n/LanguageProvider";
import { useEffect, useRef, useState } from "react";
import {
  Table,
  TableHeader,
  TableBody,
  TableRow,
  TableHead,
  TableCell,
} from "@/components/ui/table";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import {
  Upload,
  Package,
  Download,
  Search,
  Pencil,
  Plus,
  ArrowDown,
  ArrowUp,
  ArrowUpDown,
} from "lucide-react";
import { api } from "@/shared/api";
import { Pagination, pageSize } from "@/components/Pagination";
import type { Product, Snapshot, PageResult, CatalogueMetadata } from "@/shared/types";
import {
  catalogueColumns,
  spreadsheetCsv,
  getField,
  itemCodeColumn,
  templateColumns,
} from "@/shared/csv";
import { download } from "@/shared/format";

type Props = {
  canPublish: boolean;
  data: Snapshot;
  revision: number;
  setTargetStore: (value: string) => void;
  navigate: (view: string) => void;
  setEdit: (product: Product) => void;
};
export function ProductCatalogue({
  canPublish,
  data,
  revision,
  setTargetStore,
  navigate,
  setEdit,
}: Props) {
  const { t } = useLanguage();
  const [sort, setSort] = useState<{ field: string | null; ascending: boolean } | null>(null);
  const [storeFilter, setStoreFilter] = useState("all"),
    [search, setSearch] = useState(""),
    [page, setPage] = useState(0);
  const [metadata, setMetadata] = useState<CatalogueMetadata | null>(null),
    [result, setResult] = useState<PageResult<Product> | null>(null);
  const [loading, setLoading] = useState(true),
    [error, setError] = useState(""),
    [exporting, setExporting] = useState(false),
    [metadataError, setMetadataError] = useState("");
  const mounted = useRef(true);
  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
    };
  }, []);
  const headers = metadata?.columns ?? [];
  const chosen =
    storeFilter === "all" ? (data.stores.length === 1 ? data.stores[0].id : "") : storeFilter;
  const activeSort = sort;
  useEffect(() => {
    const controller = new AbortController();
    api<CatalogueMetadata>(
      `/api/products/metadata?${new URLSearchParams({ store: storeFilter })}`,
      { signal: controller.signal },
    )
      .then((value) => {
        if (!controller.signal.aborted) {
          setMetadata(value);
          setMetadataError("");
        }
      })
      .catch((error) => {
        if (!controller.signal.aborted)
          setMetadataError(
            error instanceof Error ? error.message : "Unable to load catalogue columns.",
          );
      });
    return () => controller.abort();
  }, [storeFilter, revision]);
  useEffect(() => {
    const controller = new AbortController();
    const params = new URLSearchParams({
      store: storeFilter,
      search,
      page: String(page),
      size: String(pageSize),
    });
    if (sort) {
      params.set("ascending", String(sort.ascending));
      if (sort.field === null) params.set("sortStore", "true");
      else params.set("sort", sort.field);
    }
    setLoading(true);
    setError("");
    const timer = window.setTimeout(() => {
      api<PageResult<Product>>(`/api/products/page?${params}`, { signal: controller.signal })
        .then((value) => {
          if (controller.signal.aborted) return;
          if (page > 0 && !value.items.length && page * pageSize >= value.total) {
            setPage(Math.max(0, Math.ceil(value.total / pageSize) - 1));
            return;
          }
          setResult(value);
        })
        .catch((error) => {
          if (!controller.signal.aborted)
            setError(error instanceof Error ? error.message : "Unable to load products.");
        })
        .finally(() => {
          if (!controller.signal.aborted) setLoading(false);
        });
    }, 150);
    return () => {
      controller.abort();
      window.clearTimeout(timer);
    };
  }, [storeFilter, search, page, sort, revision]);
  function sortBy(field: string | null) {
    setPage(0);
    setSort((previous) => ({
      field,
      ascending: previous?.field === field ? !previous.ascending : true,
    }));
  }
  function sortHeader(field: string | null, label: string) {
    const isActive = activeSort !== null && activeSort.field === field;
    const Icon = isActive ? (activeSort.ascending ? ArrowUp : ArrowDown) : ArrowUpDown;
    return (
      <TableHead
        key={label}
        aria-sort={isActive ? (activeSort.ascending ? "ascending" : "descending") : "none"}
      >
        <Button variant="ghost" className="sort-button" onClick={() => sortBy(field)}>
          {t(label)}
          <Icon size={13} />
        </Button>
      </TableHead>
    );
  }
  function editor(product?: Product) {
    const store = product?.store ?? chosen;
    if (!store) return;
    setError("");
    setEdit({
      store,
      code: product?.code ?? "",
      updated: product?.updated ?? "",
      data: Object.fromEntries(
        templateColumns.map((column) => [column, product ? getField(product.data, column) : ""]),
      ),
    });
  }

  async function exportProducts() {
    if (!chosen) return;
    setExporting(true);
    setError("");
    try {
      const products = await api<Product[]>(
        `/api/products/export?${new URLSearchParams({ store: chosen })}`,
      );
      const exportHeaders = catalogueColumns(products);
      download(
        "catalogue.csv",
        spreadsheetCsv(
          exportHeaders,
          products.map((product) => exportHeaders.map((header) => getField(product.data, header))),
        ),
      );
    } catch (error) {
      if (mounted.current) setError(error instanceof Error ? error.message : "Export failed.");
    } finally {
      if (mounted.current) setExporting(false);
    }
  }
  return (
    <>
      <section className="heading">
        <div>
          <h1>{t("Products")}</h1>
          <p>{t("Create and update product data used by electronic displays.")}</p>
        </div>
        {canPublish && (
          <div className="sample-actions">
            <Button
              variant="outline"
              className="secondary"
              disabled={!chosen}
              onClick={() => editor()}
            >
              <Plus size={18} /> {t("Add product")}
            </Button>
            <Button
              className="primary"
              onClick={() => {
                if (chosen) setTargetStore(chosen);
                navigate("CSV upload");
              }}
            >
              <Upload size={18} /> {t("Upload CSV")}
            </Button>
          </div>
        )}
      </section>
      <div className="card">
        <div className="card-title">
          <div>
            <h2>
              {t("Product catalogue")} <span className="count">{metadata?.total ?? "—"}</span>
            </h2>
            <p>
              {t("{count} product fields · Columns adapt to accepted CSV uploads.", {
                count: headers.length,
              })}
            </p>
          </div>
          <Button
            variant="outline"
            className="secondary"
            disabled={!headers.length || !chosen || exporting}
            title={t("Spreadsheet-safe export. Use your original CSV for exact Vusion values.")}
            onClick={exportProducts}
          >
            <Download size={17} /> {exporting ? t("Exporting…") : t("Export CSV")}
          </Button>
        </div>
        <div className="filters">
          <label className="search">
            <Search size={18} />
            <Input
              aria-label={t("Search products")}
              placeholder={t("Search any product field...")}
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
                setResult(null);
              }}
            />
          </label>
          <select
            aria-label={t("Filter by store")}
            value={storeFilter}
            onChange={(e) => {
              setStoreFilter(e.target.value);
              setPage(0);
              setSort(null);
              setResult(null);
              setMetadata(null);
              if (e.target.value !== "all") setTargetStore(e.target.value);
            }}
          >
            <option value="all">{t("All accessible stores")}</option>
            {data.stores.map((store) => (
              <option key={store.id} value={store.id}>
                {store.company} — {store.name}
              </option>
            ))}
          </select>
        </div>
        {(error || metadataError) && (
          <div className="error" role="alert">
            {t(error || metadataError)}
          </div>
        )}
        {loading && (
          <p className="px-4 py-2 text-sm text-muted-foreground">{t("Loading products…")}</p>
        )}
        <div className="table-scroll">
          {headers.length > 0 && (
            <Table className="product-table">
              <TableHeader>
                <TableRow>
                  {sortHeader(null, "Store")}
                  {headers.map((header) => sortHeader(header, header))}
                  {canPublish && <TableHead className="row-action">{t("ACTIONS")}</TableHead>}
                </TableRow>
              </TableHeader>
              <TableBody>
                {(result?.items ?? []).map((product) => (
                  <TableRow key={product.store + ":" + product.code}>
                    <TableCell>{product.store}</TableCell>
                    {headers.map((header) => {
                      const value = getField(product.data, header);
                      return (
                        <TableCell
                          key={header}
                          className={header === "Allergens" ? "allergens" : "preview-cell"}
                          title={value}
                        >
                          {header === itemCodeColumn ? (
                            <span className="code">{value}</span>
                          ) : header === "Dish Name" ? (
                            <strong>{value || "—"}</strong>
                          ) : (
                            value || "—"
                          )}
                        </TableCell>
                      );
                    })}
                    {canPublish && (
                      <TableCell className="row-action">
                        <Button
                          variant="ghost"
                          size="icon"
                          className="iconbtn"
                          aria-label={t("Edit product {code}", { code: product.code })}
                          onClick={() => editor(product)}
                        >
                          <Pencil size={17} />
                        </Button>
                      </TableCell>
                    )}
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          )}
          {!loading && result && result.items.length === 0 && (
            <div className="empty">
              <Package size={32} />
              <h3>{t("No products found")}</h3>
              <p>{t("Upload a CSV or create a product to populate this catalogue.")}</p>
            </div>
          )}
        </div>
        {result && <Pagination page={result.page} total={result.total} setPage={setPage} />}
      </div>
    </>
  );
}
