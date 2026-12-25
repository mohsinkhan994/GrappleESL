import { useLanguage } from "@/shared/i18n/LanguageProvider";
import {
  Sheet,
  SheetContent,
  SheetHeader,
  SheetTitle,
  SheetDescription,
} from "@/components/ui/sheet";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
  DialogDescription,
} from "@/components/ui/dialog";
import { Badge } from "@/components/ui/badge";
import {
  Table,
  TableHeader,
  TableBody,
  TableRow,
  TableHead,
  TableCell,
} from "@/components/ui/table";
import { Textarea } from "@/components/ui/textarea";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { useState } from "react";
import { Building2, CircleCheck, Eye, Pencil, Plus, Search, X } from "lucide-react";
import type { Company, Snapshot } from "@/shared/types";
import { fmt } from "@/shared/format";

const registrationFields = [
  { key: "name", label: "Trade name (English)", max: 200, required: true },
  { key: "tradeNameArabic", label: "Trade name (Arabic)", max: 200 },
  { key: "commercialRegistrationNumber", label: "Commercial registration (CR) number", max: 50 },
  { key: "commercialPermitNumber", label: "Commercial permit / licence number", max: 50 },
  { key: "establishmentId", label: "Establishment registration number", max: 50 },
  { key: "legalForm", label: "Legal form", max: 100 },
  { key: "registrationDate", label: "CR registration date", type: "date" },
  { key: "registrationExpiryDate", label: "CR expiry date", type: "date" },
  { key: "capitalQar", label: "Registered capital (QAR)", type: "number" },
  { key: "businessActivity", label: "Registered business activities", max: 500, wide: true },
] as const;
const contactFields = [
  { key: "registeredAddress", label: "Registered address", max: 500, wide: true },
  { key: "contactEmail", label: "Company email", type: "email", max: 254 },
  { key: "contactPhone", label: "Company phone", type: "tel", max: 40 },
] as const;
const fields = [...registrationFields, ...contactFields];
type Field = (typeof fields)[number];
type FieldKey = Field["key"];
type FormValues = Record<FieldKey, string>;
type Mutation = (path: string, method: string, body: object) => Promise<boolean>;

function initialValues(company: Company | null): FormValues {
  return Object.fromEntries(
    fields.map(({ key }) => [key, String(company?.[key] ?? "")]),
  ) as FormValues;
}

function companyStatus(company: Company) {
  return company.registrationStatus === "pending"
    ? "pending"
    : company.registrationStatus === "rejected"
      ? "rejected"
      : company.registrationStatus === "released"
        ? "released"
        : company.active
          ? "active"
          : "suspended";
}
function CompanyStatus({ company }: { company: Company }) {
  const { t } = useLanguage();
  const status = companyStatus(company);
  const labels = {
    pending: "Pending approval",
    rejected: "Rejected",
    released: "Released",
    active: "Approved / active",
    suspended: "Suspended",
  };
  return (
    <Badge
      variant="outline"
      className={`badge ${status === "active" ? "green" : status === "pending" ? "orange" : "red"}`}
    >
      <span />
      {t(labels[status])}
    </Badge>
  );
}

