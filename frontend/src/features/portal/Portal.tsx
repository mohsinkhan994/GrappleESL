import { useEffect,useRef,useState } from "react";
import { Activity,CheckCircle2,ChevronDown,ChevronRight,CircleAlert,ClipboardList,LayoutDashboard,LogOut,Monitor,Package,Upload,X,Menu,Building2 } from "lucide-react";
import { validateCSV,type ParsedCSV } from "@/shared/csv";
import { api,ApiError } from "@/shared/api";
import type { Snapshot,Product,Audit,Submission } from "@/shared/types";
import { LoginForm } from "@/features/auth/LoginForm";
import { Overview } from "@/features/dashboard/Overview";
import { ProductCatalogue } from "@/features/products/ProductCatalogue";
import { ProductEditDialog } from "@/features/products/ProductEditDialog";
import { CsvUpload } from "@/features/uploads/CsvUpload";
import { ActivityLogs } from "@/features/audit/ActivityLogs";
import { AuditDetail } from "@/features/audit/AuditDetail";
import { CompanyDirectory } from "@/features/admin/CompanyDirectory";

const empty:Snapshot={persona:null,companies:[],stores:[],products:[],logs:[],mode:"mock"};
const views=[{name:"Overview",icon:LayoutDashboard},{name:"Companies & stores",icon:Building2},{name:"Products",icon:Package},{name:"CSV upload",icon:Upload},{name:"Activity logs",icon:ClipboardList}];

