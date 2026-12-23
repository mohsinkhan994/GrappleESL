import { Button } from "@/components/ui/button";
import { useCallback,useEffect,useRef,useState } from "react";
import { Activity,CheckCircle2,ChevronRight,CircleAlert,ClipboardList,LayoutDashboard,LogOut,Monitor,Package,Upload,X,Menu,Building2,Store as StoreIcon,PanelLeftClose,PanelLeftOpen,Users } from "lucide-react";
import { validateCSV,type ParsedCSV } from "@/shared/csv";
import { api,ApiError,resetApiSession,announceSessionChange,sessionChangeEvent,sessionStorageKey } from "@/shared/api";
import { roleNames,type Snapshot,type Product,type Audit,type Submission } from "@/shared/types";
import { UserManagement } from "@/features/admin/UserManagement";
import { LoginForm } from "@/features/auth/LoginForm";
import { Overview } from "@/features/dashboard/Overview";
import { ProductCatalogue } from "@/features/products/ProductCatalogue";
import { ProductEditDialog } from "@/features/products/ProductEditDialog";
import { CsvUpload } from "@/features/uploads/CsvUpload";
import { ActivityLogs } from "@/features/audit/ActivityLogs";
import { AuditDetail } from "@/features/audit/AuditDetail";
import { activityStatus, awaitingProcessing, rejectionReason, catalogueLabels } from "@/features/audit/auditStatus";
import { CompanyManagement } from "@/features/admin/CompanyManagement";
import { CompanyDirectory } from "@/features/admin/CompanyDirectory";
import { Brand } from "@/components/Brand";
import { ThemeButton, type Theme } from "@/components/ThemeButton";

const empty:Snapshot={persona:null,companies:[],stores:[],products:[],logs:[],mode:"live"};
const views=[{name:"Overview",icon:LayoutDashboard},{name:"Companies",icon:Building2},{name:"Stores",icon:StoreIcon},{name:"Users",icon:Users},{name:"Products",icon:Package},{name:"CSV upload",icon:Upload},{name:"Activity logs",icon:ClipboardList}];

export default function Portal() {
  const [sessionKey,setSessionKey]=useState(0);
  const reset=useCallback(()=>{resetApiSession();setSessionKey(key=>key+1);},[]);
  useEffect(()=>{
    const changed=(event:StorageEvent)=>{if(event.key===sessionStorageKey)reset();};
    window.addEventListener(sessionChangeEvent,reset);
    window.addEventListener("storage",changed);
    return ()=>{window.removeEventListener(sessionChangeEvent,reset);window.removeEventListener("storage",changed);};
  },[reset]);
  return <PortalSession key={sessionKey} reset={reset}/>;
}