function CompanyForm({
  company,
  busy,
  mutate,
  close,
  error,
}: {
  company: Company | null;
  busy: boolean;
  mutate: Mutation;
  close: () => void;
  error: string;
}) {
  const { t } = useLanguage();
  const [values, setValues] = useState(() => initialValues(company));
  async function save(event: React.FormEvent) {
    event.preventDefault();
    const payload = Object.fromEntries(fields.map(({ key }) => [key, values[key].trim() || null]));
    const path = company ? `/api/companies/${encodeURIComponent(company.id)}` : "/api/companies";
    if (await mutate(path, company ? "PUT" : "POST", payload)) close();
  }
  function input(field: Field) {
    const type = "type" in field ? field.type : "text";
    return (
      <label key={field.key} className={"wide" in field ? "full" : ""}>
        {t(field.label)}
        {"required" in field && <span className="required-mark"> *</span>}
        {"wide" in field ? (
          <Textarea
            maxLength={field.max}
            rows={2}
            value={values[field.key]}
            onChange={(event) => setValues({ ...values, [field.key]: event.target.value })}
          />
        ) : (
          <Input
            type={type}
            required={"required" in field}
            maxLength={"max" in field ? field.max : undefined}
            min={
              type === "number"
                ? 0
                : field.key === "registrationExpiryDate"
                  ? values.registrationDate || undefined
                  : undefined
            }
            step={type === "number" ? "0.01" : undefined}
            dir={field.key === "tradeNameArabic" ? "rtl" : undefined}
            list={field.key === "legalForm" ? "company-legal-forms" : undefined}
            value={values[field.key]}
            onChange={(event) => setValues({ ...values, [field.key]: event.target.value })}
          />
        )}
      </label>
    );
  }
  return (
    <Sheet
      open
      onOpenChange={(open) => {
        if (!open) close();
      }}
    >
      <SheetContent className="sheet-panel">
        <SheetHeader>
          <SheetTitle>{company ? t("Edit company") : t("Register company")}</SheetTitle>
          <SheetDescription>
            {t("Enter the details from the company’s Qatar registration records.")}
          </SheetDescription>
        </SheetHeader>
        <form className="sheet-content-body" onSubmit={save}>
          <h3 className="company-form-heading">{t("Commercial registration")}</h3>
          <div className="edit-grid">{registrationFields.map(input)}</div>
          <datalist id="company-legal-forms">
            <option value="Limited liability company (W.L.L.)" />
            <option value="Sole establishment" />
            <option value="General partnership" />
            <option value="Limited partnership" />
            <option value="Private shareholding company" />
            <option value="Public shareholding company" />
            <option value="Foreign company branch" />
          </datalist>
          <h3 className="company-form-heading">{t("Address and contact details")}</h3>
          <div className="edit-grid">{contactFields.map(input)}</div>
          <p className="settings-note">
            {t(
              "The trade name is required. Registration details can be completed during onboarding.",
            )}
          </p>
          {error && (
            <div role="alert" className="error">
              {t(error)}
            </div>
          )}
          <div className="modal-actions">
            <Button type="button" variant="outline" className="secondary" onClick={close}>
              {t("Cancel")}
            </Button>
            <Button className="primary" disabled={busy}>
              {busy ? t("Saving…") : company ? t("Save changes") : t("Register company")}
            </Button>
          </div>
        </form>
      </SheetContent>
    </Sheet>
  );
}

function CompanyDetails({
  company,
  data,
  close,
}: {
  company: Company;
  data: Snapshot;
  close: () => void;
}) {
  const { t, language } = useLanguage();
  const stores = data.stores.filter((store) => store.companyId === company.id);
  return (
    <Sheet
      open
      onOpenChange={(open) => {
        if (!open) close();
      }}
    >
      <SheetContent className="sheet-panel">
        <SheetHeader>
          <SheetTitle>{company.name}</SheetTitle>
          <SheetDescription>{t("Company registration details")}</SheetDescription>
        </SheetHeader>
        <div className="sheet-content-body detail">
          <CompanyStatus company={company} />
          <dl>
            {fields.map(({ key, label }) => (
              <div key={key}>
                <dt>{t(label)}</dt>
                <dd>{company[key] ?? "—"}</dd>
              </div>
            ))}
            <div>
              <dt>{t("Created")}</dt>
              <dd>{fmt(company.created, language)}</dd>
            </div>
            <div>
              <dt>{t("Last updated")}</dt>
              <dd>{fmt(company.updated, language)}</dd>
            </div>
          </dl>
          <h3 className="company-form-heading">{t("{count} stores", { count: stores.length })}</h3>
          {stores.length ? (
            <ul className="company-store-list">
              {stores.map((store) => (
                <li key={store.id}>
                  <strong>{store.name}</strong>
                  <small>{store.id}</small>
                </li>
              ))}
            </ul>
          ) : (
            <p className="settings-note">{t("No stores registered.")}</p>
          )}
          <Button variant="outline" className="secondary wide" onClick={close}>
            {t("Close")}
          </Button>
        </div>
      </SheetContent>
    </Sheet>
  );
}

