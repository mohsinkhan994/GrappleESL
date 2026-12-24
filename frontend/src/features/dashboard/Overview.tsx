import {
  Upload,
  Package,
  FileSpreadsheet,
  CheckCircle2,
  CircleAlert,
  ShieldCheck,
  Monitor,
  ChevronRight,
  ClipboardList,
  Building2,
  Store,
  Clock3,
} from "lucide-react";
import { useEffect, useState } from "react";
import { api } from "@/shared/api";
import type { Persona, OverviewSummary, Audit } from "@/shared/types";
import { AuditTable } from "@/features/audit/AuditTable";
import { Button } from "@/components/ui/button";
import { Card } from "@/components/ui/card";

export function Overview({
  p,
  refreshKey,
  admin,
  navigate,
  setDetail,
}: {
  p: Persona;
  refreshKey: number;
  admin: boolean;
  navigate: (view: string) => void;
  setDetail: (log: Audit) => void;
}) {
  const [summary, setSummary] = useState<OverviewSummary | null>(null);
  const [error, setError] = useState("");
  useEffect(() => {
    const controller = new AbortController();
    const zone = Intl.DateTimeFormat().resolvedOptions().timeZone || "UTC";
    api<OverviewSummary>(`/api/workspace/overview?${new URLSearchParams({ zone })}`, {
      signal: controller.signal,
    })
      .then((value) => {
        if (!controller.signal.aborted) {
          setSummary(value);
          setError("");
        }
      })
      .catch((error) => {
        if (!controller.signal.aborted)
          setError(error instanceof Error ? error.message : "Unable to load overview.");
      });
    return () => controller.abort();
  }, [refreshKey]);
  if (!summary)
    return (
      <section className="heading">
        <div>
          <h1>Overview</h1>
          <p>{error || "Loading overview…"}</p>
        </div>
      </section>
    );
  const { submissions, successful, pending, failures } = summary.totals;
  const days = summary.days.map((day) => {
    const date = new Date(day.date + "T00:00:00");
    return {
      label: date.toLocaleDateString(undefined, { weekday: "short" }),
      date: date.toLocaleDateString(),
      count: day.count,
    };
  });
  const max = Math.max(1, ...days.map((day) => day.count));
  const metrics = [
    {
      label: "Total products",
      n: summary.totalProducts,
      icon: Package,
      sub: "In product catalogue",
    },
    {
      label: "Total submissions",
      n: submissions,
      icon: FileSpreadsheet,
      sub: "Live uploads & edits",
    },
    { label: "Successful", n: successful, icon: CheckCircle2, sub: "Vusion processing completed" },
    {
      label: "Needs attention",
      n: failures,
      icon: CircleAlert,
      sub: "Failed or unverified submissions",
    },
  ];
  const canPublish = p.role !== "viewer";
  const actions = admin
    ? [
        { view: "Companies", label: "Manage companies", Icon: Building2 },
        { view: "Stores", label: "Manage stores", Icon: Store },
        { view: "CSV upload", label: "Upload product file", Icon: Upload },
        { view: "Products", label: "View customer catalogues", Icon: Package },
        { view: "Activity logs", label: "Review customer activity", Icon: ClipboardList },
      ]
    : [
        ...(p.role === "company_admin"
          ? [
              { view: "Stores", label: "Manage stores", Icon: Store },
              { view: "Users", label: "Manage users", Icon: ShieldCheck },
            ]
          : []),
        ...(canPublish ? [{ view: "CSV upload", label: "Upload product file", Icon: Upload }] : []),
        {
          view: "Products",
          label: canPublish ? "Manage catalogue" : "View catalogue",
          Icon: Package,
        },
        { view: "Activity logs", label: "View audit trail", Icon: ClipboardList },
      ];
  return (
    <>
      <section className="heading">
        <div>
          <h1>Overview</h1>
          <p>
            Good to see you, {p.name.split(" ")[0]}. Here’s what’s happening across{" "}
            {admin ? "your customer stores" : "your store"}.
          </p>
        </div>
        {canPublish && (
          <Button className="primary" onClick={() => navigate("CSV upload")}>
            <Upload size={19} /> Upload CSV
          </Button>
        )}
      </section>
      {error && (
        <div className="error" role="alert">
          {error}
        </div>
      )}
      <div className="stats">
        {metrics.map((metric) => (
          <Card className="card stat" key={metric.label}>
            <div className="stat-label">
              <span>{metric.label}</span>
              <span className="stat-icon">
                <metric.icon size={17} />
              </span>
            </div>
            <strong className="stat-value">{metric.n}</strong>
            <small>{metric.sub}</small>
          </Card>
        ))}
      </div>
      <div className="overview-lower">
        <Card className="card chart-card gap-0 py-0">
          <div className="card-title">
            <div>
              <h2>Product submissions</h2>
              <p>Upload and edit activity over the last seven days</p>
            </div>
            <span className="soft-tag">Last 7 days</span>
          </div>
          <div className="chart-summary">
            <div
              className="chart-bars"
              role="img"
              aria-label={days.map((day) => `${day.date}: ${day.count} submissions`).join(", ")}
            >
              {days.map((day, index) => (
                <div
                  className="chart-bar-column"
                  key={index}
                  title={`${day.date} · ${day.count} submissions`}
                >
                  <span className="text-[11px] font-medium text-foreground">{day.count}</span>
                  <div className="chart-bar-track">
                    <div
                      className="chart-bar-fill"
                      style={{ height: `${(day.count / max) * 100}%` }}
                    />
                  </div>
                  <small>{day.label}</small>
                </div>
              ))}
            </div>
            <div className="chart-legend">
              <i /> Live Vusion submissions
            </div>
          </div>
        </Card>
        <Card className="card gap-0 py-0">
          <div className="card-title">
            <div>
              <h2>Submission status</h2>
              <p>Vusion processing outcomes</p>
            </div>
            <span className="stat-icon">
              <Clock3 size={17} />
            </span>
          </div>
          <div className="outcome-metrics">
            {[
              { label: "Success", count: successful, color: "var(--teal)" },
              { label: "Pending", count: pending, color: "var(--warning)" },
              { label: "Needs attention", count: failures, color: "var(--error)" },
            ].map((outcome) => (
              <div className="outcome-metric" key={outcome.label}>
                <div>
                  <span>{outcome.label}</span>
                  <strong>{outcome.count}</strong>
                </div>
                <div className="outcome-track">
                  <div
                    className="outcome-fill"
                    style={{
                      width: `${submissions ? (outcome.count / submissions) * 100 : 0}%`,
                      background: outcome.color,
                    }}
                  />
                </div>
              </div>
            ))}
          </div>
        </Card>
      </div>
      <div className="overview-lower">
        <Card className="card gap-0 py-0">
          <div className="card-title">
            <div>
              <h2>Publish product data</h2>
              <p>How updates reach VusionCloud</p>
            </div>
            <span className="soft-tag">Live</span>
          </div>
          <div className="flow">
            <div className="flow-step">
              <span>
                <FileSpreadsheet size={19} />
              </span>
              <div>
                <strong>Product data</strong>
                <small>CSV or edit</small>
              </div>
            </div>
            <ChevronRight size={17} />
            <div className="flow-step">
              <span>
                <ShieldCheck size={19} />
              </span>
              <div>
                <strong>Validation</strong>
                <small>Check format</small>
              </div>
            </div>
            <ChevronRight size={17} />
            <div className="flow-step">
              <span>
                <Monitor size={19} />
              </span>
              <div>
                <strong>VusionCloud</strong>
                <small>Live API</small>
              </div>
            </div>
          </div>
          <div className="flownote">
            <CheckCircle2 size={16} /> Every submission is recorded with its user, store and
            outcome.
          </div>
        </Card>
        <Card className="card quick gap-0 py-0">
          <div className="card-title">
            <div>
              <h2>Quick actions</h2>
              <p>Common store tasks</p>
            </div>
          </div>
          <div className="quick-list">
            {actions.map(({ view, label, Icon }) => (
              <Button variant="ghost" key={view} onClick={() => navigate(view)}>
                <span>
                  <Icon size={16} />
                </span>
                <strong>{label}</strong>
                <ChevronRight size={16} />
              </Button>
            ))}
          </div>
        </Card>
      </div>
      <Card className="card activity gap-0 py-0">
        <div className="card-title">
          <div>
            <h2>Recent activity</h2>
            <p>Latest product submissions and API outcomes</p>
          </div>
          <Button variant="outline" className="secondary" onClick={() => navigate("Activity logs")}>
            View all <ChevronRight size={16} />
          </Button>
        </div>
        <AuditTable
          logs={summary.recent}
          admin={admin}
          compact
          canPublish={canPublish}
          navigate={navigate}
          setDetail={setDetail}
        />
      </Card>
    </>
  );
}
