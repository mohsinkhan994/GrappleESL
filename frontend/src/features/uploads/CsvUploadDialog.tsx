import { useLanguage } from "@/shared/i18n/LanguageProvider";
import { Check, CircleAlert, Clock3 } from "lucide-react";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import {
  activityStatus,
  awaitingProcessing,
  catalogueLabels,
  rejectionReason,
} from "@/features/audit/auditStatus";
import type { Audit, Submission } from "@/shared/types";

type Props = {
  kind: "csv" | "product";
  label: string;
  submission?: Submission;
  audit: Audit | null;
  error: string;
  onClose: () => void;
  onViewActivity: () => void;
};

function uploadStatus(
  kind: Props["kind"],
  submission: Submission | undefined,
  audit: Audit | null,
  error: string,
  t: ReturnType<typeof useLanguage>["t"],
) {
  const csv = kind === "csv";
  if (error)
    return {
      state: "failure",
      title: csv ? "Unable to submit CSV" : "Unable to submit product",
      message: error,
    };
  if (!submission) {
    return {
      state: "waiting",
      title: csv ? "Uploading CSV" : "Submitting product",
      message: "Waiting for Vusion to acknowledge the submission.",
    };
  }

  const status = audit ? activityStatus(audit) : submission.status;
  const message = (audit && rejectionReason(audit, t)) || submission.message;
  if (audit?.catalogueStatus === "review" || status === "Partial success" || status === "Unknown") {
    return { state: "review", title: "Submission needs review", message };
  }
  if (
    (audit && awaitingProcessing(audit)) ||
    ["Accepted", "Pending", "Processing"].includes(status)
  ) {
    return {
      state: "waiting",
      title: csv ? "Vusion is processing your CSV" : "Vusion is processing your product",
      message: "The result will appear here as soon as it is verified.",
    };
  }
  if (status === "Status unavailable") {
    return { state: "review", title: "Submission status unavailable", message };
  }
  if (status === "Success")
    return {
      state: "success",
      title: csv ? "CSV processed successfully" : "Product published",
      message,
    };
  return { state: "failure", title: status, message };
}

export function CsvUploadDialog({
  kind,
  label,
  submission,
  audit,
  error,
  onClose,
  onViewActivity,
}: Props) {
  const { t } = useLanguage();
  const { state, title, message } = uploadStatus(kind, submission, audit, error, t);
  const waiting = state === "waiting";

  return (
    <Dialog
      open
      onOpenChange={(open) => {
        if (!open) onClose();
      }}
    >
      <DialogContent className="csv-upload-dialog">
        <DialogHeader className="text-center sm:text-center">
          <DialogTitle>{kind === "csv" ? t("CSV upload") : t("Product submission")}</DialogTitle>
          <DialogDescription className="break-all">{label}</DialogDescription>
        </DialogHeader>

        <div className="csv-upload-clock" data-state={state} aria-hidden="true">
          <div className="csv-upload-clock-face">
            {waiting ? (
              <Clock3 size={34} />
            ) : state === "success" ? (
              <Check size={34} />
            ) : (
              <CircleAlert size={32} />
            )}
          </div>
        </div>

        <div className="csv-upload-result" data-state={state} role="status" aria-atomic="true">
          <strong>{t(title)}</strong>
          <p>{t(message)}</p>
          {!waiting && audit?.catalogueStatus && <p>{t(catalogueLabels[audit.catalogueStatus])}</p>}
          {!waiting && audit?.processing?.records != null && (
            <p>
              {t("{valid} valid · {invalid} invalid lines", {
                valid: audit.processing.valid ?? 0,
                invalid: audit.processing.invalid ?? 0,
              })}
            </p>
          )}
        </div>

        <div className="csv-upload-dialog-actions">
          <Button type="button" variant="outline" onClick={onClose}>
            {waiting ? t("Hide") : t("Close")}
          </Button>
          {submission && (
            <Button type="button" className="primary" onClick={onViewActivity}>
              {t("View activity log")}
            </Button>
          )}
        </div>
      </DialogContent>
    </Dialog>
  );
}
