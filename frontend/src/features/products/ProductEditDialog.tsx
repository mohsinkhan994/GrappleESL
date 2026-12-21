import { X } from "lucide-react";
import type { Product } from "@/shared/types";
import { getField,itemCodeColumn } from "@/shared/csv";

type Props={edit:Product;setEdit:(product:Product|null)=>void;outcome:string;setOutcome:(value:string)=>void;busy:boolean;mode:string;submit:(product:Product)=>void};
export function ProductEditDialog({edit,setEdit,outcome,setOutcome,busy,mode,submit}:Props) {
  const headers=Object.keys(edit.data),creating=!edit.code,code=getField(edit.data,itemCodeColumn);
  function publish(){submit(edit);}
  return <div className="modal-back" onClick={()=>setEdit(null)}><form className="modal" onClick={e=>e.stopPropagation()} onSubmit={e=>{e.preventDefault();publish();}}>
    <div className="modal-head"><div><h2>{creating?"Create product":"Edit product"}</h2><p>{creating?"New item":"Item "+edit.code} · {edit.store}</p></div><button type="button" className="iconbtn" aria-label="Close" onClick={()=>setEdit(null)}><X/></button></div>
    <div className="edit-grid">{headers.map(header=><label key={header} className={header==="Allergens"||header==="Gluten Free"?"full":""}>{header}<input required={header===itemCodeColumn} disabled={!creating&&header===itemCodeColumn} value={getField(edit.data,header)} onChange={e=>setEdit({...edit,data:{...edit.data,[header]:e.target.value}})}/></label>)}</div>
    {mode==="mock"&&<label>Mock API response<select value={outcome} onChange={e=>setOutcome(e.target.value)}><option value="accepted">202 · Accepted</option><option value="rejected">422 · Rejected</option></select></label>}
    <div className="modal-actions"><button type="button" className="secondary" onClick={()=>setEdit(null)}>Cancel</button><button className="primary" disabled={busy||!code.trim()}>{mode==="live"?"Publish to Vusion":"Publish change (mock)"}</button></div>
  </form></div>;
}
