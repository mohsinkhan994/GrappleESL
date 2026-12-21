import { Download, Search } from "lucide-react";
import type { Audit,Snapshot } from "@/shared/types";
import { download } from "@/shared/format";
import { AuditTable } from "./AuditTable";

type Props={data:Snapshot;filteredLogs:Audit[];admin:boolean;search:string;setSearch:(value:string)=>void;status:string;setStatus:(value:string)=>void;customer:string;setCustomer:(value:string)=>void;navigate:(view:string)=>void;setDetail:(log:Audit)=>void};
export function ActivityLogs({data,filteredLogs,admin,search,setSearch,status,setStatus,customer,setCustomer,navigate,setDetail}:Props) {
  function exportLogs(){
    const lines=[["Date","Company","User","Account email","Store","Action","File / record","Products","Status","HTTP status","Response","Response body","Mode"],...filteredLogs.map(l=>[l.created,l.customer,l.actor,l.actualUser,l.store??"",l.source,l.filename,String(l.count),l.status,String(l.httpStatus??""),l.response,l.responseBody??"",l.mode??""])];
    download("activity-log.csv",lines.map(row=>row.map(value=>'"'+value.replace(/"/g,'""')+'"').join(",")).join("\r\n"));
  }
  return <><section className="heading"><div><div className="eyebrow">AUDIT & MONITORING</div><h1>Activity logs</h1><p>Track authenticated actions, store updates and integration responses.</p></div><button className="secondary" onClick={exportLogs}><Download size={18}/> Export logs</button></section>
  <div className="card"><div className="card-title"><div><h2>Action history <span className="count">{data.logs.length}</span></h2><p>Records are stored in the Spring Boot database.</p></div></div><div className="filters"><label className="search"><Search size={18}/><input placeholder="Search by file or user..." value={search} onChange={e=>setSearch(e.target.value)}/></label>
    <select value={status} onChange={e=>setStatus(e.target.value)}><option value="all">All statuses</option>{["Accepted","Rejected","Validation failed","Failed","Unknown","Pending","Completed"].map(value=><option key={value}>{value}</option>)}</select>
    <select value={customer} onChange={e=>setCustomer(e.target.value)}><option value="all">All stores</option>{data.stores.map(store=><option key={store.id} value={store.id}>{store.name}</option>)}</select>
  </div><AuditTable logs={filteredLogs} admin={admin} navigate={navigate} setDetail={setDetail}/></div></>;
}
