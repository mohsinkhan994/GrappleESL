import { useState } from "react";
import { Building2, Plus, Store as StoreIcon } from "lucide-react";
import type { Snapshot, Store } from "@/shared/types";

type Props = { data: Snapshot; busy: boolean; mutate: (path: string, method: string, body: object) => Promise<boolean> };
export function CompanyDirectory({ data, busy, mutate }: Props) {
  const [companyName,setCompanyName]=useState("");
  const [companyId,setCompanyId]=useState("");
  const [storeId,setStoreId]=useState("");
  const [storeName,setStoreName]=useState("");
  const [apiUrl,setApiUrl]=useState("");
  const [editing,setEditing]=useState<Store|null>(null);
  const selectedCompany=companyId || data.companies[0]?.id || "";
  const startEdit=(store:Store)=>{setEditing(store);setStoreName(store.name);setApiUrl(store.apiUrl??"");};
  const clearStore=()=>{setEditing(null);setStoreId("");setStoreName("");setApiUrl("");};
  return <>
    <section className="heading"><div><div className="eyebrow">ADMINISTRATION</div><h1>Companies & stores</h1><p>Manage customers, stores and their unique Vusion API endpoints.</p></div></section>
    <div className="admin-grid">
      <form className="card admin-form" onSubmit={async e=>{e.preventDefault();if(await mutate("/api/companies","POST",{name:companyName}))setCompanyName("");}}>
        <div className="card-title"><div><h2>Create company</h2><p>A company can contain multiple stores.</p></div><Building2 size={22}/></div>
        <label>Company name<input required maxLength={200} value={companyName} onChange={e=>setCompanyName(e.target.value)} placeholder="e.g. Grapple F&B"/></label>
        <button className="primary" disabled={busy}><Plus size={18}/> Create company</button>
      </form>
      <form className="card admin-form" onSubmit={async e=>{e.preventDefault();const path=editing?"/api/stores/"+encodeURIComponent(editing.id):"/api/companies/"+encodeURIComponent(selectedCompany)+"/stores";if(await mutate(path,editing?"PUT":"POST",editing?{name:storeName,apiUrl}:{id:storeId,name:storeName,apiUrl}))clearStore();}}>
        <div className="card-title"><div><h2>{editing?"Edit store":"Create store"}</h2><p>The API key is configured centrally on the server.</p></div><StoreIcon size={22}/></div>
        {!editing&&<><label>Company<select required value={selectedCompany} onChange={e=>setCompanyId(e.target.value)}><option value="" disabled>Select company</option>{data.companies.map(company=><option key={company.id} value={company.id}>{company.name}</option>)}</select></label>
        <label>Store identifier<input required pattern="[A-Za-z0-9._-]+" maxLength={120} value={storeId} onChange={e=>setStoreId(e.target.value)} placeholder="e.g. demo-store-a"/></label></>}
        <label>Store name<input required maxLength={200} value={storeName} onChange={e=>setStoreName(e.target.value)} placeholder="Store name"/></label>
        <label>Vusion API URL<input type="url" required maxLength={2048} value={apiUrl} onChange={e=>setApiUrl(e.target.value)} placeholder="https://api-eu.vusion.io/…"/></label>
        <div className="sample-actions">{editing&&<button type="button" className="secondary" onClick={clearStore}>Cancel</button>}<button className="primary" disabled={busy||(!editing&&!selectedCompany)}>{editing?"Save store":"Create store"}</button></div>
      </form>
    </div>
    <div className="card"><div className="card-title"><div><h2>Company directory <span className="count">{data.companies.length}</span></h2><p>Store-specific configuration and integration destination.</p></div></div>
      {data.companies.map(company=><section className="company-section" key={company.id}><h3>{company.name}</h3>
        <div className="table-scroll"><table><thead><tr><th>STORE</th><th>IDENTIFIER</th><th>API URL</th><th>ACTIONS</th></tr></thead><tbody>
          {data.stores.filter(store=>store.companyId===company.id).map(store=><tr key={store.id}><td><strong>{store.name}</strong></td><td>{store.id}</td><td className="preview-cell" title={store.apiUrl??""}>{store.apiUrl??"Not configured"}</td><td><button className="secondary" onClick={()=>startEdit(store)}>Edit</button></td></tr>)}
        </tbody></table>{!data.stores.some(store=>store.companyId===company.id)&&<p className="company-empty">No stores created yet.</p>}</div>
      </section>)}
    </div>
  </>;
}
