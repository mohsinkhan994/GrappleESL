export class ApiError extends Error {
  constructor(public readonly status: number, message: string) { super(message); }
}
export async function api<T>(path:string,init:RequestInit={}):Promise<T> {
  const response=await fetch(path,{...init,credentials:"same-origin",headers:init.body instanceof FormData?init.headers:{"Content-Type":"application/json",...init.headers}});
  if(!response.ok) {
    const body=await response.json().catch(()=>({error:"Request failed"})) as {error?:string};
    throw new ApiError(response.status,body.error??"Request failed");
  }
  if(response.status===204) return undefined as T;
  return response.json() as Promise<T>;
}
