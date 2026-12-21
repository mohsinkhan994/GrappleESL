import { Upload, Package, Download, Search, Pencil, Plus } from "lucide-react";
import type { Product, Snapshot } from "@/shared/types";
import { catalogueColumns, csvText, getField, itemCodeColumn, templateColumns } from "@/shared/csv";
import { download } from "@/shared/format";

type Props={data:Snapshot;filteredProducts:Product[];search:string;setSearch:(value:string)=>void;storeFilter:string;setStoreFilter:(value:string)=>void;setTargetStore:(value:string)=>void;navigate:(view:string)=>void;setEdit:(product:Product)=>void;setOutcome:(value:string)=>void};
export function ProductCatalogue({data,filteredProducts,search,setSearch,storeFilter,setStoreFilter,setTargetStore,navigate,setEdit,setOutcome}:Props) {
  const storeProducts=data.products.filter(product=>storeFilter==="all"||product.store===storeFilter);
  const headers=catalogueColumns(storeProducts);
  const chosen=storeFilter==="all"?(data.stores.length===1?data.stores[0].id:""):storeFilter;
  function editProduct(product:Product) {
    const fields=catalogueColumns(data.products.filter(item=>item.store===product.store));
    setEdit({...product,data:Object.fromEntries(fields.map(header=>[header,getField(product.data,header)]))});setOutcome("accepted");
  }
  function createProduct() {
    const fields=catalogueColumns(data.products.filter(item=>item.store===chosen));
    setEdit({store:chosen,code:"",updated:"",data:Object.fromEntries((fields.length?fields:templateColumns).map(header=>[header,""]))});setOutcome("accepted");
  }
  return <>
    <section className="heading"><div><div className="eyebrow">CATALOGUE</div><h1>Products</h1><p>Create and update product data used by electronic displays.</p></div>
      <div className="sample-actions"><button className="secondary" disabled={!chosen} onClick={createProduct}><Plus size={18}/> Add product</button><button className="primary" onClick={()=>{if(chosen)setTargetStore(chosen);navigate("CSV upload");}}><Upload size={18}/> Upload CSV</button></div>
    </section>
    <div className="card"><div className="card-title"><div><h2>Product catalogue <span className="count">{storeProducts.length}</span></h2><p>{headers.length} product fields · Columns adapt to accepted CSV uploads.</p></div><button className="secondary" disabled={!headers.length||!chosen} onClick={()=>download("catalogue.csv",csvText(headers,storeProducts.map(product=>headers.map(header=>getField(product.data,header)))))}><Download size={17}/> Export CSV</button></div>
      <div className="filters"><label className="search"><Search size={18}/><input placeholder="Search any product field..." value={search} onChange={e=>setSearch(e.target.value)}/></label>
        <select value={storeFilter} onChange={e=>{setStoreFilter(e.target.value);if(e.target.value!=="all")setTargetStore(e.target.value);}}><option value="all">All accessible stores</option>{data.stores.map(store=><option key={store.id} value={store.id}>{store.company} — {store.name}</option>)}</select>
      </div>
      <div className="table-scroll">{headers.length>0&&<table className="product-table"><thead><tr><th>STORE</th>{headers.map(header=><th key={header}>{header}</th>)}<th className="row-action">ACTIONS</th></tr></thead><tbody>{filteredProducts.map(product=><tr key={product.store+":"+product.code}><td>{product.store}</td>{headers.map(header=>{const value=getField(product.data,header);return <td key={header} className={header==="Allergens"?"allergens":"preview-cell"} title={value}>{header===itemCodeColumn?<span className="code">{value}</span>:header==="Dish Name"?<strong>{value||"—"}</strong>:value||"—"}</td>;})}<td className="row-action"><button className="iconbtn" aria-label={"Edit product "+product.code} onClick={()=>editProduct(product)}><Pencil size={17}/></button></td></tr>)}</tbody></table>}{!filteredProducts.length&&<div className="empty"><Package size={32}/><h3>No products found</h3><p>Upload a CSV or create a product to populate this catalogue.</p></div>}</div>
    </div>
  </>;
}
