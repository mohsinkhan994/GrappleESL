import { Textarea } from "@/components/ui/textarea";
import { Button } from "@/components/ui/button";
import { useState } from "react";
import { RefreshCw } from "lucide-react";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetDescription,
} from "@/components/ui/sheet";
import type { Audit, VusionImportStatus } from "@/shared/types";
import { api } from "@/shared/api";
import { fmt } from "@/shared/format";
import { Badge } from "./StatusBadge";
import { activityStatus, rejectionReason, catalogueLabels } from "./auditStatus";

export function AuditDetail({
  detail,
  setDetail,
  refreshLogs,
  canReconcile,
}: {
  detail: Audit;
  setDetail: (log: Audit | null) => void;
  refreshLogs: () => Promise<void>;
  canReconcile: boolean;
}) {
  const [checking, setChecking] = useState(false);
  const [error, setError] = useState("");
  const [note, setNote] = useState("");
  const canCheck = detail.mode === "live" && !!detail.responseBody?.includes('"correlationId"');
  const processing = detail.processing;
  const currentStatus = activityStatus(detail);
  async function checkStatus() {
    setChecking(true);
    setError("");
    try {
      await api<VusionImportStatus>(`/api/audit/${encodeURIComponent(detail.id)}/vusion-status`);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to get Vusion status.");
    } finally {
      await refreshLogs().catch(() => {});
      setChecking(false);
    }
  }
  async function reconcile(confirmed: boolean) {
    setChecking(true);
    setError("");
    try {
      await api(`/api/audit/${encodeURIComponent(detail.id)}/reconcile`, {
        method: "POST",
        body: JSON.stringify({ confirmed, note }),
      });
      setNote("");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Unable to reconcile submission.");
    } finally {
      await refreshLogs().catch(() => {});
      setChecking(false);
    }
  }
  const values = [
    ["Reference", detail.id],
    ["Company", detail.customer],
    ["Actor", detail.actor],
    ["Account", detail.actualUser],
    ["Store", detail.store ?? "—"],
    ["Action", detail.source],
    ["Submitted products", detail.count],
    ["Submitted at", fmt(detail.created)],
    ["API mode", detail.mode ?? "—"],
    ["HTTP status", detail.httpStatus ?? "—"],
    ["POST receipt", detail.response],
  ];
  const reasons = processing?.rejections ?? [];
  return (
    <Sheet
      open
      onOpenChange={(open) => {
        if (!open) setDetail(null);
      }}
    >
      <SheetContent className="sheet-panel">
        <SheetHeader>
          <SheetTitle>Action details</SheetTitle>
          <SheetDescription>{detail.filename}</SheetDescription>
        </SheetHeader>
        <div className="sheet-content-body detail">
          <Badge status={currentStatus} />
          {canCheck && (
            <div className="response-body">
              <h3>Vusion processing result</h3>
              <div className="processing-counts">
                {[
                  { label: "Total lines", value: processing?.records },
                  { label: "Valid lines", value: processing?.valid },
                  { label: "Invalid lines", value: processing?.invalid },
                ].map((item) => (
                  <div key={item.label}>
                    <small>{item.label}</small>
                    <strong>{item.value ?? "—"}</strong>
                  </div>
                ))}
              </div>
              {reasons.length > 0 ? (
                <div className="audit-errors">
                  <h3>Rejection reasons</h3>
                  <ul>
                    {reasons.map((reason, index) => (
                      <li key={index}>
                        <strong>{reason.line == null ? "Record" : `Line ${reason.line}`}</strong>
                        <span>{reason.reason}</span>
                      </li>
                    ))}
                  </ul>
                </div>
              ) : (
                rejectionReason(detail) && <div className="error">{rejectionReason(detail)}</div>
              )}
              {processing && (
                <dl>
                  {[
                    ["Correlation ID", processing.correlationId],
                    ["Record status", processing.recordsStatus],
                    ["Event status", processing.status],
                    ["Started at", processing.startedAt ? fmt(processing.startedAt) : null],
                    ["Finished at", processing.finishedAt ? fmt(processing.finishedAt) : null],
                    ["Ignored lines", processing.ignored],
                    ["Items created", processing.created],
                    ["Items modified", processing.modified],
                    ["Items deleted", processing.deleted],
                  ].map(([label, value]) => (
                    <div key={label}>
                      <dt>{label}</dt>
                      <dd>{value ?? "—"}</dd>
                    </div>
                  ))}
                </dl>
              )}
              {currentStatus === "Processing" && (
                <p className="settings-note">
                  Waiting for Vusion to finish processing. Results update automatically.
                </p>
              )}
              {currentStatus === "Success" &&
                processing?.created === 0 &&
                processing.modified === 0 &&
                processing.deleted === 0 && (
                  <p className="settings-note">
                    Vusion finished the import and reported no item changes.
                  </p>
                )}
              {detail.processingCheckedAt && (
                <p className="settings-note">Last checked {fmt(detail.processingCheckedAt)}</p>
              )}
              {(error || detail.processingCheckError) && (
                <p role="alert" className="error">
                  {error || detail.processingCheckError}
                </p>
              )}
              <Button
                variant="outline"
                className="secondary wide"
                disabled={checking}
                onClick={checkStatus}
              >
                <RefreshCw size={16} />
                {checking ? "Checking..." : "Check Vusion status"}
              </Button>
            </div>
          )}
          {detail.catalogueStatus && (
            <div className="response-body">
              <h3>{catalogueLabels[detail.catalogueStatus]}</h3>
              <p className="settings-note">
                {detail.catalogueNote ?? "Product changes are held until Vusion confirms all rows."}
              </p>
              {detail.catalogueStatus === "review" && canReconcile && (
                <div className="space-y-3">
                  <p>
                    Check the import in Vusion Manager before taking action. Release leaves the
                    saved catalogue unchanged. A verified replacement CSV may be needed after a
                    partial import.
                  </p>
                  <label htmlFor="reconciliation-note">Verification note</label>
                  <Textarea
                    id="reconciliation-note"
                    maxLength={500}
                    value={note}
                    onChange={(event) => setNote(event.target.value)}
                    placeholder="Record what you verified in Vusion"
                  />
                  {!["Partial success", "Failure"].includes(currentStatus) && (
                    <Button
                      className="primary wide"
                      disabled={checking || !note.trim()}
                      onClick={() => reconcile(true)}
                    >
                      Confirm all rows applied in Vusion
                    </Button>
                  )}
                  <Button
                    variant="outline"
                    className="secondary wide"
                    disabled={checking || !note.trim()}
                    onClick={() => reconcile(false)}
                  >
                    Release without catalogue changes
                  </Button>
                  {error && (
                    <p role="alert" className="error">
                      {error}
                    </p>
                  )}
                </div>
              )}
            </div>
          )}
          <dl>
            {values.map(([k, v]) => (
              <div key={k}>
                <dt>{k}</dt>
                <dd>{v}</dd>
              </div>
            ))}
          </dl>
          {detail.responseBody && (
            <div className="response-body">
              <h3>Original API response</h3>
              <pre>{detail.responseBody}</pre>
            </div>
          )}
          <Button variant="outline" className="secondary wide" onClick={() => setDetail(null)}>
            Close
          </Button>
        </div>
      </SheetContent>
    </Sheet>
  );
}
