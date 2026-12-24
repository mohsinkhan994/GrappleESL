import type { Audit } from "@/shared/types";

export const activityStatuses = [
  "Success",
  "Failure",
  "Partial success",
  "Processing",
  "Status unavailable",
  "Rejected",
  "Validation failed",
  "Failed",
  "Unknown",
  "Pending",
  "Accepted",
];

export function activityStatus(log: Audit): string {
  return (
    log.processingStatus ??
    (log.mode === "live" && log.status === "Accepted" ? "Status unavailable" : log.status)
  );
}

export function rejectionReason(log: Audit): string {
  const reasons = log.processing?.rejections ?? [];
  if (reasons.length)
    return reasons
      .map(
        (rejection) =>
          `${rejection.line == null ? "" : `Line ${rejection.line}: `}${rejection.reason}`,
      )
      .join("\n");
  if (log.processing?.invalid && log.processing.invalid > 0)
    return "Vusion reported invalid lines without a detailed reason.";
  if (activityStatus(log) === "Failure") return "Vusion reported a processing failure.";
  if (log.status === "Rejected" || log.status === "Validation failed" || log.status === "Failed")
    return log.response;
  return "";
}

export const catalogueLabels = {
  pending: "Catalogue pending",
  applied: "Catalogue updated",
  unchanged: "Catalogue unchanged",
  review: "Needs reconciliation",
  released: "Released · catalogue unchanged",
} as const;

export function awaitingProcessing(log: Audit): boolean {
  return (
    log.catalogueStatus === "pending" ||
    activityStatus(log) === "Processing" ||
    log.status === "Pending"
  );
}
