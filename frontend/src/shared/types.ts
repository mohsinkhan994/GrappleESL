import type { ProductFields } from "./csv";

export type Persona = { id: string; name: string; email: string; customer: string; store: string; role: "admin" | "customer"; initials: string };
export type Company = { id: string; name: string; created: string };
export type Store = { id: string; companyId: string; company: string; name: string; apiUrl: string | null; created: string };
export type Audit = {
  id: string; store: string | null; companyId: string | null; customer: string; actor: string;
  filename: string; count: number; status: string; created: string; response: string; source: string;
  actualUser: string; httpStatus: number | null; responseBody: string | null; mode: string | null;
};
export type Product = { store: string; code: string; data: ProductFields; updated: string };
export type Submission = { id: string; status: string; message: string; httpStatus: number | null; responseBody: string | null; mode: string };
export type Snapshot = { persona: Persona | null; companies: Company[]; stores: Store[]; products: Product[]; logs: Audit[]; mode: string };
