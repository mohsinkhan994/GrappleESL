import { useLanguage } from "@/shared/i18n/LanguageProvider";
import { Badge as UiBadge } from "@/components/ui/badge";
export function Badge({ status }: { status: string }) {
  const { t } = useLanguage();
  const kind = ["Accepted", "Completed", "Success"].includes(status)
    ? "green"
    : ["Unknown", "Pending", "Processing", "Status unavailable", "Partial success"].includes(status)
      ? "orange"
      : "red";
  return (
    <UiBadge variant="outline" className={"badge " + kind}>
      <span />
      {t(status)}
    </UiBadge>
  );
}
