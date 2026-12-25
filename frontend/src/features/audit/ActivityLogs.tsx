import { useLanguage } from "@/shared/i18n/LanguageProvider";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Download, Search, RefreshCw } from "lucide-react";
import { api } from "@/shared/api";
import { Pagination, pageSize } from "@/components/Pagination";
import type { Audit, Snapshot, PageResult } from "@/shared/types";
import { spreadsheetCsv } from "@/shared/csv";
import { download } from "@/shared/format";
import { AuditTable } from "./AuditTable";
import { activityStatus, activityStatuses, rejectionReason } from "./auditStatus";
import { useEffect, useState } from "react";

type Props = {
  data: Snapshot;
  admin: boolean;
  refreshKey: number;
  navigate: (view: string) => void;
  setDetail: (log: Audit) => void;
  refreshLogs: () => Promise<void>;
};
export function ActivityLogs({ data, admin, refreshKey, navigate, setDetail, refreshLogs }: Props) {
  const { t } = useLanguage();
  const [search, setSearch] = useState(""),
    [status, setStatus] = useState("all"),
    [store, setStore] = useState("all"),
    [page, setPage] = useState(0);
  const [result, setResult] = useState<PageResult<Audit> | null>(null),
    [loading, setLoading] = useState(true),
    [exporting, setExporting] = useState(false),
    [error, setError] = useState("");
  useEffect(() => {
    const controller = new AbortController();
    const params = new URLSearchParams({
      store,
      status,
      search,
      page: String(page),
      size: String(pageSize),
    });
    setLoading(true);
    setError("");
    const timer = window.setTimeout(() => {
      api<PageResult<Audit>>(`/api/audit/page?${params}`, { signal: controller.signal })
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
            setError(error instanceof Error ? error.message : "Unable to load activity logs.");
        })
        .finally(() => {
          if (!controller.signal.aborted) setLoading(false);
        });
    }, 150);
    return () => {
      controller.abort();
      window.clearTimeout(timer);
    };
  }, [store, status, search, page, refreshKey]);
  async function exportLogs() {
    setExporting(true);
    setError("");
    try {
      const filteredLogs = await api<Audit[]>(
        `/api/audit?${new URLSearchParams({ store, status, search })}`,
      );
      const lines = [
        [
          "Date",
          "Company",
          "User",
          "Account email",
          "Store",
          "Action",
          "File / record",
          "Submitted products",
          "Status",
          "Total lines",
          "Valid lines",
          "Invalid lines",
          "Ignored lines",
          "Started at",
          "Finished at",
          "Rejection reason",
          "HTTP status",
          "POST receipt",
          "Response body",
          "Mode",
          "Catalogue status",
          "Catalogue note",
        ],
        ...filteredLogs.map((l) => [
          l.created,
          l.customer,
          l.actor,
          l.actualUser,
          l.store ?? "",
          l.source,
          l.filename,
          String(l.count),
          activityStatus(l),
          String(l.processing?.records ?? ""),
          String(l.processing?.valid ?? ""),
          String(l.processing?.invalid ?? ""),
          String(l.processing?.ignored ?? ""),
          l.processing?.startedAt ?? "",
          l.processing?.finishedAt ?? "",
          rejectionReason(l),
          String(l.httpStatus ?? ""),
          l.response,
          l.responseBody ?? "",
          l.mode ?? "",
          l.catalogueStatus ?? "",
          l.catalogueNote ?? "",
        ]),
      ];
      download("activity-log.csv", spreadsheetCsv(lines[0], lines.slice(1)));
    } catch (error) {
      setError(error instanceof Error ? error.message : "Export failed.");
    } finally {
      setExporting(false);
    }
  }
  return (
    <>
      <section className="heading">
        <div>
          <h1>{t("Activity logs")}</h1>
          <p>{t("Track CSV uploads, product changes and Vusion integration responses.")}</p>
        </div>
        <div className="sample-actions">
          <Button
            variant="outline"
            className="secondary"
            onClick={() => void refreshLogs()}
            disabled={loading}
          >
            <RefreshCw size={16} />
            {loading ? t("Refreshing…") : t("Refresh")}
          </Button>
          <Button variant="outline" className="secondary" onClick={exportLogs} disabled={exporting}>
            <Download size={18} /> {exporting ? t("Exporting…") : t("Export logs")}
          </Button>
        </div>
      </section>
      <div className="card">
        <div className="card-title">
          <div>
            <h2>
              {t("Product activity")} <span className="count">{result?.total ?? "—"}</span>
            </h2>
            <p>{t("Audit history for product updates and file submissions.")}</p>
          </div>
        </div>
        <div className="filters">
          <label className="search">
            <Search size={18} />
            <Input
              aria-label={t("Search activity logs")}
              placeholder={t("Search by file or user...")}
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setPage(0);
                setResult(null);
              }}
            />
          </label>
          <select
            aria-label={t("Filter by status")}
            value={status}
            onChange={(e) => {
              setStatus(e.target.value);
              setPage(0);
              setResult(null);
            }}
          >
            <option value="all">{t("All statuses")}</option>
            {activityStatuses.map((value) => (
              <option key={value} value={value}>
                {t(value)}
              </option>
            ))}
          </select>
          <select
            aria-label={t("Filter by store")}
            value={store}
            onChange={(e) => {
              setStore(e.target.value);
              setPage(0);
              setResult(null);
            }}
          >
            <option value="all">{t("All stores")}</option>
            {data.stores.map((store) => (
              <option key={store.id} value={store.id}>
                {store.name}
              </option>
            ))}
          </select>
        </div>
        {error && (
          <div className="error" role="alert">
            {t(error)}
          </div>
        )}
        {loading && (
          <p className="px-4 py-2 text-sm text-muted-foreground">{t("Loading activity…")}</p>
        )}
        {result && (
          <AuditTable
            logs={result.items}
            admin={admin}
            canPublish={data.persona?.role !== "viewer"}
            navigate={navigate}
            setDetail={setDetail}
          />
        )}{" "}
        {result && <Pagination page={result.page} total={result.total} setPage={setPage} />}
      </div>
    </>
  );
}
