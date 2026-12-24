import { test } from "node:test";
import assert from "node:assert/strict";
import { spreadsheetCsv } from "../src/shared/csv.ts";
import { api, resetApiSession, sessionChangeEvent } from "../src/shared/api.ts";

test("spreadsheet export protects headers and every dangerous field", () => {
  const values = [
    "=1+1",
    "+123",
    "-5",
    "@SUM(A1)",
    "  =1",
    "\t=2",
    "\r=3",
    "＝1",
    'safe, "quoted"',
    "001",
  ];
  const output = spreadsheetCsv(
    ["=header", ...values.slice(1).map((_, i) => `Column ${i}`)],
    [values],
  );
  const expectedHeader = ['"\t\'=header"', ...values.slice(1).map((_, i) => `"Column ${i}"`)].join(
    ",",
  );
  const expectedRow =
    '"\t\'=1+1","\t\'+123","\t\'-5","\t\'@SUM(A1)","\t\'  =1","\t\'\t=2","\t\'\r=3","\t\'＝1","safe, ""quoted""","001"';
  assert.equal(output, expectedHeader + "\r\n" + expectedRow + "\r\n");
});

test("stale sessions and mismatched responses cannot return another account's data", async () => {
  const previousFetch = globalThis.fetch;
  const previousWindow = globalThis.window;
  globalThis.window = new EventTarget();
  const observed = [];
  window.addEventListener(sessionChangeEvent, () => observed.push("changed"));
  const respond = (id, body = { ok: true }, status = 200) =>
    new Response(JSON.stringify(body), { status, headers: id ? { "X-Grapple-Session": id } : {} });
  try {
    resetApiSession();
    globalThis.fetch = async () => respond("old-session");
    await api("/api/workspace");
    globalThis.fetch = async (path, { headers }) => {
      assert.equal(headers.get("X-Grapple-Session"), "old-session");
      return respond("new-session", { privateData: "new account" });
    };
    await assert.rejects(api("/api/audit"), (error) => error.status === 401);
    assert.equal(observed.length, 1);
    globalThis.fetch = async () => respond("new-session");
    await api("/api/workspace");
    let deliver;
    globalThis.fetch = () =>
      new Promise((resolve) => {
        deliver = resolve;
      });
    const stale = api("/api/audit");
    resetApiSession();
    deliver(respond("new-session", { privateData: "old data" }));
    await assert.rejects(stale, (error) => error.status === 401);
    assert.equal(observed.length, 1);
    globalThis.fetch = async () => respond(null, { error: "Invalid password" }, 401);
    await assert.rejects(api("/api/auth/login"), (error) => error.message === "Invalid password");
    assert.equal(observed.length, 1);
  } finally {
    resetApiSession();
    globalThis.fetch = previousFetch;
    globalThis.window = previousWindow;
  }
});
