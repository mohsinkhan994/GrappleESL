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
  const rows = preview?.rows ?? [],
    headers = preview?.headers ?? [];
  const store = stores.find((item) => item.id === storeId);
  return (
    <>
      <section className="heading">
        <div>
          <h1>Upload CSV</h1>
          <p>Import product fields and submit the original file to the selected store.</p>
        </div>
        <div className="sample-actions">
          <a className="secondary" href="/sample-menu.csv" download>
            <Download size={18} /> Sample CSV
          </a>
          <a className="secondary" href="/sample-menu-extended.csv" download>
            <Download size={18} /> Extended sample
          </a>
        </div>
      </section>
      <div className="upload-grid">
        <div className="card upload-card">
          <div className="card-title">
            <div>
              <h2>Choose your file</h2>
              <p>Upload a CSV with an item code and any product fields.</p>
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
            <h3>Drag and drop your CSV here</h3>
            <p>CSV format · up to 2 MB</p>
            <Button
              variant="outline"
              className="secondary"
              onClick={() => inputRef.current?.click()}
            >
              Browse files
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
                  {validation ||
                    (preview ? preview.count + " products ready for review" : "Validating file…")}
                </small>
              </div>
              <Button
                variant="ghost"
                size="icon"
                className="iconbtn"
                aria-label="Remove file"
                onClick={clearFile}
              >
                <X size={19} />
              </Button>
            </div>
          )}
          {validation && (
            <div className="error">
              <CircleAlert size={18} />
              {validation}
            </div>
          )}
          {rows.length > 0 && (
            <div className="valid">
              <CheckCircle2 size={18} /> Structure validated · {preview?.count} products ·{" "}
              {headers.length} fields
            </div>
          )}
        </div>
        <div className="card settings">
          <div className="card-title">
            <div>
              <h2>Submission settings</h2>
              <p>Live Vusion API</p>
            </div>
          </div>
          <label htmlFor="target-store">Target store</label>
          <select id="target-store" value={storeId} onChange={(e) => setStoreId(e.target.value)}>
            <option value="" disabled>
              Select store
            </option>
            {stores.map((item) => (
              <option key={item.id} value={item.id}>
                {item.company} — {item.name}
              </option>
            ))}
          </select>
          <label>Store API URL</label>
          <div className="readonly url-value">{store?.apiUrl ?? "Not configured"}</div>
          {!stores.length && (
            <div className="error">
              <CircleAlert size={18} /> No active company stores are available.
            </div>
          )}
          {store && !store.apiUrl && (
            <div className="error">
              <CircleAlert size={18} /> Configure the store API URL before submitting.
            </div>
          )}
          <p className="settings-note">
            The shared API key is configured on the backend. The response is recorded in the audit
            log.
          </p>
          {blocked && (
            <div className="error">
              <CircleAlert size={18} />
              {blocked}
            </div>
          )}
          <Button
            className="primary wide"
            disabled={busy || !file || !store?.apiUrl || !!blocked}
            onClick={submit}
          >
            <Upload size={18} />
            {busy ? "Submitting..." : "Submit to Vusion"}
          </Button>
        </div>
      </div>
      {rows.length > 0 && (
        <div className="card preview">
          <div className="card-title">
            <div>
              <h2>
                File preview <span className="count">{preview?.count}</span>
              </h2>
              <p>First {rows.length} product rows. Columns are detected from the CSV header.</p>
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
