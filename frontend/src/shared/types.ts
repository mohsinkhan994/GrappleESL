import type { ProductFields } from "./csv";

export type Persona = { id: string; name: string; email: string; customer: string; store: string; role: "admin" | "customer"; initials: string };
export type Company = {
  id: string; name: string; created: string; updated: string; active: boolean;
  tradeNameArabic: string | null; commercialRegistrationNumber: string | null;
  commercialPermitNumber: string | null; establishmentId: string | null;
  legalForm: string | null; businessActivity: string | null;
  registrationDate: string | null; registrationExpiryDate: string | null; capitalQar: number | null;
  registeredAddress: string | null; contactEmail: string | null; contactPhone: string | null;
};
export type Store = { id: string; companyId: string; company: string; name: string; apiUrl: string | null; created: string };
export type VusionImportStatus = {
  correlationId: string; status: string; recordsStatus: string; records: number | null;
  valid: number | null; invalid: number | null; ignored: number | null; created: number | null;
  modified: number | null; deleted: number | null; invalidRecords: string | null;
  startedAt: string | null; finishedAt: string | null; rejections: {line: number | null; reason: string}[];
};
export type Audit = {
  id: string; store: string | null; companyId: string | null; customer: string; actor: string;
  filename: string; count: number; status: string; created: string; response: string; source: string;
  actualUser: string; httpStatus: number | null; responseBody: string | null; mode: string | null;
  processingStatus: string | null; processing: VusionImportStatus | null;
  processingCheckedAt: string | null; processingCheckError: string | null;
};
export type Product = { store: string; code: string; data: ProductFields; updated: string };
export type Submission = { id: string; status: string; message: string; httpStatus: number | null; responseBody: string | null; mode: string };
export type Snapshot = { persona: Persona | null; companies: Company[]; stores: Store[]; products: Product[]; logs: Audit[]; mode: string };