function PortalSession({reset}:{reset:()=>void}) {
  const [data,setData]=useState<Snapshot>(empty),[loading,setLoading]=useState(true),[busy,setBusy]=useState(false),[error,setError]=useState("");
  const [view,setView]=useState("Overview"),[search,setSearch]=useState(""),[storeFilter,setStoreFilter]=useState("all"),[status,setStatus]=useState("all"),[mobile,setMobile]=useState(false),[targetStore,setTargetStore]=useState("");
  const [file,setFile]=useState<File|null>(null),[preview,setPreview]=useState<ParsedCSV|null>(null),[validation,setValidation]=useState(""),[edit,setEdit]=useState<Product|null>(null),[detail,setDetail]=useState<Audit|null>(null),[notice,setNotice]=useState<Submission>(),[drag,setDrag]=useState(false);
  const inputRef=useRef<HTMLInputElement>(null);
  const mounted=useRef(true);
  useEffect(()=>{mounted.current=true;return()=>{mounted.current=false;};},[]);
  const logRequestSequence=useRef(0);
  const appliedLogs=useRef(new Set<string>());
  const [theme,setTheme]=useState<Theme>(()=>localStorage.getItem("grapple-theme")==="light"?"light":"dark");
  const [collapsed,setCollapsed]=useState(()=>localStorage.getItem("grapple-sidebar")==="collapsed");
  useEffect(()=>{document.documentElement.classList.toggle("dark",theme==="dark");localStorage.setItem("grapple-theme",theme);},[theme]);
  useEffect(()=>{localStorage.setItem("grapple-sidebar",collapsed?"collapsed":"expanded");},[collapsed]);
  const toggleTheme=()=>setTheme(current=>current==="dark"?"light":"dark");
  const p=data.persona,admin=p?.role==="admin";
  const manager=admin||p?.role==="company_admin";
  const canPublish=Boolean(p&&p.role!=="viewer");
  const availableViews=views.filter(item=>item.name==="Companies"?admin:["Stores","Users"].includes(item.name)?manager:item.name==="CSV upload"?canPublish:true);
  const publishableStores=data.stores.filter(store=>data.companies.some(company=>company.id===store.companyId&&company.active));

  async function refresh() {
    const snapshot=await api<Snapshot>("/api/workspace");
    logRequestSequence.current++;
    appliedLogs.current=new Set(snapshot.logs.filter(log=>log.catalogueStatus==="applied").map(log=>log.id));
    setData(snapshot);
    const eligible=snapshot.stores.filter(store=>snapshot.companies.some(company=>company.id===store.companyId&&company.active));
    setTargetStore(previous=>eligible.some(store=>store.id===previous)?previous:eligible[0]?.id||"");
  }
  function report(error:unknown) {

    setError(error instanceof Error?error.message:"Request failed");
  }
  useEffect(()=>{refresh().catch(error=>{if(!(error instanceof ApiError&&error.status===401))report(error);}).finally(()=>setLoading(false));},[]);
  async function refreshLogs(signal?:AbortSignal, showErrors=true) {
    const request=++logRequestSequence.current;
    try {
      const logs=await api<Audit[]>("/api/audit",{signal});
      if(signal?.aborted||request!==logRequestSequence.current) return;
      if(logs.some(log=>log.catalogueStatus==="applied"&&!appliedLogs.current.has(log.id))) {
        const snapshot=await api<Snapshot>("/api/workspace",{signal});
        if(signal?.aborted||request!==logRequestSequence.current||snapshot.persona?.id!==p?.id) return;
        appliedLogs.current=new Set(snapshot.logs.filter(log=>log.catalogueStatus==="applied").map(log=>log.id));
        setData(current=>current.persona?.id===p?.id?snapshot:current);
      } else {
        setData(current=>current.persona?.id===p?.id?{...current,logs}:current);
      }
    } catch (error) {
      if(!signal?.aborted&&request===logRequestSequence.current&&(showErrors||error instanceof ApiError&&error.status===401)) report(error);
    }
  }
  const hasPending=data.logs.some(awaitingProcessing);
  useEffect(()=>{
    if(!p) return;
    const controller=new AbortController();
    const poll=()=>{
      if(["Overview","Activity logs","Products","CSV upload"].includes(view)||notice||hasPending) void refreshLogs(controller.signal,false);
      else void api("/api/auth/session",{signal:controller.signal}).catch(()=>{});
    };
    poll();
    const timer=window.setInterval(poll,hasPending?4000:15000);
    return ()=>{controller.abort();window.clearInterval(timer);};
  },[p?.id,view,hasPending,notice?.id]);
  function navigate(next:string){if(p&&!availableViews.some(item=>item.name===next))return;setView(next);setSearch("");setStatus("all");setStoreFilter("all");setMobile(false);setError("");}
  function clearFile(){setFile(null);setPreview(null);setValidation("");}
  async function login(email:string,password:string){
    setBusy(true);setError("");
    try{await api("/api/auth/login",{method:"POST",body:JSON.stringify({email,password})});resetApiSession();announceSessionChange();await refresh();navigate("Overview");setNotice(undefined);clearFile();}
    catch(error){report(error);}finally{setBusy(false);}
  }
  async function logout(){
    setBusy(true);setError("");
    try {
      await api("/api/auth/logout",{method:"POST"});
    } catch (error) {
      if (!(error instanceof ApiError && error.status===401)) {
        report(error);setBusy(false);return;
      }
    }
    if(mounted.current){announceSessionChange();reset();}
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
      const body=new FormData();body.append("file",selected);
      const result=await api<Submission>("/api/stores/"+encodeURIComponent(storeId)+"/products/import",{method:"POST",body});
      setNotice(result);if(["Accepted","Unknown"].includes(result.status))clearFile();await refresh();
    } catch(error){report(error);}finally{setBusy(false);}
  }
  async function publishProduct(product:Product){
    setBusy(true);setError("");setNotice(undefined);
    try {
      const base="/api/stores/"+encodeURIComponent(product.store)+"/products";
      const result=await api<Submission>(product.code?base+"/"+encodeURIComponent(product.code):base,{method:product.code?"PUT":"POST",body:JSON.stringify({fields:product.data})});
      setNotice(result);setEdit(null);await refresh();
    } catch(error){report(error);}finally{setBusy(false);}
  }
  async function mutate(path:string,method:string,body:object){
    setBusy(true);setError("");
    try{await api(path,{method,body:JSON.stringify(body)});await refresh();return true;}catch(error){report(error);return false;}finally{setBusy(false);}
  }
  const filteredLogs=data.logs.filter(log=>(status==="all"||activityStatus(log)===status)&&(storeFilter==="all"||log.store===storeFilter)&&[log.filename,log.actor,log.customer,log.store??"",log.source,rejectionReason(log)].some(value=>value.toLowerCase().includes(search.toLowerCase())));
  const currentDetail=detail?data.logs.find(log=>log.id===detail.id)??null:null;
  const noticeLog=notice?data.logs.find(log=>log.id===notice.id):undefined;
  const noticeStatus=noticeLog?activityStatus(noticeLog):notice?.status;
  const blockedFor=(storeId:string)=>{
    const submission=data.logs.find(log=>log.store===storeId&&(["pending","review"].includes(log.catalogueStatus??"")||log.catalogueStatus==null&&log.processingStatus==="Processing"));
    return submission ? "This store has a submission "+(submission.catalogueStatus==="review"?"requiring reconciliation":"awaiting confirmation")+". Open Activity logs for details." : undefined;
  };
  const noticePending=["review"].includes(noticeLog?.catalogueStatus??"")||["Accepted","Processing","Pending","Unknown","Status unavailable"].includes(noticeStatus??"");
  const filteredProducts=data.products.filter(product=>(storeFilter==="all"||product.store===storeFilter)&&[product.code,product.store,...Object.values(product.data)].some(value=>value.toLowerCase().includes(search.toLowerCase())));
  if(loading)return <div className="loading"><Monitor size={34}/> Loading GrappleESL…</div>;
  if(!p)return <LoginForm error={error} busy={busy} login={login} theme={theme} toggleTheme={toggleTheme}/>;
  return <div className={`shell${collapsed?" collapsed":""}`}>
    {mobile&&<div className="shade" onClick={()=>setMobile(false)}/>}
    <aside className={mobile?"sidebar open":"sidebar"}><div className="sidebar-top"><Brand compact={collapsed}/><Button variant="ghost" size="icon" type="button" className="sidebar-collapse" aria-label={collapsed?"Expand sidebar":"Collapse sidebar"} title={collapsed?"Expand sidebar":"Collapse sidebar"} onClick={()=>setCollapsed(value=>!value)}>{collapsed?<PanelLeftOpen size={17}/>:<PanelLeftClose size={17}/>}</Button></div><div className="workspace"><span className="workspace-icon"><Building2 size={20}/></span><div><strong>{p.customer}</strong><small>{admin?"Administration":p.role==="company_admin"?"Company workspace":p.store||"Company workspace"}</small></div></div><div className="navlabel">WORKSPACE</div>
      <nav>{availableViews.map(item=><Button variant="ghost" key={item.name} title={item.name} aria-current={view===item.name?"page":undefined} className={view===item.name?"active":""} onClick={()=>navigate(item.name)}><item.icon size={18}/><span className="navtext">{item.name}</span></Button>)}</nav>
      <div className="sidebar-bottom"><div className="mode-card"><span className="mode-icon"><Activity size={18}/></span><div><strong>Live mode</strong><small>Vusion API integration</small></div></div></div>
    </aside>
    <div className="main"><header><div className="breadcrumb"><Button className="mobile-menu iconbtn" aria-label="Open menu" onClick={()=>setMobile(true)}><Menu/></Button><span>Workspace</span><ChevronRight size={15}/><strong>{view}</strong></div><div className="header-account"><span className="header-mode"><span/> Live API</span><ThemeButton theme={theme} toggle={toggleTheme}/><div className="profile"><span className="avatar">{p.initials}</span><span><strong>{p.name}</strong><small>{roleNames[p.role]}</small></span></div><Button variant="outline" className="secondary logout-button" onClick={logout} disabled={busy}><LogOut size={17}/> Log out</Button></div></header>
      <main>
        {error&&<div className="error"><CircleAlert size={18}/>{error}<Button variant="ghost" size="icon" className="iconbtn" onClick={()=>setError("")}><X size={17}/></Button></div>}
        {notice&&<div className={"notice "+(noticePending?"pending":noticeStatus==="Success"?"success":"failure")}>{noticePending?<Activity size={23}/>:noticeStatus==="Success"?<CheckCircle2 size={23}/>:<CircleAlert size={23}/>}<div><strong>{noticeStatus==="Accepted"||noticeStatus==="Processing"?"Vusion is processing the submission":noticeStatus}</strong><p>{noticeLog&&rejectionReason(noticeLog)||notice.message}{noticeStatus==="Processing"&&". The activity log will update automatically."}{noticeLog?.catalogueStatus&&` · ${catalogueLabels[noticeLog.catalogueStatus]}.` }{noticeStatus==="Success"&&noticeLog?.processing?.records!=null&&` · ${noticeLog.processing.valid??0} valid, ${noticeLog.processing.invalid??0} invalid lines.`}</p><Button variant="link" className="textbtn" onClick={()=>{navigate("Activity logs");setNotice(undefined);}}>View activity log</Button></div><Button variant="ghost" size="icon" className="iconbtn" onClick={()=>setNotice(undefined)} aria-label="Dismiss"><X size={19}/></Button></div>}
        {view==="Overview"&&<Overview p={p} data={data} admin={admin} navigate={navigate} setDetail={setDetail}/>}
        {view==="Companies"&&admin&&<CompanyManagement data={data} busy={busy} mutate={mutate} error={error}/>}
        {view==="Stores"&&manager&&<CompanyDirectory data={data} busy={busy} mutate={mutate} error={error}/>}
        {view==="Users"&&manager&&<UserManagement data={data} busy={busy} mutate={mutate} error={error}/>}
        {view==="Products"&&<ProductCatalogue canPublish={canPublish} data={data} filteredProducts={filteredProducts} search={search} setSearch={setSearch} storeFilter={storeFilter} setStoreFilter={setStoreFilter} setTargetStore={setTargetStore} navigate={navigate} setEdit={setEdit}/>}
        {view==="CSV upload"&&canPublish&&<CsvUpload stores={publishableStores} storeId={targetStore} setStoreId={setTargetStore} inputRef={inputRef} drag={drag} setDrag={setDrag} selectFile={selectFile} file={file} validation={validation} preview={preview} clearFile={clearFile} busy={busy} blocked={blockedFor(targetStore)} submit={()=>{if(file)submit(file,targetStore);}}/>}
        {view==="Activity logs"&&<ActivityLogs data={data} filteredLogs={filteredLogs} admin={admin} search={search} setSearch={setSearch} status={status} setStatus={setStatus} customer={storeFilter} setCustomer={setStoreFilter} navigate={navigate} setDetail={setDetail} refreshLogs={()=>refreshLogs()}/>}
      </main><footer>GrappleESL <span>Live Vusion integration</span></footer>
    </div>
    {edit&&canPublish&&<ProductEditDialog edit={edit} setEdit={setEdit} busy={busy} blocked={blockedFor(edit.store)} configured={Boolean(publishableStores.find(store=>store.id===edit.store)?.apiUrl)} submit={publishProduct}/>}
    {currentDetail&&<AuditDetail key={currentDetail.id} detail={currentDetail} setDetail={setDetail} refreshLogs={()=>refreshLogs()} canReconcile={manager}/>}
  </div>;
}
