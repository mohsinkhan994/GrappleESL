import type { RefObject } from "react";
import { Upload, Download, FileSpreadsheet, X, CircleAlert, CheckCircle2 } from "lucide-react";
import type { Store } from "@/shared/types";
import type { ParsedCSV } from "@/shared/csv";

type Props = {
  stores: Store[]; storeId: string; setStoreId: (id:string)=>void; mode:string;
  inputRef: RefObject<HTMLInputElement|null>; drag:boolean; setDrag:(v:boolean)=>void;
  selectFile:(file?:File)=>void; file:File|null; validation:string; preview:ParsedCSV|null;
  clearFile:()=>void; outcome:string; setOutcome:(value:string)=>void; busy:boolean; submit:()=>void;
};
export function CsvUpload({stores,storeId,setStoreId,mode,inputRef,drag,setDrag,selectFile,file,validation,preview,clearFile,outcome,setOutcome,busy,submit}:Props) {
  const rows=preview?.rows??[], headers=preview?.headers??[];
  const store=stores.find(item=>item.id===storeId);
  return <>
    <section className="heading"><div><div className="eyebrow">PRODUCT INTEGRATION</div><h1>Upload CSV</h1><p>Import product fields and submit the original file to the selected store.</p></div>
      <div className="sample-actions"><a className="secondary" href="/sample-menu.csv" download><Download size={18}/> Sample CSV</a><a className="secondary" href="/sample-menu-extended.csv" download><Download size={18}/> Extended sample</a></div>
    </section>
    <div className="upload-grid">
      <div className="card upload-card"><div className="card-title"><div><h2>Choose your file</h2><p>Upload a CSV with an item code and any product fields.</p></div></div>
        <div className={"drop "+(drag?"drag":"")} onDragOver={e=>{e.preventDefault();setDrag(true)}} onDragLeave={()=>setDrag(false)} onDrop={e=>{e.preventDefault();setDrag(false);selectFile(e.dataTransfer.files[0]);}}>
          <div className="drop-icon"><Upload size={29}/></div><h3>Drag and drop your CSV here</h3><p>CSV format · up to 2 MB</p>
          <button className="secondary" onClick={()=>inputRef.current?.click()}>Browse files</button>
          <input type="file" accept=".csv,text/csv" ref={inputRef} onChange={e=>{selectFile(e.target.files?.[0]);e.target.value="";}} hidden/>
        </div>
        {file&&<div className="selected"><FileSpreadsheet size={24}/><div><strong>{file.name}</strong><small>{validation||rows.length+" products ready for review"}</small></div><button className="iconbtn" aria-label="Remove file" onClick={clearFile}><X size={19}/></button></div>}
        {validation&&<div className="error"><CircleAlert size={18}/>{validation}</div>}
        {rows.length>0&&<div className="valid"><CheckCircle2 size={18}/> Structure validated · {rows.length} products · {headers.length} fields</div>}
      </div>
      <div className="card settings"><div className="card-title"><div><h2>Submission settings</h2><p>{mode==="live"?"Live Vusion API":"Simulated Vusion API"}</p></div></div>
        <label>Target store</label><select value={storeId} onChange={e=>setStoreId(e.target.value)}><option value="" disabled>Select store</option>{stores.map(item=><option key={item.id} value={item.id}>{item.company} — {item.name}</option>)}</select>
        <label>Store API URL</label><div className="readonly url-value">{store?.apiUrl??"Not configured"}</div>
        {mode==="mock"&&<><label>Mock API response</label><select value={outcome} onChange={e=>setOutcome(e.target.value)}><option value="accepted">202 · Accepted</option><option value="rejected">422 · Rejected</option></select></>}
        <p className="settings-note">The shared API key is configured on the backend. The response is recorded in the audit log.</p>
        <button className="primary wide" disabled={busy||!file||!storeId} onClick={submit}><Upload size={18}/>{busy?"Submitting...":mode==="live"?"Submit to Vusion":"Submit to Vusion (mock)"}</button>
      </div>
    </div>
    {rows.length>0&&<div className="card preview"><div className="card-title"><div><h2>File preview <span className="count">{rows.length}</span></h2><p>First {Math.min(rows.length,10)} product rows. Columns are detected from the CSV header.</p></div></div><div className="table-scroll"><table><thead><tr>{headers.map(c=><th key={c}>{c}</th>)}</tr></thead><tbody>{rows.slice(0,10).map((row,i)=><tr key={i}>{row.map((c,j)=><td key={j} className="preview-cell" title={c}>{c||"—"}</td>)}</tr>)}</tbody></table></div></div>}
  </>;
}
