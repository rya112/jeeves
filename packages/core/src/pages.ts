/** Paginated lists as Google's APIs answer them. */
export interface Page<T> {
  readonly items: readonly T[];
  /** Used to request the next page; `null` on the last one. */
  readonly nextPageToken: string | null;
}

export type Json = Record<string, unknown>;
export const asObject = (x: unknown): Json => (typeof x === 'object' && x !== null ? (x as Json) : {});

/** Parses each item; those that become `null` are left out. */
export function parsePage<T>(body: string, parse: (item: Json) => T | null): Page<T> {
  const r = asObject(JSON.parse(body));
  // Empty list: Google sends the response without `items`.
  const items = Array.isArray(r.items) ? r.items : [];
  return {
    items: items.map((i) => parse(asObject(i))).filter((i): i is NonNullable<typeof i> => i !== null),
    nextPageToken: typeof r.nextPageToken === 'string' && r.nextPageToken !== '' ? r.nextPageToken : null,
  };
}
