import { Table, TableHeader, TableBody, TableRow, TableHead, TableCell } from "@/components/ui/table";
import { Button } from "@/components/ui/button";
import { ClipboardList, FileSpreadsheet, ChevronRight } from "lucide-react";
import type { Audit } from "@/shared/types";
import { fmt } from "@/shared/format";
import { Badge } from "./StatusBadge";

export function AuditTable({ logs, admin, compact = false, navigate, setDetail }: { logs: Audit[]; admin: boolean; compact?: boolean; navigate: (view: string) => void; setDetail: (log: Audit) => void }) {
  return (
    <div className="table-scroll"><Table><TableHeader><TableRow><TableHead>FILE / ACTION</TableHead>{admin&&<TableHead>CUSTOMER</TableHead>}<TableHead>SUBMITTED BY</TableHead><TableHead>PRODUCTS</TableHead><TableHead>STATUS</TableHead><TableHead>DATE & TIME</TableHead><TableHead/></TableRow></TableHeader><TableBody>{logs.map(l=><TableRow key={l.id}><TableCell><div className="filecell"><span className="fileicon"><FileSpreadsheet size={18}/></span><div><strong>{l.filename}</strong><small>{l.source}{l.mode==="mock" ? " · Previous simulation" : ""}</small></div></div></TableCell>{admin&&<TableCell>{l.customer}</TableCell>}<TableCell>{l.actor}</TableCell><TableCell>{l.count}</TableCell><TableCell><Badge status={l.status}/></TableCell><TableCell className="muted">{fmt(l.created)}</TableCell><TableCell><Button variant="ghost" size="icon" className="iconbtn" title="View log details" onClick={()=>setDetail(l)}><ChevronRight size={18}/></Button></TableCell></TableRow>)}</TableBody></Table>{!logs.length&&<div className="empty"><ClipboardList size={32}/><h3>No activity yet</h3><p>{compact?"Your latest submissions will appear here.":"No submissions match the current filters."}</p>{!admin&&<Button variant="outline" className="secondary" onClick={()=>navigate("CSV upload")}>Upload a CSV</Button>}</div>}</div>
  );
}
