import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Download, Search, RefreshCw } from "lucide-react";
import type { Audit,Snapshot } from "@/shared/types";
import { download } from "@/shared/format";
import { AuditTable } from "./AuditTable";
import { activityStatus, activityStatuses, rejectionReason } from "./auditStatus";
import { useState } from "react";

type Props={data:Snapshot;filteredLogs:Audit[];admin:boolean;search:string;setSearch:(value:string)=>void;status:string;setStatus:(value:string)=>void;customer:string;setCustomer:(value:string)=>void;navigate:(view:string)=>void;setDetail:(log:Audit)=>void;refreshLogs:()=>Promise<void>};
export function ActivityLogs({data,filteredLogs,admin,search,setSearch,status,setStatus,customer,setCustomer,navigate,setDetail,refreshLogs}:Props) {
  const [refreshing,setRefreshing]=useState(false);
  async function refresh() { setRefreshing(true);try {await refreshLogs();}finally{setRefreshing(false);} }
  function exportLogs(){
    const lines=[["Date","Company","User","Account email","Store","Action","File / record","Submitted products","Status","Total lines","Valid lines","Invalid lines","Ignored lines","Started at","Finished at","Rejection reason","HTTP status","POST receipt","Response body","Mode","Catalogue status","Catalogue note"],...filteredLogs.map(l=>[l.created,l.customer,l.actor,l.actualUser,l.store??"",l.source,l.filename,String(l.count),activityStatus(l),String(l.processing?.records??""),String(l.processing?.valid??""),String(l.processing?.invalid??""),String(l.processing?.ignored??""),l.processing?.startedAt??"",l.processing?.finishedAt??"",rejectionReason(l),String(l.httpStatus??""),l.response,l.responseBody??"",l.mode??"",l.catalogueStatus??"",l.catalogueNote??""])];
    download("activity-log.csv",lines.map(row=>row.map(value=>'"'+value.replace(/"/g,'""')+'"').join(",")).join("\r\n"));
  }
  return <><section className="heading"><div><h1>Activity logs</h1><p>Track CSV uploads, product changes and Vusion integration responses.</p></div><div className="sample-actions"><Button variant="outline" className="secondary" onClick={refresh} disabled={refreshing}><RefreshCw size={16}/>{refreshing?"Refreshing…":"Refresh"}</Button><Button variant="outline" className="secondary" onClick={exportLogs}><Download size={18}/> Export logs</Button></div></section>
  <div className="card"><div className="card-title"><div><h2>Product activity <span className="count">{data.logs.length}</span></h2><p>Audit history for product updates and file submissions.</p></div></div><div className="filters"><label className="search"><Search size={18}/><Input aria-label="Search activity logs" placeholder="Search by file or user..." value={search} onChange={e=>setSearch(e.target.value)}/></label>
    <select aria-label="Filter by status" value={status} onChange={e=>setStatus(e.target.value)}><option value="all">All statuses</option>{activityStatuses.map(value=><option key={value}>{value}</option>)}</select>
    <select aria-label="Filter by store" value={customer} onChange={e=>setCustomer(e.target.value)}><option value="all">All stores</option>{data.stores.map(store=><option key={store.id} value={store.id}>{store.name}</option>)}</select>
  </div><AuditTable logs={filteredLogs} admin={admin} canPublish={data.persona?.role!=="viewer"} navigate={navigate} setDetail={setDetail}/></div></>;
}
