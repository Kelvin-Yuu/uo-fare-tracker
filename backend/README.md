# UO Radar Cloud Backend (`uo-radar-cloud`)

Cloudflare Workers + D1 backend for **UO Fare Tracker (M4)**.

## 1. Local Development

```powershell
cd backend
npm install
npx wrangler types
Copy-Item .dev.vars.example .dev.vars
# Edit .dev.vars and set API_BEARER_TOKEN (and optional fare provider keys)
npm run db:migrate:local
npm run dev
```

Verify health endpoint:

```powershell
Invoke-RestMethod http://127.0.0.1:8787/health
```

Run typecheck and tests:

```powershell
npm run typecheck
npm test
```

## 2. D1 Database Provisioning (Remote)

1. Create the D1 database in Cloudflare:
   ```powershell
   npx wrangler d1 create uo-radar-db
   ```
2. Copy the returned `database_id` into `backend/wrangler.jsonc` (`d1_databases[0].database_id`).
3. Apply migrations to the remote D1 database:
   ```powershell
   npx wrangler d1 migrations apply uo-radar-db --remote
   ```

## 3. Secrets Setup

Never store secrets in `wrangler.jsonc`. Configure them via Wrangler secrets:

```powershell
npx wrangler secret put API_BEARER_TOKEN
npx wrangler secret put SERP_API_KEY
npx wrangler secret put SEARCH_API_KEY
npx wrangler secret put TRAVELPAYOUTS_TOKEN
npx wrangler secret put ALLOWED_FORWARD_EMAIL
```

## 4. Deploy

```powershell
npx wrangler deploy
```

## 5. Custom Domain

1. In Cloudflare Dashboard -> **Workers & Pages** -> `uo-radar-cloud` -> **Settings** -> **Domains & Routes**.
2. Add your custom domain (e.g. `api.uo-radar.example.com`) on a zone managed by Cloudflare DNS.
3. Update the Android app's Cloud Base URL to `https://api.uo-radar.example.com` and paste the same `API_BEARER_TOKEN`.

## 6. Email Routing Setup

1. In Cloudflare Dashboard -> **Email** -> **Email Routing**, enable Email Routing for your domain.
2. Create a routing address (e.g. `deals@uo-radar.example.com`) with action **Send to a Worker** -> `uo-radar-cloud`.
3. Set `ALLOWED_FORWARD_EMAIL` (comma-separated sender addresses) so only your trusted forwarding address can ingest emails.
