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

type TranslateReason = (message: string, values?: Record<string, string | number>) => string;

export function rejectionReason(log: Audit, translate?: TranslateReason): string {
  const reasons = log.processing?.rejections ?? [];
  if (reasons.length) {
    return reasons
      .map(({ line, reason }) => {
        if (line == null) return reason;
        const label = translate ? translate("Line {line}", { line }) : `Line ${line}`;
        return `${label}: ${reason}`;
      })
      .join("\n");
  }

  let message = "";
  if (log.processing?.invalid && log.processing.invalid > 0) {
    message = "Vusion reported invalid lines without a detailed reason.";
  } else if (activityStatus(log) === "Failure") {
    message = "Vusion reported a processing failure.";
  } else if (["Rejected", "Validation failed", "Failed"].includes(log.status)) {
    message = log.response;
  }
  return translate ? translate(message) : message;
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
