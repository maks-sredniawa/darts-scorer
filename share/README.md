# share: the endpoint a Sent Photo goes to

The Cloudflare Worker of [ADR-0011](../docs/adr/0011-a-player-chooses-each-photo-sent-to-train-the-model-and-can-delete-it.md)
decision 3 and [`phase-S.md`](../docs/phase-S.md) §5 and §7. This file is what a player can read to
see exactly what the endpoint keeps; the order of its reads and writes is `phase-S.md`'s, held by
`test/worker.test.ts`.

| | Production (checkpoint D) | Staging (checkpoint B) |
| --- | --- | --- |
| Worker | `darts-scorer-share` | `darts-scorer-share-staging` |
| Address | `https://share.maksforge.com` | `https://darts-scorer-share-staging.maksforge-account.workers.dev` |
| R2 bucket | `darts-scorer-sent`, EU jurisdiction | `darts-scorer-sent-staging`, EU jurisdiction |
| Refusal counts | Analytics Engine `darts_scorer_share_refusals` | `darts_scorer_share_refusals_staging` |

Both buckets have no public access, no `r2.dev` address and no custom domain, and a lifecycle rule
that expires every object 1,827 days (five years and a day) after upload. Workers' logs are off.

## The protocol

**`POST /v1/photos`**, `multipart/form-data` with exactly two parts:

- `photo`: the JPEG exactly as `MediaFiles` wrote it. Its first SOF is at most 2048 px on each edge
  and it has no APP1 (EXIF/XMP) segment before the scan.
- `labels`: JSON, schema 1, with only these fields (`phase-S.md` §2), each checked:

```json
{
  "schema": 1,
  "id": "<random UUID, lowercase>",
  "deleteHash": "<hex SHA-256 of the 32 random bytes of the delete token>",
  "consent": { "version": 1, "adult": true },
  "batch": "<random UUID, only for a multi-select send>",
  "day": "<UTC date of the send, YYYY-MM-DD>",
  "app": {
    "versionName": "0.6.0",
    "versionCode": 60,
    "models": { "keypoint": "<hex SHA-256>", "wholeDart": "<hex SHA-256>" },
    "route": "keypoint | whole-dart"
  },
  "source": "camera | mounted",
  "board": "none, or { \"<Calibration point name>\": [x, y], ... } in Photo pixels",
  "read": [{ "point": [x, y], "bed": "T20", "score": 60, "confidence": 0.91, "unsure": false }],
  "darts": [{ "point": [x, y] or null, "bed": "D16", "score": 32,
              "how": "kept | dragged | keypad | tapped | added-keypad | removed | miss" }],
  "total": { "score": 92, "byHand": false }
}
```

A bed is `miss`, `25`, `50` or `S`/`D`/`T` and a number 1 to 20, and each Dart's `score` must be its
bed's value. `day` may be up to 31 days back (a *Try again* from a Hub's history) and one ahead.

Answers `201 {"id": "<id>"}`. A repeat of a stored id with the same `deleteHash` answers `201`
again without writing, before the kill switch and every limit; if that id's Photo is missing (a
first attempt that died between its two writes) the retry's Photo is shape-checked and written.

**`DELETE /v1/photos/{id}`**, the token as 64 lowercase hex characters in the header
`Darts-Share-Token`. Answers `204`, also for an id the endpoint does not hold, so it never confirms
which ids exist; that id's later upload is then refused `409`.

## What the bucket holds

- `labels/{id}.json`: the labels above, re-serialised from the checked fields, so nothing the check
  did not read is kept.
- `photos/{id}.jpg`: the Photo's bytes as sent.
- `deleted/{id}`: a tombstone, holding only the UTC day of the delete.

Nothing else: no IP address, no user agent, no header, no time of day.

## Refusals

Every refusal is answered before anything is written, carries the header `Darts-Share-Refusal` with
one word and the same word as `{"refusal": "<word>"}`, and writes one Analytics Engine point whose
blobs are the word and the UTC day, nothing else.

| Status | Word | When |
| --- | --- | --- |
| `400`, `413` | `invalid` | the shape or size checks: body over 3 MB (`413`), photo part over 2.5 MB, not the app's JPEG, labels not schema 1 or with a field not listed; a malformed token |
| `403` | `invalid` | a token whose hash is not the stored id's `deleteHash` |
| `404` | `invalid` | any other path or method |
| `409` | `conflict` | a stored id with another `deleteHash`, or a tombstoned id |
| `429` | `rate` | the 21st upload of a new id from one IP address in a clock hour |
| `503` | `full` | the 1,001st upload of a new id in a UTC day |
| `503` | `paused` | the kill switch is on (new ids only) |
| `429` | `delete-rate` | the 101st delete of an unknown id from one IP address in a clock hour |
| `503` | `delete-full` | the 5,001st delete of an unknown id in a UTC day |

