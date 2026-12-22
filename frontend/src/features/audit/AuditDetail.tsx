import { Button } from "@/components/ui/button";
import { useState } from "react";
import { RefreshCw } from "lucide-react";
import { Sheet, SheetContent, SheetHeader, SheetTitle, SheetDescription } from "@/components/ui/sheet";
import type { Audit } from "@/shared/types";
import { api } from "@/shared/api";
import { fmt } from "@/shared/format";
import { Badge } from "./StatusBadge";

type ImportStatus = { correlationId: string; status: string; recordsStatus: string; records: number | null;
  valid: number | null; invalid: number | null; ignored: number | null; created: number | null;
  modified: number | null; deleted: number | null; invalidRecords: string | null };

export function AuditDetail({detail,setDetail}:{detail:Audit;setDetail:(log:Audit|null)=>void}) {
  const [processing,setProcessing]=useState<ImportStatus|null>(null);
  const [checking,setChecking]=useState(false);
  const [error,setError]=useState("");
  const canCheck=detail.mode==="live" && !!detail.responseBody?.includes('"correlationId"');
  async function checkStatus() {
    setChecking(true);setError("");setProcessing(null);
    try { setProcessing(await api<ImportStatus>(`/api/audit/${encodeURIComponent(detail.id)}/vusion-status`)); }
    catch (err) { setError(err instanceof Error ? err.message : "Unable to get Vusion status."); }
    finally { setChecking(false); }
  }
  const values=[["Reference",detail.id],["Company",detail.customer],["Actor",detail.actor],["Account",detail.actualUser],["Store",detail.store??"—"],["Action",detail.source],["Product count",detail.count],["Time",fmt(detail.created)],["API mode",detail.mode??"—"],["HTTP status",detail.httpStatus??"—"],["Result",detail.response]];
  return <Sheet open onOpenChange={open=>{if(!open)setDetail(null);}}><SheetContent className="sheet-panel">
    <SheetHeader><SheetTitle>Action details</SheetTitle><SheetDescription>{detail.filename}</SheetDescription></SheetHeader><div className="sheet-content-body detail"><Badge status={detail.status}/><dl>{values.map(([k,v])=><div key={k}><dt>{k}</dt><dd>{v}</dd></div>)}</dl>{detail.responseBody&&<div className="response-body"><h3>API response body</h3><pre>{detail.responseBody}</pre></div>}
    {canCheck&&<div className="response-body"><h3>Vusion processing result</h3><p className="settings-note">Check whether Vusion finished the import and how many records or items changed.</p><Button variant="outline" className="secondary wide" disabled={checking} onClick={checkStatus}><RefreshCw size={16}/>{checking?"Checking...":"Check Vusion status"}</Button>
      {error&&<p role="alert" className="error">{error}</p>}
      {processing&&<><dl>{[["Correlation ID",processing.correlationId],["Event status",processing.status],["Record status",processing.recordsStatus],["Records",processing.records],["Valid",processing.valid],["Invalid",processing.invalid],["Ignored",processing.ignored],["Items created",processing.created],["Items modified",processing.modified],["Items deleted",processing.deleted]].map(([label,value])=><div key={label}><dt>{label}</dt><dd>{value??"—"}</dd></div>)}</dl>
      {processing.status==="SUCCESS"&&processing.recordsStatus==="FINISHED"&&processing.created===0&&processing.modified===0&&processing.deleted===0&&<p className="settings-note">Vusion finished the import and reported no item changes.</p>}
      {processing.invalidRecords&&<pre>{processing.invalidRecords}</pre>}</>}
    </div>}
    <Button variant="outline" className="secondary wide" onClick={()=>setDetail(null)}>Close</Button></div></SheetContent></Sheet>;
}