export default function Portal() {
  const [data,setData]=useState<Snapshot>(empty),[loading,setLoading]=useState(true),[busy,setBusy]=useState(false),[error,setError]=useState("");
  const [view,setView]=useState("Overview"),[search,setSearch]=useState(""),[storeFilter,setStoreFilter]=useState("all"),[status,setStatus]=useState("all"),[mobile,setMobile]=useState(false),[targetStore,setTargetStore]=useState("");
  const [file,setFile]=useState<File|null>(null),[preview,setPreview]=useState<ParsedCSV|null>(null),[validation,setValidation]=useState(""),[outcome,setOutcome]=useState("accepted"),[edit,setEdit]=useState<Product|null>(null),[detail,setDetail]=useState<Audit|null>(null),[notice,setNotice]=useState<Submission>(),[drag,setDrag]=useState(false);
  const inputRef=useRef<HTMLInputElement>(null);
  const p=data.persona,admin=p?.role==="admin";

  async function refresh() {
    const snapshot=await api<Snapshot>("/api/workspace");
    setData(snapshot);
    setTargetStore(previous=>snapshot.stores.some(store=>store.id===previous)?previous:snapshot.persona?.store||snapshot.stores[0]?.id||"");
  }
  function report(error:unknown) {
    if(error instanceof ApiError&&error.status===401)setData(empty);
    setError(error instanceof Error?error.message:"Request failed");
  }
  useEffect(()=>{refresh().catch(error=>{if(!(error instanceof ApiError&&error.status===401))report(error);}).finally(()=>setLoading(false));},[]);
  function navigate(next:string){setView(next);setSearch("");setStatus("all");setStoreFilter("all");setMobile(false);setError("");}
  function clearFile(){setFile(null);setPreview(null);setValidation("");}
  async function login(email:string,password:string){
    setBusy(true);setError("");
    try{await api("/api/auth/login",{method:"POST",body:JSON.stringify({email,password})});await refresh();navigate("Overview");setNotice(undefined);clearFile();setOutcome("accepted");}
    catch(error){report(error);}finally{setBusy(false);}
  }
  async function logout(){
    setBusy(true);setError("");
    try{await api("/api/auth/logout",{method:"POST"});}catch(error){if(!(error instanceof ApiError&&error.status===401))report(error);}
    finally{setData(empty);setNotice(undefined);setTargetStore("");setEdit(null);setDetail(null);clearFile();navigate("Overview");setBusy(false);}
  }
  async function selectFile(selected?:File){
    if(!selected)return;setNotice(undefined);setPreview(null);setValidation("");
    if(!selected.name.toLowerCase().endsWith(".csv")){setFile(null);setValidation("Please choose a .csv file.");return;}
    if(selected.size>2_000_000){setFile(null);setValidation("File exceeds the 2 MB limit.");return;}
    setFile(selected);
    try{setPreview(validateCSV(await selected.text()));}catch(error){setValidation(error instanceof Error?error.message:"Invalid CSV");}
  }
  async function submit(selected:File,storeId:string){
    setBusy(true);setError("");setNotice(undefined);
    try {
      const body=new FormData();body.append("file",selected);body.append("outcome",outcome);
      const result=await api<Submission>("/api/stores/"+encodeURIComponent(storeId)+"/products/import",{method:"POST",body});
      await refresh();setNotice(result);
    } catch(error){report(error);}finally{setBusy(false);}
  }
  async function publishProduct(product:Product){
    setBusy(true);setError("");setNotice(undefined);
    try {
      const base="/api/stores/"+encodeURIComponent(product.store)+"/products";
      const result=await api<Submission>(product.code?base+"/"+encodeURIComponent(product.code):base,{method:product.code?"PUT":"POST",body:JSON.stringify({fields:product.data,outcome})});
      await refresh();setNotice(result);setEdit(null);
    } catch(error){report(error);}finally{setBusy(false);}
  }
  async function mutate(path:string,method:string,body:object){
    setBusy(true);setError("");
    try{await api(path,{method,body:JSON.stringify(body)});await refresh();return true;}catch(error){report(error);return false;}finally{setBusy(false);}
  }
  const filteredLogs=data.logs.filter(log=>(status==="all"||log.status===status)&&(storeFilter==="all"||log.store===storeFilter)&&[log.filename,log.actor,log.customer,log.store??"",log.source].some(value=>value.toLowerCase().includes(search.toLowerCase())));
  const filteredProducts=data.products.filter(product=>(storeFilter==="all"||product.store===storeFilter)&&[product.code,product.store,...Object.values(product.data)].some(value=>value.toLowerCase().includes(search.toLowerCase())));
  if(loading)return <div className="loading"><Monitor size={34}/> Loading GrappleESL…</div>;
  if(!p)return <LoginForm error={error} busy={busy} login={login}/>;
  return <div className="shell">
    {mobile&&<div className="shade" onClick={()=>setMobile(false)}/>}
    <aside className={mobile?"sidebar open":"sidebar"}><div className="brand"><div className="brand-logo"><Monitor size={23}/></div>GrappleESL<span>·</span></div><div className="workspace"><span className="workspace-icon"><Building2 size={20}/></span><div><strong>{p.customer}</strong><small>{admin?"Administration":p.store}</small></div></div><div className="navlabel">WORKSPACE</div>
      <nav>{views.filter(item=>admin||item.name!=="Companies & stores").map(item=><button key={item.name} className={view===item.name?"active":""} onClick={()=>navigate(item.name)}><item.icon size={19}/>{item.name}</button>)}</nav>
      <div className="sidebar-bottom"><div className="mode-card"><span className="mode-icon"><Activity size={18}/></span><div><strong>{data.mode==="live"?"Live mode":"Demo mode"}</strong><small>{data.mode==="live"?"Vusion API connected":"Vusion API simulated"}</small></div></div><button className="signout" onClick={logout} disabled={busy}><LogOut size={18}/> Sign out</button></div>
    </aside>
    <div className="main"><header><div className="breadcrumb"><button className="mobile-menu iconbtn" aria-label="Open menu" onClick={()=>setMobile(true)}><Menu/></button><span>Workspace</span><ChevronRight size={15}/><strong>{view}</strong></div><div className="header-account"><span className="header-mode"><span/> {data.mode==="live"?"Live API":"Mock API"}</span><button className="profile" onClick={logout} title="Sign out"><span className="avatar">{p.initials}</span><span><strong>{p.name}</strong><small>{admin?"Administrator":"Store operator"}</small></span><ChevronDown size={16}/></button></div></header>
      <main>
        {error&&<div className="error"><CircleAlert size={18}/>{error}<button className="iconbtn" onClick={()=>setError("")}><X size={17}/></button></div>}
        {notice&&<div className={"notice "+(notice.status==="Accepted"?"success":"failure")}>{notice.status==="Accepted"?<CheckCircle2 size={23}/>:<CircleAlert size={23}/>}<div><strong>{notice.status==="Accepted"?"Submission accepted by API":notice.status}</strong><p>{notice.message}</p><button className="textbtn" onClick={()=>{navigate("Activity logs");setNotice(undefined);}}>View activity log</button></div><button className="iconbtn" onClick={()=>setNotice(undefined)}><X size={19}/></button></div>}
        {view==="Overview"&&<Overview p={p} data={data} admin={admin} navigate={navigate} setDetail={setDetail}/>}
        {view==="Companies & stores"&&admin&&<CompanyDirectory data={data} busy={busy} mutate={mutate}/>}
        {view==="Products"&&<ProductCatalogue data={data} filteredProducts={filteredProducts} search={search} setSearch={setSearch} storeFilter={storeFilter} setStoreFilter={setStoreFilter} setTargetStore={setTargetStore} navigate={navigate} setEdit={setEdit} setOutcome={setOutcome}/>}
        {view==="CSV upload"&&<CsvUpload stores={data.stores} storeId={targetStore} setStoreId={setTargetStore} mode={data.mode} inputRef={inputRef} drag={drag} setDrag={setDrag} selectFile={selectFile} file={file} validation={validation} preview={preview} clearFile={clearFile} outcome={outcome} setOutcome={setOutcome} busy={busy} submit={()=>{if(file)submit(file,targetStore);}}/>}
        {view==="Activity logs"&&<ActivityLogs data={data} filteredLogs={filteredLogs} admin={admin} search={search} setSearch={setSearch} status={status} setStatus={setStatus} customer={storeFilter} setCustomer={setStoreFilter} navigate={navigate} setDetail={setDetail}/>}
      </main><footer>GrappleESL <span>{data.mode==="live"?"Live Vusion integration":"Mock Vusion integration"}</span></footer>
    </div>
    {edit&&<ProductEditDialog edit={edit} setEdit={setEdit} outcome={outcome} setOutcome={setOutcome} busy={busy} mode={data.mode} submit={publishProduct}/>}
    {detail&&<AuditDetail detail={detail} setDetail={setDetail}/>}
  </div>;
}
