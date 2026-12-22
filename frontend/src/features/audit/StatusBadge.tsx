import { Badge as UiBadge } from "@/components/ui/badge";
export function Badge({status}:{status:string}) {
  const kind=["Accepted","Completed"].includes(status)?"green":["Unknown","Pending"].includes(status)?"orange":"red";
  return <UiBadge variant="outline" className={"badge "+kind}><span/>{status}</UiBadge>;
}