export function CompanyManagement({
  data,
  busy,
  mutate,
  error,
}: {
  data: Snapshot;
  busy: boolean;
  mutate: Mutation;
  error: string;
}) {
  const { t } = useLanguage();
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("all");
  const [form, setForm] = useState<{ company: Company | null } | null>(null);
  const [viewId, setViewId] = useState<string | null>(null);
  const [statusCompany, setStatusCompany] = useState<Company | null>(null);
  const [success, setSuccess] = useState("");
  const [review, setReview] = useState<{
    company: Company;
    decision: "approved" | "rejected" | "released";
  } | null>(null);
  const pending = data.companies.filter(
    (company) => company.registrationStatus === "pending",
  ).length;
  const active = data.companies.filter((company) => company.active).length;
  const filtered = data.companies.filter(
    (company) =>
      (status === "all" || companyStatus(company) === status) &&
      [
        company.name,
        company.tradeNameArabic,
        company.commercialRegistrationNumber,
        company.legalForm,
      ].some((value) => value?.toLowerCase().includes(search.trim().toLowerCase())),
  );
  const viewed = data.companies.find((company) => company.id === viewId);
  async function toggleStatus() {
    if (!statusCompany) return;
    const next = !statusCompany.active;
    if (
      await mutate(`/api/companies/${encodeURIComponent(statusCompany.id)}/status`, "PATCH", {
        active: next,
      })
    ) {
      setSuccess(
        t(next ? "{name} activated." : "{name} deactivated.", { name: statusCompany.name }),
      );
      setStatusCompany(null);
    }
  }
  async function submitReview() {
    if (!review) return;
    if (
      await mutate(`/api/companies/${encodeURIComponent(review.company.id)}/review`, "PATCH", {
        decision: review.decision,
      })
    ) {
      const messages = {
        approved: "{name} registration approved.",
        rejected: "{name} registration rejected.",
        released: "{name} registration released.",
      };
      setSuccess(t(messages[review.decision], { name: review.company.name }));
      setReview(null);
    }
  }
  return (
    <>
      <section className="heading">
        <div>
          <h1>{t("Companies")}</h1>
          <p>{t("Register companies, manage their details and control access to GrappleESL.")}</p>
        </div>
        <Button
          className="primary"
          onClick={() => {
            setForm({ company: null });
            setSuccess("");
          }}
        >
          <Plus size={19} /> {t("Register company")}
        </Button>
      </section>
      {success && (
        <div className="notice success">
          <CircleCheck size={19} />
          <div>{t(success)}</div>
          <Button
            variant="ghost"
            size="icon"
            className="iconbtn"
            onClick={() => setSuccess("")}
            aria-label={t("Dismiss")}
          >
            <X size={17} />
          </Button>
        </div>
      )}
      <div className="company-summary">
        <div>
          <small>{t("Total companies")}</small>
          <strong>{data.companies.length}</strong>
        </div>
        <div>
          <small>{t("Active")}</small>
          <strong>{active}</strong>
        </div>
        <div>
          <small>{t("Pending approval")}</small>
          <strong>{pending}</strong>
        </div>
      </div>
      <section className="card">
        <div className="card-title">
          <div>
            <h2>
              {t("Company directory")} <span className="count">{filtered.length}</span>
            </h2>
            <p>{t("Commercial registration and access status")}</p>
          </div>
        </div>
        <div className="filters">
          <label className="search">
            <Search size={18} />
            <Input
              aria-label={t("Search companies")}
              placeholder={t("Search name or CR number…")}
              value={search}
              onChange={(event) => setSearch(event.target.value)}
            />
          </label>
          <select
            aria-label={t("Company status")}
            value={status}
            onChange={(event) => setStatus(event.target.value)}
          >
            <option value="all">{t("All statuses")}</option>
            <option value="active">{t("Active")}</option>
            <option value="pending">{t("Pending approval")}</option>
            <option value="rejected">{t("Rejected")}</option>
            <option value="released">{t("Released")}</option>
            <option value="suspended">{t("Suspended")}</option>
          </select>
        </div>
        <div className="table-scroll">
          <Table>
            <TableHeader>
              <TableRow>
                <TableHead>{t("COMPANY")}</TableHead>
                <TableHead>{t("CR NUMBER")}</TableHead>
                <TableHead>{t("LEGAL FORM")}</TableHead>
                <TableHead>{t("STORES")}</TableHead>
                <TableHead>{t("STATUS")}</TableHead>
                <TableHead>{t("ACTIONS")}</TableHead>
              </TableRow>
            </TableHeader>
            <TableBody>
              {filtered.map((company) => (
                <TableRow key={company.id}>
                  <TableCell>
                    <div className="filecell">
                      <span className="fileicon">
                        <Building2 size={18} />
                      </span>
                      <div>
                        <strong>{company.name}</strong>
                        {company.tradeNameArabic && (
                          <small dir="auto">{company.tradeNameArabic}</small>
                        )}
                      </div>
                    </div>
                  </TableCell>
                  <TableCell>{company.commercialRegistrationNumber ?? "—"}</TableCell>
                  <TableCell className="preview-cell">{company.legalForm ?? "—"}</TableCell>
                  <TableCell>
                    {data.stores.filter((store) => store.companyId === company.id).length}
                  </TableCell>
                  <TableCell>
                    <CompanyStatus company={company} />
                  </TableCell>
                  <TableCell>
                    <div className="company-actions">
                      <Button
                        variant="ghost"
                        size="icon"
                        className="iconbtn"
                        title={t("View company")}
                        aria-label={t("View {name}", { name: company.name })}
                        onClick={() => setViewId(company.id)}
                      >
                        <Eye size={18} />
                      </Button>
                      {company.registrationStatus !== "released" && (
                        <Button
                          variant="ghost"
                          size="icon"
                          className="iconbtn"
                          title={t("Edit company")}
                          aria-label={t("Edit {name}", { name: company.name })}
                          onClick={() => {
                            setForm({ company });
                            setSuccess("");
                          }}
                        >
                          <Pencil size={17} />
                        </Button>
                      )}
                      {company.registrationStatus === "pending" ? (
                        <>
                          <Button
                            className="primary"
                            disabled={busy}
                            onClick={() => setReview({ company, decision: "approved" })}
                          >
                            {t("Approve")}
                          </Button>
                          <Button
                            variant="outline"
                            className="secondary"
                            disabled={busy}
                            onClick={() => setReview({ company, decision: "rejected" })}
                          >
                            {t("Reject")}
                          </Button>
                        </>
                      ) : company.registrationStatus === "rejected" ? (
                        <Button
                          variant="outline"
                          className="secondary"
                          disabled={busy}
                          onClick={() => setReview({ company, decision: "released" })}
                        >
                          {t("Release registration")}
                        </Button>
                      ) : (
                        company.registrationStatus === "approved" && (
                          <Button
                            variant="outline"
                            className="secondary"
                            disabled={busy}
                            onClick={() => setStatusCompany(company)}
                          >
                            {company.active ? t("Suspend") : t("Activate")}
                          </Button>
                        )
                      )}
                    </div>
                  </TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
          {!filtered.length && (
            <div className="empty">
              <Building2 size={32} />
              <h3>{t("No companies found")}</h3>
              <p>{t("Adjust your search or register a company.")}</p>
            </div>
          )}
        </div>
      </section>
      {form && (
        <CompanyForm
          key={form.company?.id ?? "new"}
          company={form.company}
          busy={busy}
          error={error}
          mutate={async (path, method, payload) => {
            const saved = await mutate(path, method, payload);
            if (saved)
              setSuccess(form.company ? "Company details updated." : "Company registered.");
            return saved;
          }}
          close={() => setForm(null)}
        />
      )}
      {viewed && <CompanyDetails company={viewed} data={data} close={() => setViewId(null)} />}
      {review && (
        <Dialog
          open
          onOpenChange={(open) => {
            if (!open) setReview(null);
          }}
        >
          <DialogContent>
            <DialogHeader>
              <DialogTitle>
                {review.decision === "approved"
                  ? t("Approve registration")
                  : review.decision === "released"
                    ? t("Release registration")
                    : t("Reject registration")}
              </DialogTitle>
              <DialogDescription>
                {review.company.name} {t("· CR")} {review.company.commercialRegistrationNumber}
              </DialogDescription>
            </DialogHeader>
            <p>
              {review.decision === "approved"
                ? t("The company administrator will be able to sign in and manage this company.")
                : review.decision === "released"
                  ? t(
                      "The rejected application and old account will be kept as history. Its company name, CR number and email will be available for a new registration with fresh credentials. A new approval will be required.",
                    )
                  : t(
                      "The company registration will be rejected and the applicant will be unable to sign in.",
                    )}
            </p>
            {error && (
              <div className="error" role="alert">
                {t(error)}
              </div>
            )}
            <div className="modal-actions">
              <Button variant="outline" onClick={() => setReview(null)}>
                {t("Cancel")}
              </Button>
              <Button className="primary" disabled={busy} onClick={submitReview}>
                {review.decision === "approved"
                  ? t("Approve")
                  : review.decision === "released"
                    ? t("Release")
                    : t("Reject")}
              </Button>
            </div>
          </DialogContent>
        </Dialog>
      )}
      {statusCompany && (
        <Dialog
          open
          onOpenChange={(open) => {
            if (!open) setStatusCompany(null);
          }}
        >
          <DialogContent>
            <DialogHeader>
              <DialogTitle>
                {t(statusCompany.active ? "Deactivate company" : "Activate company")}
              </DialogTitle>
              <DialogDescription>{statusCompany.name}</DialogDescription>
            </DialogHeader>
            <p>
              {statusCompany.active
                ? t(
                    "Customer sessions will be revoked and new product publishing will be suspended for this company.",
                  )
                : t("Company users can sign in and publish products again.")}
            </p>
            {error && (
              <div role="alert" className="error">
                {t(error)}
              </div>
            )}
            <div className="modal-actions">
              <Button
                variant="outline"
                className="secondary"
                onClick={() => setStatusCompany(null)}
              >
                {t("Cancel")}
              </Button>
              <Button className="primary" disabled={busy} onClick={toggleStatus}>
                {statusCompany.active ? t("Deactivate") : t("Activate")}
              </Button>
            </div>
          </DialogContent>
        </Dialog>
      )}
    </>
  );
}
