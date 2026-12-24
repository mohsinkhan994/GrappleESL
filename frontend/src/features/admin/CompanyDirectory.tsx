import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetDescription,
} from "@/components/ui/sheet";
import {
  Table,
  TableHeader,
  TableBody,
  TableRow,
  TableHead,
  TableCell,
} from "@/components/ui/table";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { useState } from "react";
import { Plus } from "lucide-react";
import type { Snapshot, Store } from "@/shared/types";

type Props = {
  data: Snapshot;
  busy: boolean;
  error: string;
  mutate: (path: string, method: string, body: object) => Promise<boolean>;
};
export function CompanyDirectory({ data, busy, mutate, error }: Props) {
  const [companyId, setCompanyId] = useState("");
  const [storeId, setStoreId] = useState("");
  const [storeName, setStoreName] = useState("");
  const [apiUrl, setApiUrl] = useState("");
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<Store | null>(null);
  const admin = data.persona?.role === "admin";
  const activeCompanies = data.companies.filter((company) => company.active);
  const selectedCompany = activeCompanies.some((company) => company.id === companyId)
    ? companyId
    : activeCompanies[0]?.id || "";
  const startEdit = (store: Store) => {
    setEditing(store);
    setStoreName(store.name);
    setApiUrl(store.apiUrl ?? "");
    setOpen(true);
  };
  const clearStore = () => {
    setEditing(null);
    setStoreId("");
    setStoreName("");
    setApiUrl("");
    setOpen(false);
  };
  return (
    <>
      <section className="heading">
        <div>
          <h1>Stores</h1>
          <p>Manage stores and their unique Vusion API endpoints.</p>
        </div>
        <Button
          className="primary"
          disabled={!activeCompanies.length}
          onClick={() => {
            clearStore();
            setOpen(true);
          }}
        >
          <Plus size={18} /> Add store
        </Button>
      </section>
      {open && (
        <Sheet
          open
          onOpenChange={(value) => {
            if (!value) clearStore();
          }}
        >
          <SheetContent className="sheet-panel">
            <SheetHeader>
              <SheetTitle>{editing ? "Edit store" : "Create store"}</SheetTitle>
              <SheetDescription>
                The API key is configured centrally on the server.
              </SheetDescription>
            </SheetHeader>
            <form
              className="sheet-content-body admin-form"
              onSubmit={async (e) => {
                e.preventDefault();
                const path = editing
                  ? "/api/stores/" + encodeURIComponent(editing.id)
                  : "/api/companies/" + encodeURIComponent(selectedCompany) + "/stores";
                if (
                  await mutate(
                    path,
                    editing ? "PUT" : "POST",
                    editing
                      ? { name: storeName, ...(admin ? { apiUrl } : {}) }
                      : { id: storeId, name: storeName, ...(admin ? { apiUrl } : {}) },
                  )
                )
                  clearStore();
              }}
            >
              {!editing && (
                <>
                  <label>
                    Company
                    <select
                      required
                      value={selectedCompany}
                      onChange={(e) => setCompanyId(e.target.value)}
                    >
                      <option value="" disabled>
                        Select company
                      </option>
                      {activeCompanies.map((company) => (
                        <option key={company.id} value={company.id}>
                          {company.name}
                        </option>
                      ))}
                    </select>
                  </label>
                  <label>
                    Store identifier
                    <Input
                      required
                      pattern="[A-Za-z0-9._-]+"
                      maxLength={120}
                      value={storeId}
                      onChange={(e) => setStoreId(e.target.value)}
                      placeholder="e.g. demo-store-a"
                    />
                  </label>
                </>
              )}
              <label>
                Store name
                <Input
                  required
                  maxLength={200}
                  value={storeName}
                  onChange={(e) => setStoreName(e.target.value)}
                  placeholder="Store name"
                />
              </label>
              {admin ? (
                <label>
                  Vusion API URL
                  <Input
                    type="url"
                    maxLength={2048}
                    value={apiUrl}
                    onChange={(e) => setApiUrl(e.target.value)}
                    placeholder="https://api-eu.vusion.io/…"
                  />
                </label>
              ) : (
                <p className="settings-note">
                  The Super Admin configures the Vusion API endpoint for each store.
                </p>
              )}
              {error && (
                <div role="alert" className="error">
                  {error}
                </div>
              )}
              <div className="sample-actions">
                <Button type="button" variant="outline" className="secondary" onClick={clearStore}>
                  Cancel
                </Button>
                <Button className="primary" disabled={busy || (!editing && !selectedCompany)}>
                  {editing ? "Save store" : "Create store"}
                </Button>
              </div>
            </form>
          </SheetContent>
        </Sheet>
      )}
      <div className="card">
        <div className="card-title">
          <div>
            <h2>
              Company directory <span className="count">{data.companies.length}</span>
            </h2>
            <p>Store-specific configuration and integration destination.</p>
          </div>
        </div>
        {data.companies.map((company) => (
          <section className="company-section" key={company.id}>
            <h3>{company.name}</h3>
            <div className="table-scroll">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>STORE</TableHead>
                    <TableHead>IDENTIFIER</TableHead>
                    <TableHead>API URL</TableHead>
                    <TableHead>ACTIONS</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {data.stores
                    .filter((store) => store.companyId === company.id)
                    .map((store) => (
                      <TableRow key={store.id}>
                        <TableCell>
                          <strong>{store.name}</strong>
                        </TableCell>
                        <TableCell>{store.id}</TableCell>
                        <TableCell className="preview-cell" title={store.apiUrl ?? ""}>
                          {store.apiUrl ?? "Not configured"}
                        </TableCell>
                        <TableCell>
                          <Button
                            variant="outline"
                            className="secondary"
                            onClick={() => startEdit(store)}
                          >
                            Edit
                          </Button>
                        </TableCell>
                      </TableRow>
                    ))}
                </TableBody>
              </Table>
              {!data.stores.some((store) => store.companyId === company.id) && (
                <p className="company-empty">No stores created yet.</p>
              )}
            </div>
          </section>
        ))}
      </div>
    </>
  );
}
