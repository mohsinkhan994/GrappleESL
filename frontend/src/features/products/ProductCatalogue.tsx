import { useState } from "react";
import { Table, TableHeader, TableBody, TableRow, TableHead, TableCell } from "@/components/ui/table";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Upload, Package, Download, Search, Pencil, Plus, ArrowDown, ArrowUp, ArrowUpDown } from "lucide-react";
import type { Product, Snapshot } from "@/shared/types";
import { catalogueColumns, spreadsheetCsv, getField, itemCodeColumn, templateColumns } from "@/shared/csv";
import { download } from "@/shared/format";

type Props={canPublish:boolean;data:Snapshot;filteredProducts:Product[];search:string;setSearch:(value:string)=>void;storeFilter:string;setStoreFilter:(value:string)=>void;setTargetStore:(value:string)=>void;navigate:(view:string)=>void;setEdit:(product:Product)=>void};
export function ProductCatalogue({canPublish,data,filteredProducts,search,setSearch,storeFilter,setStoreFilter,setTargetStore,navigate,setEdit}:Props) {
  const [sort,setSort]=useState<{field:string|null; ascending:boolean}|null>(null);
  const storeProducts=data.products.filter(product=>storeFilter==="all"||product.store===storeFilter);
  const headers=catalogueColumns(storeProducts);
  const chosen=storeFilter==="all"?(data.stores.length===1?data.stores[0].id:""):storeFilter;
  const activeSort=sort && (sort.field===null || headers.includes(sort.field)) ? sort : null;
  const sortedProducts=activeSort ? [...filteredProducts].sort((a,b)=>{
    const value=(product:Product)=>activeSort.field===null ? product.store : getField(product.data,activeSort.field);
    return value(a).localeCompare(value(b),undefined,{numeric:true,sensitivity:"base"})*(activeSort.ascending?1:-1);
  }) : filteredProducts;
  function sortBy(field:string|null) { setSort(previous=>({field,ascending:previous?.field===field?!previous.ascending:true})); }
  function sortHeader(field:string|null,label:string) {
    const isActive=activeSort!==null && activeSort.field===field;
    const Icon=isActive?(activeSort.ascending?ArrowUp:ArrowDown):ArrowUpDown;
    return <TableHead key={label} aria-sort={isActive?(activeSort.ascending?"ascending":"descending"):"none"}><Button variant="ghost" className="sort-button" onClick={()=>sortBy(field)}>{label}<Icon size={13}/></Button></TableHead>;
  }
  function editProduct(product:Product) {
    const fields=catalogueColumns(data.products.filter(item=>item.store===product.store));
    setEdit({...product,data:Object.fromEntries(fields.map(header=>[header,getField(product.data,header)]))});
  }
  function createProduct() {
    const fields=catalogueColumns(data.products.filter(item=>item.store===chosen));
    setEdit({store:chosen,code:"",updated:"",data:Object.fromEntries((fields.length?fields:templateColumns).map(header=>[header,""]))});
  }
  return <>
    <section className="heading"><div><h1>Products</h1><p>Create and update product data used by electronic displays.</p></div>
      {canPublish&&<div className="sample-actions"><Button variant="outline" className="secondary" disabled={!chosen} onClick={createProduct}><Plus size={18}/> Add product</Button><Button className="primary" onClick={()=>{if(chosen)setTargetStore(chosen);navigate("CSV upload");}}><Upload size={18}/> Upload CSV</Button></div>}
    </section>
    <div className="card"><div className="card-title"><div><h2>Product catalogue <span className="count">{storeProducts.length}</span></h2><p>{headers.length} product fields · Columns adapt to accepted CSV uploads.</p></div><Button variant="outline" className="secondary" disabled={!headers.length||!chosen} title="Spreadsheet-safe export. Use your original CSV for exact Vusion values." onClick={()=>download("catalogue.csv",spreadsheetCsv(headers,storeProducts.map(product=>headers.map(header=>getField(product.data,header)))))}><Download size={17}/> Export CSV</Button></div>
      <div className="filters"><label className="search"><Search size={18}/><Input aria-label="Search products" placeholder="Search any product field..." value={search} onChange={e=>setSearch(e.target.value)}/></label>
        <select aria-label="Filter by store" value={storeFilter} onChange={e=>{setStoreFilter(e.target.value);if(e.target.value!=="all")setTargetStore(e.target.value);}}><option value="all">All accessible stores</option>{data.stores.map(store=><option key={store.id} value={store.id}>{store.company} — {store.name}</option>)}</select>
      </div>
      <div className="table-scroll">{headers.length>0&&<Table className="product-table"><TableHeader><TableRow>{sortHeader(null,"Store")}{headers.map(header=>sortHeader(header,header))}{canPublish&&<TableHead className="row-action">ACTIONS</TableHead>}</TableRow></TableHeader><TableBody>{sortedProducts.map(product=><TableRow key={product.store+":"+product.code}><TableCell>{product.store}</TableCell>{headers.map(header=>{const value=getField(product.data,header);return <TableCell key={header} className={header==="Allergens"?"allergens":"preview-cell"} title={value}>{header===itemCodeColumn?<span className="code">{value}</span>:header==="Dish Name"?<strong>{value||"—"}</strong>:value||"—"}</TableCell>;})}{canPublish&&<TableCell className="row-action"><Button variant="ghost" size="icon" className="iconbtn" aria-label={"Edit product "+product.code} onClick={()=>editProduct(product)}><Pencil size={17}/></Button></TableCell>}</TableRow>)}</TableBody></Table>}{!filteredProducts.length&&<div className="empty"><Package size={32}/><h3>No products found</h3><p>Upload a CSV or create a product to populate this catalogue.</p></div>}</div>
    </div>
  </>;
}
