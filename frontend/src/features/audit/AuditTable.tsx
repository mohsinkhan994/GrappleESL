import { ClipboardList, FileSpreadsheet, ChevronRight } from "lucide-react";
import type { Audit } from "@/shared/types";
import { fmt } from "@/shared/format";
import { Badge } from "./StatusBadge";

export function AuditTable({ logs, admin, compact = false, navigate, setDetail }: { logs: Audit[]; admin: boolean; compact?: boolean; navigate: (view: string) => void; setDetail: (log: Audit) => void }) {
  return (
    <div className="table-scroll"><table><thead><tr><th>FILE / ACTION</th>{admin&&<th>CUSTOMER</th>}<th>SUBMITTED BY</th><th>PRODUCTS</th><th>STATUS</th><th>DATE & TIME</th><th/></tr></thead><tbody>{logs.map(l=><tr key={l.id}><td><div className="filecell"><span className="fileicon"><FileSpreadsheet size={18}/></span><div><strong>{l.filename}</strong><small>{l.source}</small></div></div></td>{admin&&<td>{l.customer}</td>}<td>{l.actor}</td><td>{l.count}</td><td><Badge status={l.status}/></td><td className="muted">{fmt(l.created)}</td><td><button className="iconbtn" title="View log details" onClick={()=>setDetail(l)}><ChevronRight size={18}/></button></td></tr>)}</tbody></table>{!logs.length&&<div className="empty"><ClipboardList size={32}/><h3>No activity yet</h3><p>{compact?"Your latest submissions will appear here.":"No submissions match the current filters."}</p>{!admin&&<button className="secondary" onClick={()=>navigate("CSV upload")}>Upload a CSV</button>}</div>}</div>
  );
}
