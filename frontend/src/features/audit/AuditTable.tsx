import {
  Table,
  TableHeader,
  TableBody,
  TableRow,
  TableHead,
  TableCell,
} from "@/components/ui/table";
import { Button } from "@/components/ui/button";
import { ClipboardList, FileSpreadsheet, ChevronRight } from "lucide-react";
import type { Audit } from "@/shared/types";
import { fmt } from "@/shared/format";
import { Badge } from "./StatusBadge";
import { activityStatus, rejectionReason, catalogueLabels } from "./auditStatus";

export function AuditTable({
  logs,
  admin,
  compact = false,
  canPublish = true,
  navigate,
  setDetail,
}: {
  logs: Audit[];
  admin: boolean;
  compact?: boolean;
  canPublish?: boolean;
  navigate: (view: string) => void;
  setDetail: (log: Audit) => void;
}) {
  return (
    <div className="table-scroll">
      <Table className={compact ? "audit-table compact" : "audit-table full"}>
        <TableHeader>
          <TableRow>
            <TableHead className="audit-file">FILE / ACTION</TableHead>
            {admin && compact && <TableHead>CUSTOMER</TableHead>}
            <TableHead className="audit-actor">SUBMITTED BY</TableHead>
            <TableHead className="audit-status">STATUS</TableHead>
            <TableHead className="audit-total">{compact ? "VALID LINES" : "TOTAL LINES"}</TableHead>
            {!compact && (
              <>
                <TableHead className="audit-valid">VALID</TableHead>
                <TableHead className="audit-invalid">INVALID</TableHead>
                <TableHead className="audit-reason">REJECTION REASON</TableHead>
              </>
            )}
            <TableHead className="audit-time">SUBMITTED AT</TableHead>
            <TableHead className="audit-action" />
          </TableRow>
        </TableHeader>
        <TableBody>
          {logs.map((log) => {
            const reason = rejectionReason(log);
            return (
              <TableRow key={log.id}>
                <TableCell>
                  <div className="filecell">
                    <span className="fileicon">
                      <FileSpreadsheet size={18} />
                    </span>
                    <div>
                      <strong title={log.filename}>{log.filename}</strong>
                      <small>
                        {log.source}
                        {log.mode === "mock" ? " · Previous simulation" : ""}
                      </small>
                    </div>
                  </div>
                </TableCell>
                {admin && compact && <TableCell>{log.customer}</TableCell>}
                <TableCell>
                  <div className="audit-submitter">
                    <span>{log.actor}</span>
                    {admin && !compact && <small>{log.customer}</small>}
                  </div>
                </TableCell>
                <TableCell>
                  <div className="space-y-1">
                    <Badge status={activityStatus(log)} />
                    {log.catalogueStatus && (
                      <small
                        className="block text-muted-foreground"
                        title={log.catalogueNote ?? undefined}
                      >
                        {catalogueLabels[log.catalogueStatus]}
                      </small>
                    )}
                  </div>
                </TableCell>
                <TableCell className="tabular-nums">
                  {(compact ? log.processing?.valid : log.processing?.records) ?? "—"}
                </TableCell>
                {!compact && (
                  <>
                    <TableCell className="tabular-nums text-success-count">
                      {log.processing?.valid ?? "—"}
                    </TableCell>
                    <TableCell
                      className={`tabular-nums${(log.processing?.invalid ?? 0) > 0 ? " text-invalid-count" : ""}`}
                    >
                      {log.processing?.invalid ?? "—"}
                    </TableCell>
                    <TableCell className="audit-reason-cell">
                      <span title={reason || undefined}>{reason || "—"}</span>
                    </TableCell>
                  </>
                )}
                <TableCell className="muted">{fmt(log.created)}</TableCell>
                <TableCell className="audit-action">
                  <Button
                    variant="ghost"
                    size="icon"
                    className="iconbtn"
                    title="View log details"
                    onClick={() => setDetail(log)}
                  >
                    <ChevronRight size={18} />
                  </Button>
                </TableCell>
              </TableRow>
            );
          })}
        </TableBody>
      </Table>
      {!logs.length && (
        <div className="empty">
          <ClipboardList size={32} />
          <h3>No activity yet</h3>
          <p>
            {compact
              ? "Your latest submissions will appear here."
              : "No submissions match the current filters."}
          </p>
          {!admin && canPublish && (
            <Button variant="outline" className="secondary" onClick={() => navigate("CSV upload")}>
              Upload a CSV
            </Button>
          )}
        </div>
      )}
    </div>
  );
}
