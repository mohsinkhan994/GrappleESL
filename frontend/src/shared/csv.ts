export const templateColumns = [
  "Iten Code", "Dish Name", "Allergens", "Price", "Dairy", "Gluten",
  "Fish", "Egg", "Gluten Free", "Halal", "Spice Level",
];
export const itemCodeColumn = templateColumns[0];

export type ProductFields = Record<string, string>;
export type ParsedCSV = { headers: string[]; rows: string[][] };

export function parseCSV(raw: string): string[][] {
  const input = raw.replace(/^\uFEFF+/, "");
  const rows: string[][] = [];
  let row: string[] = [], cell = "", quoted = false, closed = false;

  function endCell() {
    row.push(cell);
    cell = "";
    closed = false;
  }

  function endRow() {
    endCell();
    if (row.some(value => value !== "")) rows.push(row);
    row = [];
  }

  for (let i = 0; i < input.length; i++) {
    const char = input[i];
    if (quoted) {
      if (char === '"') {
        if (input[i + 1] === '"') {
          cell += '"';
          i++;
        } else {
          quoted = false;
          closed = true;
        }
      } else {
        cell += char;
      }
      continue;
    }
    if (char === ",") { endCell(); continue; }
    if (char === "\r" || char === "\n") {
      if (char === "\r" && input[i + 1] === "\n") i++;
      endRow();
      continue;
    }
    if (closed) throw new Error("Unexpected text after a quoted CSV field.");
    if (char === '"') {
      if (cell) throw new Error("Unexpected quote in CSV.");
      quoted = true;
    } else {
      cell += char;
    }
  }

  if (quoted) throw new Error("Unclosed quotation mark in CSV.");
  if (row.length || cell || closed) endRow();
  return rows;
}

/** Preserve the vendor's original spelling while accepting common variations. */
function canonicalHeader(header: string): string {
  const lower = header.toLowerCase();
  if (lower === "item code") return itemCodeColumn;
  return templateColumns.find(column => column.toLowerCase() === lower) ?? header;
}

export function fieldsFromRow(headers: string[], row: string[]): ProductFields {
  return Object.fromEntries(headers.map((header, index) => {
    const field = canonicalHeader(header);
    const value = row[index] ?? "";
    return [field, field === itemCodeColumn ? value.trim() : value];
  }));
}

export function getField(fields: ProductFields, header: string): string {
  if(Object.hasOwn(fields,header)) return fields[header];
  const key = canonicalHeader(header).toLowerCase();
  const matching = Object.keys(fields).filter(name=>canonicalHeader(name).toLowerCase()===key);
  return matching.length ? fields[matching[matching.length-1]] : "";
}

/** The catalogue includes every field present in the selected store(s). */
export function catalogueColumns(products: { data: ProductFields }[]): string[] {
  const fields = new Map<string,string>();
  for(const product of products) for(const name of Object.keys(product.data)) {
    const canonical=canonicalHeader(name);
    const key=canonical.toLowerCase();
    if(!fields.has(key)) fields.set(key,canonical);
  }
  const standard = templateColumns.filter(column => fields.delete(column.toLowerCase()));
  return [...standard, ...fields.values()];
}

/** Spreadsheet exports are separate from the exact bytes uploaded to Vusion. */
export function spreadsheetCsv(headers: string[], rows: string[][]): string {
  const safe=(value:string)=>{
    // Quote every field and neutralize spreadsheet formula prefixes, including leading whitespace and full-width variants.
    const dangerous=/^[\s\uFEFF\u200B-\u200F]*[=+\-@＝＋－＠]|^[\t\r\n]/u.test(value);
    return '"'+(dangerous?"\t'"+value:value).replace(/"/g,'""')+'"';
  };
  return [headers,...rows].map(row=>row.map(safe).join(",")).join("\r\n")+"\r\n";
}

export function validateCSV(raw: string): ParsedCSV {
  const [header, ...rows] = parseCSV(raw);
  if (!header) throw new Error("The CSV is empty.");

  const headers = header.map(value => value.trim());
  if (headers.some(value => !value)) throw new Error("Every CSV column needs a header.");

  const normalized = headers.map(value => canonicalHeader(value).toLowerCase());
  if (new Set(normalized).size !== headers.length) throw new Error("CSV column headers must be unique.");

  const codeIndex = normalized.indexOf(itemCodeColumn.toLowerCase());
  if (codeIndex < 0) throw new Error("Include an Iten Code or Item Code column to identify products.");
  if (!rows.length) throw new Error("Add at least one product row.");
  if (rows.length > 10000) throw new Error("The demo supports up to 10,000 products per upload.");

  const priceIndex = normalized.indexOf("price");
  const seen = new Set<string>();
  rows.forEach((row, index) => {
    const line = index + 2;
    if (row.length !== headers.length) throw new Error("Row " + line + " must contain " + headers.length + " fields.");
    const code = row[codeIndex].trim();
    if (!code) throw new Error("Row " + line + " requires an item code.");
    if (seen.has(code)) throw new Error("Duplicate item code: " + code);
    seen.add(code);

    if (priceIndex >= 0) {
      const price = row[priceIndex].trim();
      if (price && !/^\d+(\.\d+)?$/.test(price)) throw new Error("Row " + line + " requires a valid non-negative price.");
    }
  });

  return { headers, rows };
}
