import { useLanguage } from "@/shared/i18n/LanguageProvider";
import { Button } from "@/components/ui/button";
import { ChevronLeft, ChevronRight } from "lucide-react";

export const pageSize = 50;
export function Pagination({
  page,
  total,
  setPage,
}: {
  page: number;
  total: number;
  setPage: (page: number) => void;
}) {
  const { t, language } = useLanguage();
  const pages = Math.max(1, Math.ceil(total / pageSize));
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 border-t px-4 py-3 text-sm text-muted-foreground">
      <span>
        {total
          ? t("{first}–{last} of {total}", {
              first: page * pageSize + 1,
              last: Math.min((page + 1) * pageSize, total),
              total: total.toLocaleString(language),
            })
          : t("0 results")}
      </span>
      <div className="flex items-center gap-2">
        <Button
          variant="outline"
          size="sm"
          disabled={page === 0}
          onClick={() => setPage(page - 1)}
          aria-label={t("Previous page")}
        >
          <ChevronLeft size={16} className="rtl:rotate-180" /> {t("Previous")}
        </Button>
        <span>{t("Page {page} of {total}", { page: page + 1, total: pages })}</span>
        <Button
          variant="outline"
          size="sm"
          disabled={page + 1 >= pages}
          onClick={() => setPage(page + 1)}
          aria-label={t("Next page")}
        >
          {t("Next")} <ChevronRight size={16} className="rtl:rotate-180" />
        </Button>
      </div>
    </div>
  );
}
