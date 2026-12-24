import type { ProductFields } from "./csv";

export type Persona = {
  id: string;
  name: string;
  email: string;
  customer: string;
  store: string;
  role: Role;
  initials: string;
};
export type Role = "admin" | "company_admin" | "store_manager" | "customer" | "viewer";
export const roleNames: Record<Role, string> = {
  admin: "Super Admin",
  company_admin: "Company Admin",
  store_manager: "Store Manager",
  customer: "Store Operator",
  viewer: "Viewer",
};
export type Member = {
  id: string;
  name: string;
  email: string;
  role: Role;
  companyId: string | null;
  storeId: string | null;
  disabled: boolean;
};
export type Company = {
  id: string;
  name: string;
  created: string;
  updated: string;
  active: boolean;
  registrationStatus: "pending" | "approved" | "rejected" | "released";
  tradeNameArabic: string | null;
  commercialRegistrationNumber: string | null;
  commercialPermitNumber: string | null;
  establishmentId: string | null;
  legalForm: string | null;
  businessActivity: string | null;
  registrationDate: string | null;
  registrationExpiryDate: string | null;
  capitalQar: number | null;
  registeredAddress: string | null;
  contactEmail: string | null;
  contactPhone: string | null;
};
export type Store = {
  id: string;
  companyId: string;
  company: string;
  name: string;
  apiUrl: string | null;
  created: string;
};
export type VusionImportStatus = {
  correlationId: string;
  status: string;
  recordsStatus: string;
  records: number | null;
  valid: number | null;
  invalid: number | null;
  ignored: number | null;
  created: number | null;
  modified: number | null;
  deleted: number | null;
  invalidRecords: string | null;
  startedAt: string | null;
  finishedAt: string | null;
  rejections: { line: number | null; reason: string }[];
};
export type Audit = {
  id: string;
  store: string | null;
  companyId: string | null;
  customer: string;
  actor: string;
  filename: string;
  count: number;
  status: string;
  created: string;
  response: string;
  source: string;
  actualUser: string;
  httpStatus: number | null;
  responseBody: string | null;
  mode: string | null;
  processingStatus: string | null;
  processing: VusionImportStatus | null;
  processingCheckedAt: string | null;
  processingCheckError: string | null;
  catalogueStatus: "pending" | "applied" | "unchanged" | "review" | "released" | null;
  catalogueNote: string | null;
};
export type Product = { store: string; code: string; data: ProductFields; updated: string };
export type Submission = {
  id: string;
  status: string;
  message: string;
  httpStatus: number | null;
  responseBody: string | null;
  mode: string;
};
export type Snapshot = {
  persona: Persona | null;
  companies: Company[];
  stores: Store[];
  mode: string;
};

export type PageResult<T> = { items: T[]; total: number; page: number; size: number };
export type CatalogueMetadata = { total: number; columns: string[] };
export type OpenSubmission = {
  id: string;
  store: string | null;
  status: string;
  processingStatus: string | null;
  catalogueStatus: Audit["catalogueStatus"];
};
export type AuditMonitor = {
  catalogueRevision: number;
  open: OpenSubmission[];
  notice: Audit | null;
  detail: Audit | null;
};
export type OverviewSummary = {
  totalProducts: number;
  totals: { submissions: number; successful: number; pending: number; failures: number };
  days: { date: string; count: number }[];
  recent: Audit[];
};

export type CsvPreview = { headers: string[]; rows: string[][]; count: number };
