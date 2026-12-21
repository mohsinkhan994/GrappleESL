export function Badge({status}:{status:string}) {
  const kind=["Accepted","Completed"].includes(status)?"green":["Unknown","Pending"].includes(status)?"orange":"red";
  return <span className={"badge "+kind}><span/>{status}</span>;
}
