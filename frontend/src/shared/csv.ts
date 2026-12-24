export const templateColumns = [
  "Iten Code",
  "Dish Name",
  "Allergens",
  "Price",
  "Dairy",
  "Gluten",
  "Fish",
  "Egg",
  "Gluten Free",
  "Halal",
  "Spice Level",
];
export const itemCodeColumn = templateColumns[0];

export type ProductFields = Record<string, string>;
/** Preserve the vendor's original spelling while accepting common variations. */
function canonicalHeader(header: string): string {
  const lower = header.toLowerCase();
  if (lower === "item code") return itemCodeColumn;
  return templateColumns.find((column) => column.toLowerCase() === lower) ?? header;
}

export function getField(fields: ProductFields, header: string): string {
  if (Object.hasOwn(fields, header)) return fields[header];
  const key = canonicalHeader(header).toLowerCase();
  const matching = Object.keys(fields).filter(
    (name) => canonicalHeader(name).toLowerCase() === key,
  );
  return matching.length ? fields[matching[matching.length - 1]] : "";
}

/** The catalogue includes every field present in the selected store(s). */
export function catalogueColumns(products: { data: ProductFields }[]): string[] {
  const fields = new Map<string, string>();
  for (const product of products)
    for (const name of Object.keys(product.data)) {
      const canonical = canonicalHeader(name);
      const key = canonical.toLowerCase();
      if (!fields.has(key)) fields.set(key, canonical);
    }
  const standard = templateColumns.filter((column) => fields.delete(column.toLowerCase()));
  return [...standard, ...fields.values()];
}

/** Spreadsheet exports are separate from the exact bytes uploaded to Vusion. */
export function spreadsheetCsv(headers: string[], rows: string[][]): string {
  const safe = (value: string) => {
    // Quote every field and neutralize spreadsheet formula prefixes, including leading whitespace and full-width variants.
    const dangerous = /^[\s\uFEFF\u200B-\u200F]*[=+\-@＝＋－＠]|^[\t\r\n]/u.test(value);
    return '"' + (dangerous ? "\t'" + value : value).replace(/"/g, '""') + '"';
  };
  return [headers, ...rows].map((row) => row.map(safe).join(",")).join("\r\n") + "\r\n";
}
