import { X } from "lucide-react";
import type { Audit } from "@/shared/types";
import { fmt } from "@/shared/format";
import { Badge } from "./StatusBadge";

export function AuditDetail({detail,setDetail}:{detail:Audit;setDetail:(log:Audit|null)=>void}) {
  const values=[["Reference",detail.id],["Company",detail.customer],["Actor",detail.actor],["Account",detail.actualUser],["Store",detail.store??"—"],["Action",detail.source],["Product count",detail.count],["Time",fmt(detail.created)],["API mode",detail.mode??"—"],["HTTP status",detail.httpStatus??"—"],["Result",detail.response]];
  return <div className="modal-back" onClick={()=>setDetail(null)}><div className="modal detail" onClick={e=>e.stopPropagation()}><div className="modal-head"><div><h2>Action details</h2><p>{detail.filename}</p></div><button className="iconbtn" onClick={()=>setDetail(null)}><X/></button></div><Badge status={detail.status}/><dl>{values.map(([k,v])=><div key={k}><dt>{k}</dt><dd>{v}</dd></div>)}</dl>{detail.responseBody&&<div className="response-body"><h3>API response body</h3><pre>{detail.responseBody}</pre></div>}<button className="secondary wide" onClick={()=>setDetail(null)}>Close</button></div></div>;
}
