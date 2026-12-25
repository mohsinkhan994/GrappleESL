import { useLanguage } from "@/shared/i18n/LanguageProvider";
import {
  Table,
  TableHeader,
  TableBody,
  TableRow,
  TableHead,
  TableCell,
} from "@/components/ui/table";
import { Button } from "@/components/ui/button";
import type { RefObject } from "react";
import { Upload, Download, FileSpreadsheet, X, CircleAlert, CheckCircle2 } from "lucide-react";
import type { Store, CsvPreview } from "@/shared/types";

type Props = {
  stores: Store[];
  storeId: string;
  setStoreId: (id: string) => void;
  inputRef: RefObject<HTMLInputElement | null>;
  drag: boolean;
  setDrag: (v: boolean) => void;
  selectFile: (file?: File) => void;
  file: File | null;
  validation: string;
  preview: CsvPreview | null;
  clearFile: () => void;
  busy: boolean;
  submit: () => void;
  blocked?: string;
};
export function CsvUpload({
  stores,
  storeId,
  setStoreId,
  inputRef,
  drag,
  setDrag,
  selectFile,
  file,
  validation,
  preview,
  clearFile,
  busy,
  submit,
  blocked,
}: Props) {
  const { t } = useLanguage();
  const rows = preview?.rows ?? [],
    headers = preview?.headers ?? [];
  const store = stores.find((item) => item.id === storeId);
  return (
    <>
      <section className="heading">
        <div>
          <h1>{t("Upload CSV")}</h1>
          <p>{t("Import product fields and submit the original file to the selected store.")}</p>
        </div>
        <div className="sample-actions">
          <a className="secondary" href="/sample-menu.csv" download>
            <Download size={18} /> {t("Sample CSV")}
          </a>
          <a className="secondary" href="/sample-menu-extended.csv" download>
            <Download size={18} /> {t("Extended sample")}
          </a>
        </div>
      </section>
      <div className="upload-grid">
        <div className="card upload-card">
          <div className="card-title">
            <div>
              <h2>{t("Choose your file")}</h2>
              <p>{t("Upload a CSV with an item code and any product fields.")}</p>
            </div>
          </div>
          <div
            className={"drop " + (drag ? "drag" : "")}
            onDragOver={(e) => {
              e.preventDefault();
              setDrag(true);
            }}
            onDragLeave={() => setDrag(false)}
            onDrop={(e) => {
              e.preventDefault();
              setDrag(false);
              selectFile(e.dataTransfer.files[0]);
            }}
          >
            <div className="drop-icon">
              <Upload size={29} />
            </div>
            <h3>{t("Drag and drop your CSV here")}</h3>
            <p>{t("CSV format · up to 2 MB")}</p>
            <Button
              variant="outline"
              className="secondary"
              onClick={() => inputRef.current?.click()}
            >
              {t("Browse files")}
            </Button>
            <input
              type="file"
              accept=".csv,text/csv"
              ref={inputRef}
              onChange={(e) => {
                selectFile(e.target.files?.[0]);
                e.target.value = "";
              }}
              hidden
            />
          </div>
          {file && (
            <div className="selected">
              <FileSpreadsheet size={24} />
              <div>
                <strong>{file.name}</strong>
                <small>
                  {validation
                    ? t(validation)
                    : preview
                      ? t("{count} products ready for review", { count: preview.count })
                      : t("Validating file…")}
                </small>
              </div>
              <Button
                variant="ghost"
                size="icon"
                className="iconbtn"
                aria-label={t("Remove file")}
                onClick={clearFile}
              >
                <X size={19} />
              </Button>
            </div>
          )}
          {validation && (
            <div className="error">
              <CircleAlert size={18} />
              {t(validation)}
            </div>
          )}
          {rows.length > 0 && (
            <div className="valid">
              <CheckCircle2 size={18} />{" "}
              {t("Structure validated · {count} products · {fields} fields", {
                count: preview?.count ?? 0,
                fields: headers.length,
              })}
            </div>
          )}
        </div>
        <div className="card settings">
          <div className="card-title">
            <div>
              <h2>{t("Submission settings")}</h2>
              <p>{t("Live Vusion API")}</p>
            </div>
          </div>
          <label htmlFor="target-store">{t("Target store")}</label>
          <select id="target-store" value={storeId} onChange={(e) => setStoreId(e.target.value)}>
            <option value="" disabled>
              {t("Select store")}
            </option>
            {stores.map((item) => (
              <option key={item.id} value={item.id}>
                {item.company} — {item.name}
              </option>
            ))}
          </select>
          <label>{t("Store API URL")}</label>
          <div className="readonly url-value">{store?.apiUrl ?? t("Not configured")}</div>
          {!stores.length && (
            <div className="error">
              <CircleAlert size={18} /> {t("No active company stores are available.")}
            </div>
          )}
          {store && !store.apiUrl && (
            <div className="error">
              <CircleAlert size={18} /> {t("Configure the store API URL before submitting.")}
            </div>
          )}
          <p className="settings-note">
            {t(
              "The shared API key is configured on the backend. The response is recorded in the audit log.",
            )}
          </p>
          {blocked && (
            <div className="error">
              <CircleAlert size={18} />
              {t(blocked)}
            </div>
          )}
          <Button
            className="primary wide"
            disabled={busy || !file || !store?.apiUrl || !!blocked}
            onClick={submit}
          >
            <Upload size={18} />
            {busy ? t("Submitting...") : t("Submit to Vusion")}
          </Button>
        </div>
      </div>
      {rows.length > 0 && (
        <div className="card preview">
          <div className="card-title">
            <div>
              <h2>
                {t("File preview")} <span className="count">{preview?.count}</span>
              </h2>
              <p>
                {t("First {count} product rows. Columns are detected from the CSV header.", {
                  count: rows.length,
                })}
              </p>
            </div>
          </div>
          <div className="table-scroll">
            <Table>
              <TableHeader>
                <TableRow>
                  {headers.map((c) => (
                    <TableHead key={c}>{c}</TableHead>
                  ))}
                </TableRow>
              </TableHeader>
              <TableBody>
                {rows.map((row, i) => (
                  <TableRow key={i}>
                    {row.map((c, j) => (
                      <TableCell key={j} className="preview-cell" title={c}>
                        {c || "—"}
                      </TableCell>
                    ))}
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        </div>
      )}
    </>
  );
}