A delete of a stored id counts against no limit and is never paused.

**How the limits are counted.** Workers' rate-limiting binding only counts over 10 or 60 seconds, so
the hourly and daily counts live in one Durable Object, `Limits`, created in the EU jurisdiction.
Per address (an IPv6 sender by its /64) it counts in memory only, under an HMAC of the address with
a random key made for the current clock hour; the key and the counts are never written to storage,
and both are dropped when the hour turns. If Cloudflare evicts the object, the hour's counts start
again. What it stores are the daily counts, two numbers and the day, so nothing stored, the Durable
Object's 30-day point-in-time recovery included, can be tied to an address. The one exception is
staging until 2027-01-09: its first build stored the owner's own test addresses, deleted since but
still within recovery (`docs/phase-S.md` §7).

## The kill switch

The Worker variable `SENDING_PAUSED`, set to `true` from the dashboard (Workers, the Worker,
Settings, Variables), makes every upload of a new id answer `503 paused`. Any value other than
`false` or `0` (in any case, spaces trimmed) counts as on; only an empty or missing one is off. It is not in
`wrangler.toml`, and `keep_vars = true` makes a deploy keep it as the dashboard left it.

## Commands

```bash
npm ci
npm test                       # node --test on test/*.test.ts (Node 24 or later strips the types)
npm run typecheck
npm run deploy:staging         # needs CLOUDFLARE_API_TOKEN in the environment
```

CI runs the tests when `share/` changes (`.github/workflows/share.yml`). Deploys are by hand,
`.github/workflows/share-deploy.yml`, with the repository secret `SHARE_CLOUDFLARE_API_TOKEN`: a
token limited to Workers Scripts and R2 on the account (and Workers Routes on the zone, for
production's custom domain).

## The refusal cases, by hand (R3)

The sends pin one address family (`-6`; `-4` on a machine without IPv6): a dual-stack machine
otherwise switches between its IPv4 address and its IPv6 /64, which the limit counts apart. From any
directory, with `photo.jpg` a JPEG as the app writes it (no EXIF), `exif.jpg` the same
with EXIF, `board.png` a PNG and `big.jpg` a JPEG of about 5 MB. `labels` prints one fresh labels
file and keeps its delete token in `token`:

```bash
url=https://darts-scorer-share-staging.maksforge-account.workers.dev
labels() { python3 - "$@" 2>token <<'PY'
import datetime, hashlib, json, secrets, sys, uuid
token = secrets.token_bytes(32)
labels = {"schema": 1, "id": str(uuid.uuid4()), "deleteHash": hashlib.sha256(token).hexdigest(),
  "consent": {"version": 1, "adult": True},
  "day": datetime.datetime.now(datetime.timezone.utc).date().isoformat(),
  "app": {"versionName": "0.6.0", "versionCode": 60,
          "models": {"keypoint": "a" * 64, "wholeDart": "b" * 64}, "route": "keypoint"},
  "source": "camera", "board": "none", "read": [],
  "darts": [{"point": [1000, 500], "bed": "T20", "score": 60, "how": "keypad"}],
  "total": {"score": 60, "byHand": True}}
if sys.argv[1:] == ["extra"]: labels["phone"] = "Pixel 9"
print(json.dumps(labels)); print(token.hex(), file=sys.stderr)
PY
}
send() { curl -6 -s -o /dev/null -D - -w '%{http_code}\n' -F "photo=@$1;type=image/jpeg" --form-string "labels=$2" "$url/v1/photos" | grep -iE '^darts-share-refusal|^[0-9]{3}$'; }

send board.png "$(labels)"                 # 400 invalid
send big.jpg "$(labels)"                   # 413 invalid
send exif.jpg "$(labels)"                  # 400 invalid
send photo.jpg "$(labels extra)"           # 400 invalid
for i in $(seq 21); do send photo.jpg "$(labels)"; done   # 20 x 201, then 429 rate
```

The kill switch: set `SENDING_PAUSED=true`, then a new id answers `503 paused` and a repeat of a
stored id still answers `201`; deploy, and the new id is still `503 paused`. Deletes: a stored id
with another token answers `403 invalid`, with its own `204`; an unknown id `204`, after which its
upload answers `409 conflict`.
